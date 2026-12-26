package io.github.hofheinz.easywalk.core

import kotlin.math.pow

/** The hills of a walk, ready to be drawn as the mountain that was climbed. */
class Hills private constructor(val heights: List<Float>, val along: List<Double>) {
    val lengthM = along.last().coerceAtLeast(1.0)
    val low = heights.min()
    val high = heights.max()
    val top = heights.indexOf(high)

    private val range = high - low

    /** How much of the picture the hills fill. Most walks near home have small hills, so 25 m are already a full mountain. */
    val reach = (range / FULL_MOUNTAIN_M).coerceAtMost(1f).pow(0.6f)

    /** How high up point [i] is in the picture, from 0 to at most 1. */
    fun level(i: Int): Float = if (range == 0f) 0f else (heights[i] - low) / range * reach

    /** The point after this [fraction] of the way. */
    fun indexAt(fraction: Double): Int =
        along.binarySearch(fraction.coerceIn(0.0, 1.0) * lengthM).let { if (it >= 0) it else (-it - 1).coerceAtMost(along.lastIndex) }

    /** Each larger way down, from a peak to the valley after it. These sides lie in the shade. */
    val descents: List<IntRange> = buildList {
        val enough = maxOf(range * 0.12f, 2f)
        var peak = 0
        var valley = 0
        var falling = false
        heights.forEachIndexed { i, h ->
            if (falling) {
                if (h < heights[valley]) valley = i
                if (h > heights[valley] + enough) {
                    add(peak..valley)
                    falling = false
                    peak = i
                }
            } else {
                if (h > heights[peak]) peak = i
                if (h < heights[peak] - enough) {
                    falling = true
                    valley = i
                }
            }
        }
        if (falling) add(peak..valley)
    }

    companion object {
        private const val FULL_MOUNTAIN_M = 25f

        /** Null if too many heights are unknown, as after a walk without internet. */
        fun of(points: List<TrackPoint>): Hills? {
            val known = points.filter { it.height != null }
            if (known.size < 2 || known.size < points.size * 0.9) return null
            return Hills(
                known.map { it.height!! },
                known.zipWithNext().runningFold(0.0) { sum, (a, b) -> sum + distanceM(a.position, b.position) },
            )
        }
    }
}

private const val STOREY_M = 3

/** The floor of a building that is as high up as [climbM]. Null if it is not worth mentioning. */
fun storey(climbM: Int?): Int? = climbM?.let { it / STOREY_M }?.takeIf { it >= 2 }
