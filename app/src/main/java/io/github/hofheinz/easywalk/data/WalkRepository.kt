package io.github.hofheinz.easywalk.data

import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Polyline
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.climbM
import io.github.hofheinz.easywalk.core.lengthM
import io.github.hofheinz.easywalk.core.simplify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WalkRepository(private val dao: WalkDao, private val heights: HeightSource) {
    private val fillLock = Mutex()

    /** All finished walks, newest first. */
    val walks: Flow<List<WalkSummary>> = dao.finished().map { rows -> rows.map { it.summary() } }.flowOn(Dispatchers.Default)

    fun track(walkId: Long): Flow<List<TrackPoint>> = dao.pointsFlow(walkId).map { rows -> rows.map { it.point() } }

    suspend fun unfinished(): Pair<WalkRow, List<TrackPoint>>? =
        dao.unfinished()?.let { walk -> walk to dao.points(walk.id).map { it.point() } }

    suspend fun start(time: Long): Long = dao.insert(WalkRow(startedAt = time))

    /** Stores a point and returns it with its height, if that can be looked up right now. */
    suspend fun addPoint(walkId: Long, point: TrackPoint): TrackPoint {
        val id = dao.insert(PointRow(walkId = walkId, time = point.time, lat = point.lat, lon = point.lon))
        val height = heights.heightAt(point.position) ?: return point
        dao.setHeight(id, height)
        return point.copy(height = height)
    }

    suspend fun finish(walkId: Long, endedAt: Long) {
        dao.deletePointsAfter(walkId, endedAt)
        val points = dao.points(walkId)
        val line = points.map { LatLon(it.lat, it.lon) }
        dao.finish(walkId, endedAt, lengthM(line), climbM(points.map { it.height }), Polyline.encode(simplify(line, 6.0)))
    }

    /** Looks up the heights that a walk still lacks and returns all of its points. */
    suspend fun fillHeights(walkId: Long): List<TrackPoint> = dao.points(walkId).map { row ->
        val height = row.height ?: heights.heightAt(LatLon(row.lat, row.lon))?.also { dao.setHeight(row.id, it) }
        row.point().copy(height = height)
    }

    /** Completes walks that lack heights because there was no internet. Returns whether nothing is missing any more. */
    suspend fun fillMissingHeights(): Boolean = fillLock.withLock {
        dao.withMissingHeights().map { walkId ->
            val found = fillHeights(walkId).map { it.height }
            climbM(found)?.let { dao.setClimb(walkId, it) }
            null !in found
        }.all { it }
    }

    suspend fun delete(walkId: Long) = dao.delete(walkId)
}

private fun PointRow.point() = TrackPoint(time, lat, lon, height)

private fun WalkRow.summary() = WalkSummary(id, startedAt, endedAt ?: startedAt, distanceM, climbM, Polyline.decode(line))
