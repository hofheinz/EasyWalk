package io.github.hofheinz.easywalk

import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Feeling
import io.github.hofheinz.easywalk.core.FeelingRecord
import io.github.hofheinz.easywalk.core.Highlight
import io.github.hofheinz.easywalk.core.Praise
import io.github.hofheinz.easywalk.core.WalkSummary
import io.github.hofheinz.easywalk.core.Weeks
import io.github.hofheinz.easywalk.core.factFor
import io.github.hofheinz.easywalk.core.feelingRecord
import io.github.hofheinz.easywalk.core.highlightFor
import io.github.hofheinz.easywalk.core.oftenWorse
import io.github.hofheinz.easywalk.core.praiseFor
import io.github.hofheinz.easywalk.core.weeksFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class EncouragementTest {
    private val zone = ZoneId.of("Europe/Berlin")

    private fun time(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()

    private fun walk(start: String, minutes: Int = 35, feeling: Feeling? = null, climb: Int? = 0, km: Double = 2.0) =
        time(start).let { WalkSummary(it, it, it + minutes * 60_000L, km * 1000, climb, feeling = feeling) }

    /** One walk on the Tuesday of each of these weeks, counted from 5 January 2027. */
    private fun inWeeks(vararg weeks: Int) = weeks.map { walk(LocalDateTime.parse("2027-01-05T10:00").plusWeeks(it.toLong()).toString()) }

    private fun nowInWeek(week: Int) = time(LocalDateTime.parse("2027-01-06T09:00").plusWeeks(week.toLong()).toString())

    @Test
    fun `praise grows with the time`() {
        val before = walk("2027-01-05T10:00")
        fun after(minutes: Int, start: String = "2027-01-07T10:00") = walk(start, minutes).let { praiseFor(it, listOf(before, it)) }
        assertEquals(Praise.WALK, after(29))
        assertEquals(Praise.HALF_HOUR, after(30))
        assertEquals(Praise.HOUR, after(60))
        assertEquals("a welcome after a break of two weeks", Praise.WELCOME_BACK, after(12, "2027-01-20T10:00"))
        assertEquals(Praise.HALF_HOUR, praiseFor(before, listOf(before)))
    }

    @Test
    fun `weeks in a row`() {
        assertNull(weeksFor(inWeeks(0), nowInWeek(0), zone))
        assertEquals(Weeks.InARow(3), weeksFor(inWeeks(0, 1, 2), nowInWeek(2), zone))
        assertEquals("this week is not over yet", Weeks.InARow(3), weeksFor(inWeeks(0, 1, 2), nowInWeek(3), zone))
        assertEquals("walks of a few minutes do not count", Weeks.InARow(2), weeksFor(inWeeks(0, 1) + walk("2027-01-19T10:00", minutes = 3), nowInWeek(2), zone))
    }

    @Test
    fun `a missed week is not held against anyone`() {
        assertEquals(Weeks.OfTheLast(9, 10), weeksFor(inWeeks(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 12), nowInWeek(12), zone))
        assertEquals("too little to boast about", Weeks.InTotal(4), weeksFor(inWeeks(0, 1, 5, 9), nowInWeek(9), zone))
        assertNull(weeksFor(inWeeks(0, 4), nowInWeek(4), zone))
        assertEquals("the total stays, whatever happens", Weeks.InTotal(5), weeksFor(inWeeks(0, 1, 2, 3, 4), nowInWeek(40), zone))
    }

    @Test
    fun `the first walk of a week is about regularity`() {
        val past = inWeeks(0, 1, 2)
        val next = walk("2027-01-26T10:00", km = 1.0)
        assertEquals(Highlight.Regular(Weeks.InARow(4)), highlightFor(next, past + next, 60, zone))
        val second = walk("2027-01-28T10:00", km = 1.0)
        assertEquals(Highlight.WalkCount(5), highlightFor(second, past + next + second, 90, zone))
        assertEquals(Highlight.WeeklyGoalReached(70), highlightFor(second, past + next + second, 60, zone))
        assertEquals("the goal reached with a single walk is not repeated every week", Highlight.Regular(Weeks.InARow(4)), highlightFor(next, past + next, 30, zone))
    }

    @Test
    fun `the first hour is something special`() {
        val past = inWeeks(0, 1, 2)
        val hour = walk("2027-01-26T10:00", minutes = 61)
        assertEquals(Highlight.FirstHour, highlightFor(hour, past + hour, 60, zone))
        val again = walk("2027-01-27T10:00", minutes = 61)
        assertNotEquals(Highlight.FirstHour, highlightFor(again, past + hour + again, 60, zone))
    }

    @Test
    fun `the record of feelings only encourages`() {
        fun record(vararg f: Feeling?) = feelingRecord(f.mapIndexed { i, it -> walk("2027-01-0${i + 1}T10:00", feeling = it) })
        assertEquals(FeelingRecord(2, 3), record(Feeling.BETTER, null, Feeling.SAME, Feeling.BETTER))
        assertTrue(record(Feeling.BETTER, Feeling.SAME, Feeling.BETTER).encouraging)
        assertFalse("too few to say anything", record(Feeling.BETTER, Feeling.BETTER).encouraging)
        assertFalse(record(Feeling.BETTER, Feeling.WORSE, Feeling.SAME).encouraging)
    }

    @Test
    fun `feeling worse repeatedly gets a different reply`() {
        fun answers(vararg f: Feeling?) = f.mapIndexed { i, it -> walk("2027-01-0${i + 1}T10:00", feeling = it) }
        val once = answers(Feeling.WORSE, Feeling.BETTER, Feeling.BETTER, Feeling.WORSE)
        assertFalse(oftenWorse(once.last(), once))
        val often = answers(Feeling.WORSE, null, Feeling.BETTER, Feeling.WORSE)
        assertTrue(oftenWorse(often.last(), often))
        assertFalse(oftenWorse(often[2], often))
    }

    @Test
    fun `facts take turns and fit the walk`() {
        val start = LocalDateTime.parse("2027-01-01T10:00")
        val walks = (0 until 60).map { walk(start.plusDays(it * 2L).toString(), minutes = if (it % 2 == 0) 20 else 45, climb = 10) }
        val facts = walks.map { factFor(it, walks, zone)!! }
        walks.zip(facts).forEach { (w, f) -> assertTrue("$f after $w", f.fits(w, zone)) }
        facts.windowed(8).forEach { assertEquals("no repetition within eight walks: $it", 8, it.toSet().size) }
        assertTrue("nothing about birdsong in winter", facts.take(29).none { it == Fact.BIRDS })
        assertTrue("no downhill without a hill", facts.none { it == Fact.DOWNHILL })
        assertEquals("the same fact when looking again", facts[20], factFor(walks[20], walks.take(21), zone))
        assertNull("nothing after a recording by mistake", factFor(walk("2027-05-01T10:00", minutes = 2), walks, zone))
    }

    @Test
    fun `every fact is shown to someone`() {
        val walks = (0 until 400).map { i ->
            walk(LocalDateTime.parse("2027-01-01T07:00").plusDays(i.toLong()).plusHours(i % 13L).toString(), minutes = 10 + i % 60, climb = i % 90)
        }
        assertEquals(Fact.entries.toSet(), walks.map { factFor(it, walks, zone) }.toSet())
    }
}
