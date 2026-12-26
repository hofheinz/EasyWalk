package io.github.hofheinz.easywalk.core

import kotlin.math.ceil
import kotlin.math.roundToLong

private const val STEP_M = 25.0

/** The speed to assume for a part of a walk that was not recorded, in metres per second. */
fun walkingSpeed(distanceM: Double, durationMs: Long): Double =
    if (distanceM < 200 || durationMs <= 0) 1.2 else (distanceM / (durationMs / 1000.0)).coerceIn(0.7, 1.7)

/**
 * Points for the beginning of a walk that was missed because the recording started late.
 *
 * [corners] lead from the recorded [start] back to where the walk really began. The result is in walking
 * order and ends just before [start], which is reached at [startsAt].
 */
fun missedBeginning(corners: List<LatLon>, start: LatLon, startsAt: Long, speed: Double): List<TrackPoint> {
    val line = corners.reversed() + start
    var left = lengthM(line)
    return line.zipWithNext().flatMap { (a, b) ->
        val length = distanceM(a, b)
        val steps = ceil(length / STEP_M).toInt()
        val points = (0 until steps).map { i ->
            val f = i.toDouble() / steps
            TrackPoint(
                time = startsAt - ((left - f * length) / speed * 1000).roundToLong(),
                lat = a.lat + f * (b.lat - a.lat),
                lon = a.lon + f * (b.lon - a.lon),
                added = true,
            )
        }
        left -= length
        points
    }
}

/** The corners from which the added points of a walk were made, so that they can be changed later. */
fun cornersOf(points: List<TrackPoint>): List<LatLon> {
    val added = points.filter { it.added }
    val start = points.firstOrNull { !it.added } ?: return emptyList()
    if (added.isEmpty()) return emptyList()
    return simplify(added.map { it.position } + start.position, 1.0).dropLast(1).reversed()
}
