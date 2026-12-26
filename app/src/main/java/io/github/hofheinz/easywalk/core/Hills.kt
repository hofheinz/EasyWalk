package io.github.hofheinz.easywalk.core

/** The hills of a walk, ready to be drawn as the mountain that was climbed. */
class Hills private constructor(val heights: List<Float>, val along: List<Double>) {
    val lengthM = along.last().coerceAtLeast(1.0)
    val low = heights.min()
    val high = heights.max()
    val top = heights.indexOf(high)

    /** The real difference, or at least 40 m, so that a flat walk looks flat. */
    val span = maxOf(high - low, MIN_SPAN_M)

    /** Each larger way down, from a peak to the valley after it. These sides lie in the shade. */
    val descents: List<IntRange> = buildList {
        val enough = span * 0.12f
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
        private const val MIN_SPAN_M = 40f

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
