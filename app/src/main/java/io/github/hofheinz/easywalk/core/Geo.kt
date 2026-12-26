package io.github.hofheinz.easywalk.core

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLon(val lat: Double, val lon: Double)

/**
 * One accepted GPS position. [height] is the height of the ground there, once known. [added] points were
 * not recorded but drawn on the map afterwards.
 */
data class TrackPoint(val time: Long, val lat: Double, val lon: Double, val height: Float? = null, val added: Boolean = false) {
    val position get() = LatLon(lat, lon)
}

private const val EARTH_RADIUS_M = 6_371_008.8

fun distanceM(a: LatLon, b: LatLon): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) +
        cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
}

fun lengthM(line: List<LatLon>): Double = line.zipWithNext().sumOf { (a, b) -> distanceM(a, b) }

/** Position in metres on a flat plane around [origin]. Accurate enough over the length of a walk. */
internal fun LatLon.toPlane(origin: LatLon): Pair<Double, Double> {
    val perDegree = EARTH_RADIUS_M * PI / 180
    return Pair((lon - origin.lon) * perDegree * cos(Math.toRadians(origin.lat)), (lat - origin.lat) * perDegree)
}

private fun distanceToSegment(p: LatLon, a: LatLon, b: LatLon): Double {
    val (px, py) = p.toPlane(a)
    val (bx, by) = b.toPlane(a)
    val len2 = bx * bx + by * by
    val t = if (len2 == 0.0) 0.0 else ((px * bx + py * by) / len2).coerceIn(0.0, 1.0)
    return hypot(px - t * bx, py - t * by)
}

/** Douglas-Peucker: drops points that lie within [toleranceM] of the simplified line. */
fun simplify(line: List<LatLon>, toleranceM: Double): List<LatLon> {
    if (line.size < 3) return line
    val keep = BooleanArray(line.size)
    keep[0] = true
    keep[line.lastIndex] = true
    val open = ArrayDeque<Pair<Int, Int>>()
    open.add(0 to line.lastIndex)
    while (open.isNotEmpty()) {
        val (from, to) = open.removeLast()
        var worst = 0.0
        var at = -1
        for (i in from + 1 until to) {
            val d = distanceToSegment(line[i], line[from], line[to])
            if (d > worst) {
                worst = d
                at = i
            }
        }
        if (at >= 0 && worst > toleranceM) {
            keep[at] = true
            open.add(from to at)
            open.add(at to to)
        }
    }
    return line.filterIndexed { i, _ -> keep[i] }
}

/** Whether two walks followed the same path, in either direction. */
fun isSameRoute(a: List<LatLon>, b: List<LatLon>): Boolean {
    if (a.size < 2 || b.size < 2) return false
    val la = lengthM(a)
    val lb = lengthM(b)
    if (la < 300 || lb < 300 || la / lb !in 0.8..1.25) return false
    return covers(a, b) && covers(b, a)
}

private const val SAME_ROUTE_M = 60.0

/** Whether at least 90 % of [other] is close to [line]. */
private fun covers(line: List<LatLon>, other: List<LatLon>): Boolean {
    val samples = resample(other, 60)
    var missesLeft = samples.size - ceil(samples.size * 0.9).toInt()
    var segment = 0
    for (p in samples) {
        // The next position is usually near the same part of the line as the one before.
        val near = (0..line.size - 2).firstOrNull { k ->
            val i = (segment + k) % (line.size - 1)
            distanceToSegment(p, line[i], line[i + 1]) < SAME_ROUTE_M
        }
        if (near != null) segment = (segment + near) % (line.size - 1) else if (--missesLeft < 0) return false
    }
    return true
}

/** [count] positions spread evenly along [line]. */
fun resample(line: List<LatLon>, count: Int): List<LatLon> {
    if (line.size < 2 || count < 2) return line
    val total = lengthM(line)
    val result = ArrayList<LatLon>(count)
    var segment = 0
    var before = 0.0
    var length = distanceM(line[0], line[1])
    for (i in 0 until count) {
        val target = total * i / (count - 1)
        while (before + length < target && segment < line.size - 2) {
            before += length
            segment++
            length = distanceM(line[segment], line[segment + 1])
        }
        val f = if (length == 0.0) 0.0 else ((target - before) / length).coerceIn(0.0, 1.0)
        val a = line[segment]
        val b = line[segment + 1]
        result += LatLon(a.lat + f * (b.lat - a.lat), a.lon + f * (b.lon - a.lon))
    }
    return result
}

/** The widely used "encoded polyline" text format. */
object Polyline {
    fun encode(line: List<LatLon>, precision: Double = 1e5): String = buildString {
        var lastLat = 0L
        var lastLon = 0L
        for (p in line) {
            val lat = Math.round(p.lat * precision)
            val lon = Math.round(p.lon * precision)
            for (delta in longArrayOf(lat - lastLat, lon - lastLon)) {
                var v = if (delta < 0) (delta shl 1).inv() else delta shl 1
                while (v >= 32) {
                    append(((32L or (v and 31)) + 63).toInt().toChar())
                    v = v shr 5
                }
                append((v + 63).toInt().toChar())
            }
            lastLat = lat
            lastLon = lon
        }
    }

    fun decode(text: String, precision: Double = 1e5): List<LatLon> {
        val result = ArrayList<LatLon>()
        var i = 0
        var lat = 0L
        var lon = 0L
        fun next(): Long {
            var shift = 0
            var value = 0L
            while (true) {
                val c = text[i++].code - 63
                value = value or ((c and 31).toLong() shl shift)
                shift += 5
                if (c < 32) break
            }
            return if (value and 1L != 0L) (value shr 1).inv() else value shr 1
        }
        while (i < text.length) {
            lat += next()
            lon += next()
            result += LatLon(lat / precision, lon / precision)
        }
        return result
    }
}
