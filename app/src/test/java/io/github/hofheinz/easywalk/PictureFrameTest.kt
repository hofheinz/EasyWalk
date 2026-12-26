package io.github.hofheinz.easywalk

import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.PictureFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureFrameTest {
    private val walk = listOf(LatLon(50.455, 9.921), LatLon(50.463, 9.930), LatLon(50.459, 9.939))

    @Test
    fun `the whole walk is inside the margins`() {
        val frame = PictureFrame(walk, 360.0, 262.0, 24.0, marginTop = 44.0)
        val places = walk.map(frame::at)
        places.forEach { (x, y) -> assertTrue("$x $y", x in 23.99..336.01 && y in 43.99..238.01) }
        assertTrue("and fills them in one direction", places.any { it.second < 44.01 } || places.any { it.first < 24.01 })
        val (x, y) = frame.at(frame.center)
        assertEquals(180.0, x, 1e-6)
        assertEquals(131.0, y, 1e-6)
    }

    /** At zoom z, a map of the world is 512 * 2^z wide. */
    @Test
    fun `uses the scale of the map`() {
        val frame = PictureFrame(walk, 360.0, 262.0, 24.0)
        val degree = frame.at(LatLon(50.459, 10.930)).first - frame.at(LatLon(50.459, 9.930)).first
        assertEquals(512 * Math.pow(2.0, frame.zoom) / 360, degree, 1e-6)
    }

    @Test
    fun `does not go too close`() = assertEquals(16.0, PictureFrame(listOf(walk[0], walk[0]), 360.0, 262.0, 24.0).zoom, 0.0)
}
