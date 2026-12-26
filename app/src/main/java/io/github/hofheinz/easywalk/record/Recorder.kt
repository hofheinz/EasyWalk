package io.github.hofheinz.easywalk.record

import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.TrackFilter
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.climbM
import io.github.hofheinz.easywalk.core.distanceM
import io.github.hofheinz.easywalk.core.lengthM
import io.github.hofheinz.easywalk.data.WalkRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The walk being recorded right now. */
data class Recording(
    val walkId: Long,
    val startedAt: Long,
    val points: List<TrackPoint> = emptyList(),
    val distanceM: Double = 0.0,
    val climbM: Int? = null,
    /** When the walker was last seen getting away from [stayedAt]. */
    val lastMovedAt: Long = startedAt,
    val stayedAt: LatLon? = null,
)

/** Keeps the state of the current recording. Every point is stored at once, so nothing is lost if the phone dies. */
class Recorder(private val repository: WalkRepository) {
    private val current = MutableStateFlow<Recording?>(null)
    private val lock = Mutex()
    private var filter = TrackFilter()

    val recording: StateFlow<Recording?> = current.asStateFlow()

    /** Starts a new walk, or carries on with one that was cut off. */
    suspend fun startOrResume(now: Long) = lock.withLock {
        if (current.value != null) return@withLock
        val open = repository.unfinished()
        if (open == null) {
            filter = TrackFilter()
            current.value = Recording(repository.start(now), now)
        } else {
            val (walk, points) = open
            filter = TrackFilter(points.lastOrNull())
            current.value = Recording(
                walkId = walk.id,
                startedAt = walk.startedAt,
                points = points,
                distanceM = lengthM(points.map { it.position }),
                climbM = climbM(points.map { it.height }),
                lastMovedAt = now,
                stayedAt = points.lastOrNull()?.position,
            )
        }
    }

    suspend fun onFix(time: Long, lat: Double, lon: Double, accuracyM: Float) = lock.withLock {
        val before = current.value ?: return@withLock
        val accepted = filter.add(time, lat, lon, accuracyM) ?: return@withLock
        val point = repository.addPoint(before.walkId, accepted)
        // Back in an area with internet: look up what is missing so far.
        val signalIsBack = point.height != null && before.points.isNotEmpty() && before.points.last().height == null
        val points = if (signalIsBack) repository.fillHeights(before.walkId) else before.points + point
        // GPS drifts, especially indoors, so a few metres do not mean that someone is walking.
        val moved = before.stayedAt == null || distanceM(before.stayedAt, point.position) > STAY_M
        current.value = before.copy(
            points = points,
            distanceM = before.distanceM + (before.points.lastOrNull()?.let { distanceM(it.position, point.position) } ?: 0.0),
            climbM = climbM(points.map { it.height }),
            lastMovedAt = if (moved) time else before.lastMovedAt,
            stayedAt = if (moved) point.position else before.stayedAt,
        )
    }

    /** Ends the walk and returns its id. Time spent standing still at the end is left out. */
    suspend fun finish(now: Long): Long? = lock.withLock {
        val walk = current.value ?: return@withLock null
        repository.finish(walk.walkId, endOfWalk(walk, now))
        current.value = null
        walk.walkId
    }
}

/** Someone who forgot to press Finish should not end up with a five-hour walk. */
internal fun endOfWalk(walk: Recording, now: Long): Long =
    if (walk.points.isNotEmpty() && now - walk.lastMovedAt > FORGOTTEN_MS) walk.lastMovedAt else now

private const val STAY_M = 60.0

internal const val FORGOTTEN_MS = 10 * 60_000L
