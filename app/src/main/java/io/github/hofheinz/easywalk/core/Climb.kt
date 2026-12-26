package io.github.hofheinz.easywalk.core

import kotlin.math.roundToInt

/**
 * Metres climbed along a walk.
 *
 * A rise only counts once it exceeds [THRESHOLD_M]. Without that, every small wobble in the data would
 * count as climbing and a flat walk would show a hill.
 */
fun climbM(heights: List<Float?>): Int? {
    val known = heights.filterNotNull()
    // Mostly unknown heights, for example without internet: better no number than a wrong one.
    if (known.size < 2 || known.size < heights.size * 0.9) return null
    val smooth = known.indices.map { i ->
        val from = maxOf(0, i - 1)
        val to = minOf(known.lastIndex, i + 1)
        (from..to).sumOf { known[it].toDouble() } / (to - from + 1)
    }
    var climbed = 0.0
    var low = smooth.first()
    var high = low
    var rising = false
    for (h in smooth) {
        if (rising) {
            if (h > high) high = h
            if (h < high - THRESHOLD_M) {
                climbed += high - low
                rising = false
                low = h
            }
        } else {
            if (h < low) low = h
            if (h > low + THRESHOLD_M) {
                rising = true
                high = h
            }
        }
    }
    if (rising) climbed += high - low
    return climbed.roundToInt()
}

private const val THRESHOLD_M = 3.0
