package io.github.hofheinz.easywalk

import io.github.hofheinz.easywalk.core.Hills
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.storey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HillsTest {
    private fun hills(vararg heights: Float?) = Hills.of(heights.mapIndexed { i, h -> TrackPoint(i * 1000L, 50.0 + i * 0.001, 9.0, h) })

    @Test
    fun `finds the top and the sides in the shade`() {
        val hills = hills(200f, 260f, 300f, 240f, 280f, 210f)!!
        assertEquals(2, hills.top)
        assertEquals(listOf(2..3, 4..5), hills.descents)
        assertEquals(100f, hills.span)
        assertEquals(6, hills.along.size)
        assertEquals(hills.lengthM, hills.along.last(), 0.0)
    }

    @Test
    fun `a small dip is not a valley`() = assertEquals(listOf(3..4), hills(200f, 260f, 255f, 300f, 200f)!!.descents)

    @Test
    fun `a flat walk stays flat`() {
        val hills = hills(12f, 13f, 12f, 14f, 12f)!!
        assertEquals(40f, hills.span)
        assertTrue(hills.descents.isEmpty())
    }

    @Test
    fun `needs nearly all heights`() {
        assertNull(hills())
        assertNull(hills(100f))
        assertNull(hills(100f, null, 120f, 130f))
        assertEquals(10, hills(*Array(11) { if (it == 4) null else 100f + it })!!.heights.size)
    }

    @Test
    fun storeys() {
        assertEquals(32, storey(96))
        assertEquals(2, storey(6))
        assertNull(storey(5))
        assertNull(storey(null))
    }
}
