package io.github.hofheinz.easywalk.data

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import androidx.annotation.MainThread
import io.github.hofheinz.easywalk.core.Area
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.module.http.HttpRequestUtil
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition

/** A part of the map that is stored on the phone. [progress] goes from 0 to 1. */
data class SavedArea(val id: Long, val area: Area, val progress: Float, val bytes: Long, val running: Boolean) {
    val complete get() = progress >= 1f
}

/** Prepares the map library. Has to be called before anything else of it is used. */
fun prepareMaps(context: Context) {
    MapLibre.getInstance(context.applicationContext)
    // Only possible once the library knows the app.
    if (!prepared) HttpRequestUtil.setOkHttpClient(MapServer.client())
    prepared = true
}

private var prepared = false

/** Maps for walks without internet, together with the heights of the ground. */
@MainThread
class SavedMaps(private val context: Context, private val terrain: Terrain) {
    /** The map of one country. An area at a border consists of several with the same bounds. */
    private data class Part(val region: OfflineRegion, val progress: Float, val bytes: Long, val running: Boolean = false)

    private val scope = MainScope()
    private val parts = sortedMapOf<Long, Part>()
    private val jobs = mutableMapOf<Long, Job>()
    private val current = MutableStateFlow<List<SavedArea>>(emptyList())
    private var loaded = false

    val areas: StateFlow<List<SavedArea>> = current.asStateFlow()

    /** Finds out what is stored. Continues what was interrupted, unless that would use up mobile data. */
    fun load() {
        if (loaded) return
        loaded = true
        manager().listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
            override fun onList(offlineRegions: Array<OfflineRegion>?) {
                offlineRegions?.forEach { region ->
                    region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                        override fun onStatus(status: OfflineRegionStatus?) {
                            if (status == null) return
                            put(region.id, Part(region, status.progress(region.hasHeights), status.completedResourceSize))
                            val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
                            if (!metered && parts.getValue(region.id).progress < 1f) download(region.id)
                        }

                        override fun onError(error: String?) = complain(error)
                    })
                }
            }

            override fun onError(error: String) = complain(error)
        })
    }

    fun save(area: Area) {
        val bounds = LatLngBounds.from(area.north, area.east, area.south, area.west)
        for (map in area.regions) {
            val definition = OfflineTilePyramidRegionDefinition(
                MapServer.styleUrl(map), bounds, 0.0, MAX_ZOOM, context.resources.displayMetrics.density,
            )
            manager().createOfflineRegion(
                definition,
                byteArrayOf(0),
                object : OfflineManager.CreateOfflineRegionCallback {
                    override fun onCreate(offlineRegion: OfflineRegion) {
                        put(offlineRegion.id, Part(offlineRegion, 0f, 0))
                        download(offlineRegion.id)
                    }

                    override fun onError(error: String) = complain(error)
                },
            )
        }
    }

    fun resume(id: Long) = partsOf(id).forEach { if (parts.getValue(it).progress < 1f) download(it) }

    fun delete(id: Long) = partsOf(id).forEach { part ->
        val region = parts.getValue(part).region
        jobs.remove(part)?.cancel()
        put(part, null)
        region.setDownloadState(OfflineRegion.STATE_INACTIVE)
        region.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
            override fun onDelete() = Unit

            override fun onError(error: String) = complain(error)
        })
    }

    private fun download(id: Long) {
        val region = parts[id]?.region ?: return
        if (jobs[id]?.isActive == true) return
        change(id) { it.copy(running = true) }
        jobs[id] = scope.launch {
            while (!region.hasHeights) {
                val done = terrain.download(region.area) { part -> scope.launch { change(id) { it.copy(progress = part * HEIGHTS_PART) } } }
                if (done) {
                    region.updateMetadata(byteArrayOf(1), IgnoreResult)
                    break
                }
                delay(RETRY_MS)
            }
            region.setObserver(object : OfflineRegion.OfflineRegionObserver {
                override fun onStatusChanged(status: OfflineRegionStatus) {
                    // The library reports back later, so the area may have been deleted in the meantime.
                    if (id !in parts) return
                    val progress = status.progress(heights = true)
                    change(id) { it.copy(progress = progress, bytes = status.completedResourceSize, running = progress < 1f) }
                    if (progress >= 1f) region.setDownloadState(OfflineRegion.STATE_INACTIVE)
                }

                // The library tries again by itself.
                override fun onError(error: OfflineRegionError) = complain("${error.reason} ${error.message}")

                override fun mapboxTileCountLimitExceeded(limit: Long) = Unit
            })
            region.setDownloadState(OfflineRegion.STATE_ACTIVE)
        }
    }

    private fun partsOf(id: Long): List<Long> {
        val area = parts[id]?.region?.area
        return parts.filterValues { it.region.area == area }.keys.toList()
    }

    private fun change(id: Long, how: (Part) -> Part) {
        parts[id]?.let { put(id, how(it)) }
    }

    private fun put(id: Long, part: Part?) {
        if (part == null) parts.remove(id) else parts[id] = part
        current.value = parts.values.groupBy { it.region.area }.map { (area, all) ->
            SavedArea(
                id = all.first().region.id,
                area = area,
                progress = if (all.all { it.progress >= 1f }) 1f else all.map { it.progress }.average().toFloat().coerceAtMost(0.99f),
                bytes = all.sumOf { it.bytes },
                running = all.any { it.running },
            )
        }
    }

    private fun manager(): OfflineManager {
        prepareMaps(context)
        // The limit is meant for the servers of another company.
        return OfflineManager.getInstance(context).apply { setOfflineMapboxTileCountLimit(Long.MAX_VALUE) }
    }

    private fun complain(error: String?) {
        Log.w("EasyWalk", "Saved maps: $error")
    }

    private val OfflineRegion.hasHeights get() = metadata.firstOrNull() == 1.toByte()

    private val OfflineRegion.area: Area
        get() {
            val bounds = definition.bounds ?: return Area(0.0, 0.0, 0.0, 0.0)
            return Area(bounds.latitudeSouth, bounds.longitudeWest, bounds.latitudeNorth, bounds.longitudeEast)
        }

    private fun OfflineRegionStatus.progress(heights: Boolean): Float = when {
        !heights -> 0f
        isComplete -> 1f
        // While the list of what is needed is still being made, the share would jump back and forth.
        !isRequiredResourceCountPrecise || requiredResourceCount == 0L -> HEIGHTS_PART
        else -> HEIGHTS_PART + (0.99f - HEIGHTS_PART) * completedResourceCount / requiredResourceCount
    }

    private object IgnoreResult : OfflineRegion.OfflineRegionUpdateMetadataCallback {
        override fun onUpdate(metadata: ByteArray) = Unit
        override fun onError(error: String) = Unit
    }

    private companion object {
        /** Closer up, the tiles of this level are enlarged, or they contain everything already. */
        const val MAX_ZOOM = 15.0
        const val HEIGHTS_PART = 0.1f
        const val RETRY_MS = 15_000L
    }
}
