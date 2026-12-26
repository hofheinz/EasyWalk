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
        assertEquals(1f, hills.level(2))
        assertEquals(0f, hills.level(0))
        assertEquals(6, hills.along.size)
        assertEquals(hills.lengthM, hills.along.last(), 0.0)
    }

    @Test
    fun `a small dip is not a valley`() = assertEquals(listOf(3..4), hills(200f, 260f, 255f, 300f, 200f)!!.descents)

    @Test
    fun `a flat walk stays flat`() {
        val hills = hills(12f, 13f, 12f, 14f, 12f)!!
        assertTrue("${hills.reach}", hills.reach < 0.25f)
        assertTrue(hills.descents.isEmpty())
        assertEquals(0f, hills(5f, 5f, 5f)!!.level(1))
    }

    @Test
    fun `small hills are something to look at`() {
        assertEquals(1f, hills(400f, 425f)!!.reach)
        assertTrue(hills(400f, 415f)!!.reach > 0.7f)
        assertTrue("and a larger hill is never lower", listOf(2f, 5f, 9f, 14f, 20f, 25f, 80f).map { hills(0f, it)!!.reach }.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `finds the place after a part of the way`() {
        val hills = hills(200f, 260f, 300f, 240f, 280f)!!
        assertEquals(listOf(0, 1, 2, 4, 4), listOf(0.0, 0.2, 0.4, 1.0, 1.7).map(hills::indexAt))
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
