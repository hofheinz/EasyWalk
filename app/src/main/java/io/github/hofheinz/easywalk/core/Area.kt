package io.github.hofheinz.easywalk.core

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.tan

private const val M_PER_DEGREE = 111_195.0
private const val GRID = 12

/** A rectangle on the map. */
data class Area(val south: Double, val west: Double, val north: Double, val east: Double) {
    val center get() = LatLon((south + north) / 2, (west + east) / 2)
    val widthM get() = distanceM(LatLon(center.lat, west), LatLon(center.lat, east))
    val heightM get() = distanceM(LatLon(south, west), LatLon(north, west))

    operator fun contains(p: LatLon) = p.lat in south..north && p.lon in west..east

    /** The maps that are needed here. Near a border there are several. */
    val regions: Set<Region>
        get() = (0..GRID).flatMap { i ->
            (0..GRID).map { j -> Region.of(LatLon(south + (north - south) * i / GRID, west + (east - west) * j / GRID)) }
        }.toSet()

    /** About how much a detailed map of this area needs, rounded up. City maps are the largest. */
    val megabytes get() = ceil(regions.size * (8 + 0.18 * widthM * heightM / 1e6) / 10).toInt() * 10

    /** The map tiles that cover this area, as x and y. */
    fun tiles(zoom: Int): List<Pair<Int, Int>> {
        val n = 1 shl zoom
        fun x(lon: Double) = floor((lon + 180) / 360 * n).toInt().coerceIn(0, n - 1)
        fun y(lat: Double) = floor((1 - asinh(tan(Math.toRadians(lat))) / PI) / 2 * n).toInt().coerceIn(0, n - 1)
        return (x(west)..x(east)).flatMap { x -> (y(north)..y(south)).map { y -> x to y } }
    }

    companion object {
        /** A square with sides of [sideM] metres. */
        fun around(center: LatLon, sideM: Double): Area {
            val dLat = sideM / 2 / M_PER_DEGREE
            val dLon = dLat / cos(Math.toRadians(center.lat))
            return Area(center.lat - dLat, center.lon - dLon, center.lat + dLat, center.lon + dLon)
        }
    }
}
