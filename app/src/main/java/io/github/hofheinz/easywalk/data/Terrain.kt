package io.github.hofheinz.easywalk.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import io.github.hofheinz.easywalk.core.LatLon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.floor
import kotlin.math.tan

fun interface HeightSource {
    /** Height of the ground above sea level in metres, or null if it cannot be found out right now. */
    suspend fun heightAt(p: LatLon): Float?
}

/**
 * Looks up ground heights in the Mapterhorn elevation tiles, which are built from the laser scans of the
 * national mapping agencies. The height a phone gets from GPS is often wrong by tens of metres, so it is
 * not used at all.
 *
 * One tile covers about 3 km, so a walk needs only a few. They are kept on the phone.
 *
 * Where a country has no laser scans, the finest level does not exist and the next one is used.
 *
 * With a weak signal a download can take long. It then carries on by itself, and the height counts as
 * unknown for now, so that recording and finishing a walk never have to wait for it.
 */
class Terrain(private val dir: File, private val urlTemplate: String = TILES, private val patienceMs: Long = 3_000) :
    HeightSource {
    private val decoded = LruCache<String, Bitmap>(6)
    private val lock = Mutex()
    private val missing = mutableSetOf<String>()
    private val downloads = mutableMapOf<String, Deferred<Result>>()
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var offlineUntil = 0L

    private enum class Result { DONE, NO_SUCH_TILE, FAILED }

    private class NoSuchTile : Exception()

    override suspend fun heightAt(p: LatLon): Float? = withContext(Dispatchers.IO) {
        for (zoom in ZOOMS) {
            try {
                return@withContext heightAt(p, zoom)
            } catch (_: NoSuchTile) {
                // Try the next coarser one.
            }
        }
        null
    }

    private suspend fun heightAt(p: LatLon, zoom: Int): Float? {
        val scale = (1 shl zoom) * TILE_PX.toDouble()
        val x = (p.lon + 180) / 360 * scale - 0.5
        val y = (1 - asinh(tan(Math.toRadians(p.lat))) / PI) / 2 * scale - 0.5
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        val nw = pixel(zoom, x0, y0) ?: return null
        val ne = pixel(zoom, x0 + 1, y0) ?: return null
        val sw = pixel(zoom, x0, y0 + 1) ?: return null
        val se = pixel(zoom, x0 + 1, y0 + 1) ?: return null
        return ((nw * (1 - fx) + ne * fx) * (1 - fy) + (sw * (1 - fx) + se * fx) * fy).toFloat()
    }

    private suspend fun pixel(zoom: Int, x: Int, y: Int): Double? {
        val tile = tile(zoom, Math.floorDiv(x, TILE_PX), Math.floorDiv(y, TILE_PX)) ?: return null
        return terrariumHeight(tile.getPixel(Math.floorMod(x, TILE_PX), Math.floorMod(y, TILE_PX)))
    }

    private suspend fun tile(zoom: Int, x: Int, y: Int): Bitmap? = lock.withLock {
        val key = "$zoom-$x-$y"
        decoded.get(key)?.let { return it }
        if (key in missing) throw NoSuchTile()
        val file = File(dir, "$key.webp")
        if (!file.exists()) {
            when (fetch(key, file)) {
                Result.DONE -> Unit
                Result.NO_SUCH_TILE -> {
                    missing += key
                    throw NoSuchTile()
                }
                Result.FAILED -> {
                    // No signal is normal on a walk. Wait a little instead of trying again for every GPS fix.
                    offlineUntil = System.currentTimeMillis() + RETRY_MS
                    return null
                }
                null -> return null
            }
        }
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inScaled = false })
        if (bitmap == null || bitmap.width != TILE_PX || bitmap.height != TILE_PX) {
            file.delete()
            return null
        }
        decoded.put(key, bitmap)
        bitmap
    }

    /** Null if there is no answer yet. Each download is waited for only once. */
    private suspend fun fetch(key: String, file: File): Result? {
        val running = downloads[key]
        val result = if (running != null) {
            if (!running.isCompleted) return null
            running.await()
        } else {
            if (System.currentTimeMillis() < offlineUntil) return null
            val started = background.async { download(key, file) }
            downloads[key] = started
            withTimeoutOrNull(patienceMs) { started.await() } ?: return null
        }
        downloads.remove(key)
        return result
    }

    private fun download(key: String, file: File): Result {
        val (z, x, y) = key.split("-")
        val url = urlTemplate.replace("{z}", z).replace("{x}", x).replace("{y}", y)
        return try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            try {
                when (connection.responseCode) {
                    200 -> {
                        dir.mkdirs()
                        val part = File(dir, "${file.name}.part")
                        connection.inputStream.use { input -> part.outputStream().use { input.copyTo(it) } }
                        if (part.renameTo(file)) Result.DONE else Result.FAILED
                    }
                    404 -> Result.NO_SUCH_TILE
                    else -> Result.FAILED
                }
            } finally {
                connection.disconnect()
            }
        } catch (_: IOException) {
            Result.FAILED
        }
    }

    companion object {
        const val TILES = "https://tiles.mapterhorn.com/{z}/{x}/{y}.webp"
        private val ZOOMS = listOf(13, 12)
        private const val TILE_PX = 512
        private const val RETRY_MS = 30_000L
    }
}

/** Heights are stored in the red, green and blue values of a pixel ("terrarium" encoding). */
internal fun terrariumHeight(argb: Int): Double =
    ((argb shr 16) and 255) * 256.0 + ((argb shr 8) and 255) + (argb and 255) / 256.0 - 32768
