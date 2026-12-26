package io.github.hofheinz.easywalk.core

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.min
import kotlin.math.sinh
import kotlin.math.tan

/**
 * Fits a walk into a picture of a map. Sizes are in the units of the map, in which the whole world is 512 wide at zoom 0.
 * Knowing the projection, the walk can also be drawn if the map itself could not be loaded.
 */
class PictureFrame(places: List<LatLon>, private val width: Double, private val height: Double, margin: Double, marginTop: Double = margin) {
    private val xs = places.map { x(it) }
    private val ys = places.map { y(it) }
    val zoom: Double
    val center: LatLon
    private val scale: Double
    private val centerX: Double
    private val centerY: Double

    init {
        val w = (xs.max() - xs.min()).coerceAtLeast(1e-9)
        val h = (ys.max() - ys.min()).coerceAtLeast(1e-9)
        zoom = min(log2(min((width - 2 * margin) / w, (height - margin - marginTop) / h) / WORLD), MAX_ZOOM)
        scale = WORLD * Math.pow(2.0, zoom)
        centerX = (xs.max() + xs.min()) / 2
        centerY = (ys.max() + ys.min()) / 2 - (marginTop - margin) / 2 / scale
        center = LatLon(Math.toDegrees(atan(sinh(PI * (1 - 2 * centerY)))), centerX * 360 - 180)
    }

    /** Where [place] is in the picture, from the top left. */
    fun at(place: LatLon): Pair<Double, Double> = width / 2 + (x(place) - centerX) * scale to height / 2 + (y(place) - centerY) * scale

    private fun x(p: LatLon) = (p.lon + 180) / 360

    private fun y(p: LatLon) = (1 - ln(tan(PI / 4 + Math.toRadians(p.lat) / 2)) / PI) / 2

    private companion object {
        const val WORLD = 512.0
        const val MAX_ZOOM = 16.0
    }
}
