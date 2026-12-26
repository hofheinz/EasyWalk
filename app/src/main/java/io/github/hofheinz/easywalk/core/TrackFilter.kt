package io.github.hofheinz.easywalk.core

import kotlin.math.max

/**
 * Turns raw GPS fixes into the points of a walk.
 *
 * GPS positions jump around by several metres even when the phone lies still. Taken as they are, they
 * would add distance nobody walked. So each fix is smoothed against the ones before it, and a point is
 * only kept once the walker has clearly moved on.
 */
class TrackFilter(last: TrackPoint? = null) {
    private var lat = last?.lat ?: 0.0
    private var lon = last?.lon ?: 0.0
    private var time = last?.time ?: 0L
    private var variance = if (last == null) -1.0 else 100.0
    private var kept: LatLon? = last?.position
    private var rejected = 0

    /** Returns the point to add to the walk, or null if this fix adds nothing. */
    fun add(fixTime: Long, fixLat: Double, fixLon: Double, accuracyM: Float): TrackPoint? {
        if (accuracyM <= 0f || accuracyM > MAX_ACCURACY_M) return null
        val fix = LatLon(fixLat, fixLon)
        val seconds = (fixTime - time) / 1000.0
        if (variance >= 0) {
            if (seconds <= 0) return null
            // A jump that nobody could walk. Several in a row mean that the old position was the wrong one.
            val jump = distanceM(LatLon(lat, lon), fix)
            if (jump > MAX_SPEED_MS * seconds + accuracyM + 10 && ++rejected < 5) return null
            if (rejected >= 5) variance = -1.0
        }
        rejected = 0
        val noise = max(accuracyM, 3f).toDouble().let { it * it }
        if (variance < 0) {
            lat = fixLat
            lon = fixLon
            variance = noise
        } else {
            variance += seconds * WANDER_M2_PER_S
            val gain = variance / (variance + noise)
            lat += gain * (fixLat - lat)
            lon += gain * (fixLon - lon)
            variance *= 1 - gain
        }
        time = fixTime
        val here = LatLon(lat, lon)
        val before = kept
        if (before != null && distanceM(before, here) < max(MIN_STEP_M, accuracyM * 0.7)) return null
        kept = here
        return TrackPoint(fixTime, lat, lon)
    }

    private companion object {
        const val MAX_ACCURACY_M = 40f
        const val MAX_SPEED_MS = 12.0
        const val WANDER_M2_PER_S = 2.5
        const val MIN_STEP_M = 8.0
    }
}
