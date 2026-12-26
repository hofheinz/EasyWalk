package io.github.hofheinz.easywalk

import io.github.hofheinz.easywalk.core.Area
import io.github.hofheinz.easywalk.core.Highlight
import io.github.hofheinz.easywalk.core.Landmark
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Polyline
import io.github.hofheinz.easywalk.core.Region
import io.github.hofheinz.easywalk.core.TrackFilter
import io.github.hofheinz.easywalk.core.TrackPoint
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.climbM
import io.github.hofheinz.easywalk.core.distanceM
import io.github.hofheinz.easywalk.core.highlightFor
import io.github.hofheinz.easywalk.core.isSameRoute
import io.github.hofheinz.easywalk.core.landmarksAround
import io.github.hofheinz.easywalk.core.lengthM
import io.github.hofheinz.easywalk.core.minutesPerWeek
import io.github.hofheinz.easywalk.core.nextLandmark
import io.github.hofheinz.easywalk.core.simplify
import io.github.hofheinz.easywalk.core.walksPerWeek
import io.github.hofheinz.easywalk.data.terrariumHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class CoreTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val home = LatLon(50.45, 9.93)

    private fun offset(from: LatLon, east: Double, north: Double) =
        LatLon(from.lat + north / 111_195, from.lon + east / (111_195 * cos(Math.toRadians(from.lat))))

    private fun loop(centre: LatLon, radius: Double) =
        (0..60).map { offset(centre, radius * cos(it * Math.PI / 30), radius * sin(it * Math.PI / 30)) }

    private fun time(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun walk(id: Long, start: String, minutes: Int = 60, km: Double = 4.0, climb: Int? = 20, line: List<LatLon> = emptyList()) =
        time(start).let { WalkSummary(id, it, it + minutes * 60_000L, km * 1000, climb, line) }

    /**
     * Feeds the filter fixes as a phone produces them: every two seconds, off by a few metres, and with an
     * error that drifts slowly instead of averaging out.
     */
    private fun recorded(path: List<LatLon>, noiseM: Double, accuracy: Float, seed: Long): List<TrackPoint> {
        val random = Random(seed)
        val filter = TrackFilter()
        val keep = 0.93
        var east = random.nextGaussian() * noiseM
        var north = random.nextGaussian() * noiseM
        return path.mapIndexedNotNull { i, p ->
            east = keep * east + sqrt(1 - keep * keep) * noiseM * random.nextGaussian()
            north = keep * north + sqrt(1 - keep * keep) * noiseM * random.nextGaussian()
            val fix = offset(p, east, north)
            filter.add(i * 2000L, fix.lat, fix.lon, accuracy)
        }
    }

    @Test
    fun walkedDistanceIsRightDespiteGpsNoise() {
        // An hour at 1.2 m/s along gentle bends.
        val path = (0..1800).map { offset(home, it * 2.4, 60 * sin(it / 60.0)) }
        val real = lengthM(path)
        for ((noise, accuracy) in listOf(2.0 to 4f, 4.0 to 8f, 7.0 to 15f)) {
            val errors = (1L..10L).map { lengthM(recorded(path, noise, accuracy, it).map(TrackPoint::position)) / real - 1 }
            println("noise $noise m: distance off by ${errors.map { "%.1f%%".format(it * 100) }}")
            assertTrue("noise $noise: $errors", errors.all { it in -0.05..0.08 })
        }
    }

    @Test
    fun standingStillAddsAlmostNothing() {
        val still = List(900) { home }
        for (seed in 1L..10L) {
            val metres = lengthM(recorded(still, 4.0, 8f, seed).map(TrackPoint::position))
            println("half an hour on a bench: $metres m")
            assertTrue("$metres", metres < 250)
        }
    }

    @Test
    fun filterDropsBadFixesButRecovers() {
        val filter = TrackFilter()
        assertNull(filter.add(0, home.lat, home.lon, 80f))
        assertTrue(filter.add(2000, home.lat, home.lon, 5f) != null)
        val far = offset(home, 3000.0, 0.0)
        assertNull(filter.add(4000, far.lat, far.lon, 5f))
        // If the phone keeps insisting, the walker really is there.
        val later = (3..12).mapNotNull { filter.add(it * 2000L, far.lat, far.lon, 5f) }
        assertTrue(distanceM(later.last().position, far) < 20)
    }

    @Test
    fun climbIgnoresWobbles() {
        assertEquals(0, climbM(List(200) { 400f + (it % 2) * 1.5f }))
        val hill = (0..100).map { 400f + it } + (0..100).map { 500f - it }
        assertEquals(100.0, climbM(hill)!!.toDouble(), 2.0)
        assertEquals(200.0, climbM(hill + hill)!!.toDouble(), 4.0)
        assertNull(climbM(List(10) { null }))
        assertNull(climbM(hill.mapIndexed { i, h -> h.takeIf { i % 2 == 0 } }))
    }

    @Test
    fun polylineAndHeightsDecode() {
        val line = loop(home, 500.0)
        val back = Polyline.decode(Polyline.encode(line))
        assertEquals(line.size, back.size)
        line.zip(back).forEach { (a, b) -> assertTrue(distanceM(a, b) < 1.5) }
        assertEquals(LatLon(38.5, -120.2), Polyline.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@").first())
        assertEquals(0.0, terrariumHeight(0xFF800000.toInt()), 0.0)
        assertEquals(408.5, terrariumHeight(0xFF819880.toInt()), 0.0)
    }

    @Test
    fun simplifyKeepsTheShape() {
        val line = loop(home, 500.0)
        val simple = simplify(line, 6.0)
        assertTrue(simple.size < line.size / 2)
        assertEquals(lengthM(line), lengthM(simple), lengthM(line) * 0.02)
    }

    @Test
    fun regionPicksTheRightMap() {
        assertEquals(Region.GERMANY, Region.of(home))
        assertEquals(Region.GERMANY, Region.of(LatLon(53.17, 13.62)))
        assertEquals(Region.GERMANY, Region.of(LatLon(54.90, 8.33)))
        assertEquals(Region.GERMANY, Region.of(LatLon(47.56, 10.70)))
        assertEquals(Region.SWITZERLAND, Region.of(LatLon(47.35, 8.49)))
        assertEquals(Region.SWITZERLAND, Region.of(LatLon(46.0, 8.95)))
        assertEquals(Region.ELSEWHERE, Region.of(LatLon(48.2, 16.4)))
        assertEquals(Region.ELSEWHERE, Region.of(LatLon(48.58, 7.72)))
    }

    @Test
    fun sameRouteIsRecognisedInBothDirections() {
        val line = loop(home, 500.0)
        val again = line.map { offset(it, 12.0, -9.0) }
        assertTrue(isSameRoute(line, again))
        assertTrue(isSameRoute(line, again.reversed()))
        assertFalse(isSameRoute(line, loop(offset(home, 300.0, 0.0), 500.0)))
        assertFalse(isSameRoute(line, line.take(30)))
    }

    @Test
    fun weeksStartOnMondayAndSkipAccidentalRecordings() {
        val walks = listOf(
            walk(1, "2026-10-04T10:00"),
            walk(2, "2026-10-05T00:30"),
            walk(3, "2026-10-08T10:00"),
            walk(4, "2026-10-08T12:00", minutes = 2),
        )
        assertEquals(listOf(0, 1, 2), walksPerWeek(walks, time("2026-10-08T20:00"), zone, 3))
        assertEquals("every minute counts", listOf(0, 60, 122), minutesPerWeek(walks, time("2026-10-08T20:00"), zone, 3))
    }

    @Test
    fun landmarks() {
        assertEquals(Landmark.COLOGNE_CATHEDRAL, nextLandmark(0))
        assertEquals(Landmark.SAENTIS, nextLandmark(1840))
        assertNull(nextLandmark(9000))
        assertEquals(listOf(Landmark.BROCKEN, Landmark.RIGI, Landmark.SAENTIS, Landmark.ZUGSPITZE), landmarksAround(1840))
        assertEquals(Landmark.entries.take(4), landmarksAround(0))
        assertEquals(Landmark.entries.takeLast(4), landmarksAround(20000))
    }

    @Test
    fun highlights() {
        val route = loop(home, 600.0)
        val past = listOf(
            walk(1, "2026-09-01T10:00", km = 9.0, climb = 100, line = route),
            walk(2, "2026-09-02T10:00", climb = 10),
            walk(3, "2026-09-15T10:00", climb = 10),
        )
        fun after(walk: WalkSummary, earlier: List<WalkSummary> = past) = highlightFor(walk, earlier + walk, 150, zone)
        assertEquals(Highlight.FirstWalk, after(walk(9, "2026-10-01T10:00"), emptyList()))
        assertEquals(Highlight.LandmarkReached(Landmark.COLOGNE_CATHEDRAL), after(walk(9, "2026-10-01T10:00", climb = 40)))
        assertEquals(Highlight.LongestWalk, after(walk(9, "2026-10-01T10:00", km = 12.0, climb = 0)))
        assertEquals(Highlight.RouteAgain(2, 5), after(walk(9, "2026-10-01T10:00", minutes = 55, climb = 0, line = route)))
        // Slower than last time is never mentioned.
        assertEquals(Highlight.RouteAgain(2, 0), after(walk(9, "2026-10-01T10:00", minutes = 75, climb = 0, line = route)))
        assertEquals(Highlight.WalkCount(4), after(walk(9, "2026-10-01T10:00", climb = null)))
        val busyWeek = past + walk(4, "2026-09-28T10:00", climb = 0) + walk(5, "2026-09-29T10:00", climb = 0)
        assertEquals(Highlight.WeeklyGoalReached(180), after(walk(9, "2026-10-01T10:00", climb = 0), busyWeek))
    }

    @Test
    fun `an area at the border needs both maps`() {
        assertEquals(setOf(Region.GERMANY), Area.around(LatLon(50.459, 9.930), 15_000.0).regions)
        assertEquals(setOf(Region.GERMANY, Region.SWITZERLAND), Area.around(LatLon(47.66, 9.17), 15_000.0).regions)
        val area = Area.around(LatLon(50.459, 9.930), 15_000.0)
        assertEquals(15_000.0, area.widthM, 30.0)
        assertEquals(15_000.0, area.heightM, 30.0)
        assertEquals(50, area.megabytes)
    }
}
