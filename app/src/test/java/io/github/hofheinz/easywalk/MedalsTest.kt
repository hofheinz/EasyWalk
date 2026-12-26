package io.github.hofheinz.easywalk

import io.github.hofheinz.easywalk.core.EarnedMedal
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Holiday
import io.github.hofheinz.easywalk.core.LatLon
import io.github.hofheinz.easywalk.core.Medal
import io.github.hofheinz.easywalk.core.MedalState
import io.github.hofheinz.easywalk.core.ShownFact
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.earnedMedals
import io.github.hofheinz.easywalk.core.easterSunday
import io.github.hofheinz.easywalk.core.extraLapMinutes
import io.github.hofheinz.easywalk.core.holiday
import io.github.hofheinz.easywalk.core.medalStates
import io.github.hofheinz.easywalk.core.suggestedMedal
import io.github.hofheinz.easywalk.core.usualMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class MedalsTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun time(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    private fun walk(start: String, minutes: Int = 20, climb: Int = 0, km: Double = 1.0, line: List<LatLon> = emptyList()) =
        time(start).let { WalkSummary(it, it, it + minutes * 60_000L, km * 1000, climb, line) }

    /** One walk a day at 10 o'clock, from Tuesday, 6 April 2027 on. */
    private fun daily(count: Int, minutes: Int = 20) = (0 until count).map { walk("2027-04-06T10:00".plusDays(it), minutes) }

    private fun String.plusDays(days: Int) = LocalDateTime.parse(this).plusDays(days.toLong()).toString()

    private fun earned(medal: Medal, walks: List<WalkSummary>, goal: Int = 60, facts: List<ShownFact> = emptyList()) =
        earnedMedals(walks, facts, goal, zone).filter { it.medal == medal }

    private fun levels(medal: Medal, walks: List<WalkSummary>, goal: Int = 60) = earned(medal, walks, goal).map { it.level }

    private fun state(medal: Medal, walks: List<WalkSummary>, now: Long) =
        medalStates(walks, emptyList(), earnedMedals(walks, emptyList(), 60, zone), 60, now, zone).find { it.medal == medal }

    @Test
    fun `the first walk earns a medal, a recording by mistake does not`() {
        assertEquals(emptyList<EarnedMedal>(), earnedMedals(listOf(walk("2027-04-06T10:00", minutes = 3)), emptyList(), 60, zone))
        val walk = walk("2027-04-06T10:00")
        assertEquals(listOf(EarnedMedal(Medal.FIRST_STEP, 1, walk.id, walk.endedAt)), earnedMedals(listOf(walk), emptyList(), 60, zone))
    }

    @Test
    fun `a long walk earns several stars at once, half an hour the first`() {
        assertEquals(emptyList<Int>(), levels(Medal.LONG_BREATH, listOf(walk("2027-04-06T10:00", 29))))
        assertEquals(listOf(1), levels(Medal.LONG_BREATH, listOf(walk("2027-04-06T10:00", 30))))
        assertEquals(listOf(1, 2, 3), levels(Medal.LONG_BREATH, listOf(walk("2027-04-06T10:00", 95))))
    }

    @Test
    fun `every star belongs to the walk that earned it`() {
        val walks = daily(5)
        assertEquals(listOf(walks[2].id, walks[4].id), earned(Medal.LUCKY_STREAK, walks.shuffled()).map { it.walkId })
    }

    @Test
    fun `days in a row`() {
        assertEquals(listOf(1), levels(Medal.LUCKY_STREAK, daily(3) + walk("2027-04-08T17:00")))
        assertEquals("a gap starts anew", emptyList<Int>(), levels(Medal.LUCKY_STREAK, daily(2) + walk("2027-04-09T10:00")))
        // Also when the clocks change, on 28 March 2027.
        assertEquals(listOf(1), levels(Medal.LUCKY_STREAK, listOf("2027-03-27T23:30", "2027-03-28T23:30", "2027-03-29T00:30").map { walk(it) }))
        val walks = daily(4)
        val yesterday = walks.last().endedAt
        assertEquals(4, state(Medal.LUCKY_STREAK, walks, yesterday + 24 * 3_600_000L)!!.value)
        assertEquals("nothing is said about a series that is over", 0, state(Medal.LUCKY_STREAK, walks, yesterday + 60 * 3_600_000L)!!.value)
        assertEquals("but the star stays", 1, state(Medal.LUCKY_STREAK, walks, yesterday + 60 * 3_600_000L)!!.level)
    }

    @Test
    fun `the weekly goal is the walker's own`() {
        val week = listOf(walk("2027-04-06T10:00", 25), walk("2027-04-08T10:00", 25))
        assertEquals(emptyList<Int>(), levels(Medal.KEPT_PROMISE, week, goal = 60))
        assertEquals(listOf(1), levels(Medal.KEPT_PROMISE, week, goal = 50))
        assertEquals("across two weeks", emptyList<Int>(), levels(Medal.KEPT_PROMISE, listOf(week[0], walk("2027-04-13T10:00", 25)), goal = 50))
    }

    @Test
    fun `an extra lap is measured by the walker's usual walk`() {
        assertNull(usualMinutes(daily(4)))
        assertEquals(15, usualMinutes(daily(5, minutes = 15)))
        assertEquals(20, extraLapMinutes(15))
        assertEquals(50, extraLapMinutes(40))
        assertEquals(55, extraLapMinutes(42))
        fun after(usual: Int, minutes: Int) = levels(Medal.EXTRA_LAP, daily(5, usual) + walk("2027-04-20T10:00", minutes))
        assertEquals("20 minutes are much for one", listOf(1), after(15, 20))
        assertEquals("and little for another", emptyList<Int>(), after(40, 45))
        assertEquals(listOf(1), after(40, 50))
        assertEquals("nothing is usual yet", emptyList<Int>(), levels(Medal.EXTRA_LAP, daily(4, 15) + walk("2027-04-20T10:00", 90)))
    }

    @Test
    fun `paths are told apart`() {
        fun path(north: Double) = (0..20).map { LatLon(50.0 + north, 9.0 + it * 0.001) }
        val walks = (0 until 6).map { i -> walk("2027-04-06T10:00".plusDays(i * 3), line = if (i == 5) path(0.01) else if (i % 2 == 0) path(0.0) else path(0.0).reversed(), km = 1.4) }
        assertEquals("both directions are the same path", listOf(walks[4].id), earned(Medal.HOME_TURF, walks).map { it.walkId })
        assertEquals(2, state(Medal.EXPLORER, walks, walks.last().endedAt)!!.value)
        assertEquals("no GPS, no path", 0, state(Medal.EXPLORER, daily(3), walks.last().endedAt)!!.value)
    }

    @Test
    fun `small hills are enough for the first star`() {
        assertEquals(listOf(1), levels(Medal.MOUNTAIN_GOAT, listOf(walk("2027-04-06T10:00", climb = 36))))
    }

    @Test
    fun `time of day and time of year`() {
        val early = listOf("2027-01-03T08:59", "2027-02-07T07:10", "2027-12-05T06:00").map { walk(it) }
        assertEquals(listOf(1), levels(Medal.EARLY_BIRD, early))
        assertEquals("three Sundays in winter", listOf(1), levels(Medal.SUNDAY, early))
        assertEquals(listOf(1), levels(Medal.WINTER, early))
        assertEquals("three different months", listOf(1), levels(Medal.ALL_YEAR, early))
        assertEquals(emptyList<Int>(), levels(Medal.EARLY_BIRD, early.drop(1) + walk("2027-12-06T09:00")))
        assertEquals(listOf(1), levels(Medal.EVENING_GLOW, listOf("2027-05-04T18:00", "2027-05-05T20:10", "2027-05-06T19:00").map { walk(it) }))
        assertEquals(listOf(1), levels(Medal.FAITHFUL, (0..3).map { walk("2027-04-06T10:00".plusDays(it * 21)) }))
    }

    @Test
    fun `holidays move with Easter`() {
        assertEquals(LocalDate.of(2026, 4, 5), easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), easterSunday(2027))
        assertEquals(LocalDate.of(2038, 4, 25), easterSunday(2038))
        assertEquals(Holiday.EASTER, holiday(LocalDate.of(2027, 3, 29)))
        assertNull(holiday(LocalDate.of(2027, 3, 30)))
        assertEquals("two days of Christmas are one holiday", listOf(1), levels(Medal.HOLIDAY, listOf("2027-12-25T14:00", "2027-12-26T14:00").map { walk(it) }))
        assertEquals(listOf(1, 2), levels(Medal.HOLIDAY, listOf("2027-12-25T14:00", "2028-01-01T14:00", "2028-05-01T14:00").map { walk(it) }))
    }

    @Test
    fun `distance and facts add up`() {
        assertEquals(listOf(1), levels(Medal.LONG_DISTANCE, (0 until 21).map { walk("2027-04-06T10:00".plusDays(it), km = 2.0) }))
        val walks = daily(6)
        val facts = walks.mapIndexed { i, w -> ShownFact(Fact.entries[i.coerceAtMost(4)], w.id, w.endedAt) }
        assertEquals(listOf(walks[4].id), earned(Medal.CURIOUS, walks, facts = facts).map { it.walkId })
        val deleted = facts.map { if (it.walkId == walks[0].id) it.copy(walkId = 1) else it }
        assertEquals("a fact stays when its walk is deleted", 1, earned(Medal.CURIOUS, walks.drop(1), facts = deleted).size)
    }

    @Test
    fun `coming back after a break is a surprise`() {
        val before = daily(2)
        assertNull("nobody should take a break for it", state(Medal.NEW_START, before, before.last().endedAt))
        val after = before + walk("2027-04-25T10:00")
        assertEquals(1, state(Medal.NEW_START, after, after.last().endedAt)!!.level)
    }

    @Test
    fun `suggestions are close to what has been reached`() {
        val walks = daily(8, minutes = 28)
        val now = walks.last().endedAt
        val states = medalStates(walks, emptyList(), earnedMedals(walks, emptyList(), 60, zone), 60, now, zone)
        val next = suggestedMedal(states, walks, now, zone)!!
        val share = { s: MedalState -> s.value.toDouble() / s.next!! }
        assertTrue("$next", share(next) >= 0.5)
        val turns = (0..2).map { suggestedMedal(states, walks + daily(it).map { w -> w.copy(id = w.id + 1) }, now, zone)!!.medal }
        assertEquals("they take turns", 3, turns.toSet().size)
        assertEquals(Medal.HOLIDAY, suggestedMedal(states, walks, time("2027-04-28T10:00"), zone)!!.medal)
        assertTrue("winter only counts in winter", suggestedMedal(states.filter { it.medal == Medal.WINTER }, walks, now, zone) == null)
    }

    @Test
    fun `the suggestion never fails`() {
        assertEquals(1, suggestedMedal(medalStates(emptyList(), emptyList(), emptyList(), 60, 0, zone), emptyList(), time("2027-07-01T10:00"), zone)!!.next)
        assertNull(suggestedMedal(emptyList(), emptyList(), time("2027-07-01T10:00"), zone))
    }
}
