package io.github.hofheinz.easywalk.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Medals with up to three stars each. [levels] says what each star takes. They are meant for people of very different
 * fitness: some compare a walk with the walker's own usual one or own goal, and many are about when and where someone
 * walks. None is about speed. A star that was earned stays, and a series that ended is not mentioned.
 */
enum class Medal(vararg val levels: Int) {
    FIRST_STEP(1),
    /** Minutes of the longest walk. */
    LONG_BREATH(30, 60, 90),
    /** Days in a row. More than a week in a row is never asked for. */
    LUCKY_STREAK(3, 5, 7),
    /** Weeks in which the walker's own goal was reached. */
    KEPT_PROMISE(1, 5, 20),
    /** Walks that were clearly longer than this person's usual ones. */
    EXTRA_LAP(1, 5, 15),
    /** Walks in total. */
    REGULAR(10, 25, 100),
    /** Weeks with a walk, with or without breaks between them. */
    FAITHFUL(4, 12, 52),
    /** Times on the path that was walked most often. */
    HOME_TURF(5, 15, 50),
    /** Different paths. */
    EXPLORER(3, 10, 25),
    /** Metres uphill in one walk. */
    MOUNTAIN_GOAT(30, 100, 200),
    EARLY_BIRD(3, 10, 30),
    EVENING_GLOW(3, 10, 30),
    SUNDAY(3, 10, 30),
    WINTER(3, 10, 30),
    /** Different months of the year. */
    ALL_YEAR(3, 6, 12),
    /** Different holidays. */
    HOLIDAY(1, 3, 5),
    /** Kilometres of all walks together: a marathon, the Rennsteig trail, and Germany from north to south. */
    LONG_DISTANCE(42, 169, 876),
    /** Facts that were collected. */
    CURIOUS(5, 20, Fact.entries.size),
    /** For coming back after a break. Not shown before, because nobody should take a break for it. */
    NEW_START(1);

    val secret get() = this == NEW_START
}

data class EarnedMedal(val medal: Medal, val level: Int, val walkId: Long, val time: Long)

/** A fact that was shown after a walk. */
data class ShownFact(val fact: Fact, val walkId: Long, val time: Long)

/** A medal as it stands: the stars so far and how far it is to the next one. */
data class MedalState(val medal: Medal, val earned: List<EarnedMedal>, val value: Int) {
    val level = earned.maxOfOrNull { it.level } ?: 0

    /** What the next star takes. Null if there are no more. */
    val next: Int? = medal.levels.getOrNull(level)
}

/** Every star that these walks have earned, and with which walk. [goal] is in minutes per week. */
fun earnedMedals(walks: List<WalkSummary>, facts: List<ShownFact>, goal: Int, zone: ZoneId): List<EarnedMedal> {
    val counted = counted(walks)
    val history = History(counted, facts, goal, zone)
    return Medal.entries.flatMap { medal ->
        val values = history.values(medal)
        medal.levels.toList().mapIndexedNotNull { i, needed ->
            val walk = counted.getOrNull(values.indexOfFirst { it >= needed }) ?: return@mapIndexedNotNull null
            EarnedMedal(medal, i + 1, walk.id, walk.endedAt)
        }
    }
}

/** All medals that can be shown, in their usual order. */
fun medalStates(
    walks: List<WalkSummary>, facts: List<ShownFact>, earned: List<EarnedMedal>, goal: Int, now: Long, zone: ZoneId,
): List<MedalState> {
    val counted = counted(walks)
    val history = History(counted, facts, goal, zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return Medal.entries.map { medal ->
        val value = history.values(medal).lastOrNull() ?: 0
        val over = medal == Medal.LUCKY_STREAK && counted.isNotEmpty() && counted.last().day(zone) < today.minusDays(1)
        MedalState(medal, earned.filter { it.medal == medal }.sortedBy { it.level }, if (over) 0 else value)
    }.filter { !it.medal.secret || it.level > 0 }
}

/**
 * A star worth aiming for: one of the three that are closest, taking turns from walk to walk. That is what makes the
 * suggestions fit the person. A holiday that is just ahead comes first.
 */
fun suggestedMedal(states: List<MedalState>, walks: List<WalkSummary>, now: Long, zone: ZoneId): MedalState? {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val done = walks.filter { it.durationMs >= MIN_COUNTED_MS }.mapNotNull { holiday(it.day(zone)) }
    val open = states.filter { it.next != null }
    val soon = (0L..HOLIDAY_AHEAD_DAYS).firstNotNullOfOrNull { holiday(today.plusDays(it)) }
    if (soon != null && soon !in done) open.find { it.medal == Medal.HOLIDAY }?.let { return it }
    val near = open.filter {
        when (it.medal) {
            Medal.HOLIDAY -> false
            Medal.WINTER -> today.monthValue in WINTER_MONTHS
            // Comes by itself.
            Medal.CURIOUS -> false
            else -> true
        }
    }.sortedByDescending { it.value.toDouble() / it.next!! }.take(3)
    return near.getOrNull(walks.size % near.size.coerceAtLeast(1))
}

// ---------- The walker's own measure ----------

private const val WALKS_TO_KNOW = 5

/** How many minutes the last ten walks usually took. Null until there are enough walks to tell. */
fun usualMinutes(walks: List<WalkSummary>): Int? {
    val last = counted(walks).takeLast(10)
    if (last.size < WALKS_TO_KNOW) return null
    return last.map { (it.durationMs / 60_000).toInt() }.sorted()[last.size / 2]
}

/** A quarter more than usual, rounded up to five minutes: noticeable, but not too much at once. */
fun extraLapMinutes(usual: Int): Int = (usual * 5 / 4 + 4) / 5 * 5

// ---------- Holidays ----------

enum class Holiday { NEW_YEAR, EASTER, MAY_DAY, GERMAN_UNITY, CHRISTMAS }

private const val HOLIDAY_AHEAD_DAYS = 6L
private val WINTER_MONTHS = setOf(12, 1, 2)

fun holiday(day: LocalDate): Holiday? = when {
    day.monthValue == 1 && day.dayOfMonth == 1 -> Holiday.NEW_YEAR
    day == easterSunday(day.year) || day == easterSunday(day.year).plusDays(1) -> Holiday.EASTER
    day.monthValue == 5 && day.dayOfMonth == 1 -> Holiday.MAY_DAY
    day.monthValue == 10 && day.dayOfMonth == 3 -> Holiday.GERMAN_UNITY
    day.monthValue == 12 && day.dayOfMonth in 25..26 -> Holiday.CHRISTMAS
    else -> null
}

/** The Gregorian rule by Meeus, Jones and Butcher. */
fun easterSunday(year: Int): LocalDate {
    val a = year % 19
    val b = year / 100
    val c = year % 100
    val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
    val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
    val m = (a + 11 * h + 22 * l) / 451
    val n = h + l - 7 * m + 114
    return LocalDate.of(year, n / 31, n % 31 + 1)
}

// ---------- Counting ----------

private fun counted(walks: List<WalkSummary>) = walks.filter { it.durationMs >= MIN_COUNTED_MS }.sortedBy { it.startedAt }

private fun WalkSummary.start(zone: ZoneId) = Instant.ofEpochMilli(startedAt).atZone(zone)

private fun WalkSummary.day(zone: ZoneId): LocalDate = start(zone).toLocalDate()

/** Where each medal stood after each of the [walks], which are sorted and long enough to count. */
private class History(private val walks: List<WalkSummary>, private val facts: List<ShownFact>, private val goal: Int, private val zone: ZoneId) {
    private val days = walks.map { it.day(zone) }

    fun values(medal: Medal): List<Int> = when (medal) {
        Medal.FIRST_STEP, Medal.REGULAR -> walks.indices.map { it + 1 }
        Medal.LONG_BREATH -> highest { (it.durationMs / 60_000).toInt() }
        Medal.LUCKY_STREAK -> daysInARow()
        Medal.KEPT_PROMISE -> weeksWithGoal()
        Medal.EXTRA_LAP -> times { i -> usualMinutes(walks.subList(0, i))?.let { walks[i].durationMs >= extraLapMinutes(it) * 60_000L } ?: false }
        Medal.FAITHFUL -> different { weekStart(walks[it].startedAt, zone) }
        Medal.HOME_TURF -> routes.runningFold(emptyMap<Int, Int>()) { seen, r -> if (r == null) seen else seen + (r to (seen[r] ?: 0) + 1) }
            .drop(1).map { it.values.maxOrNull() ?: 0 }
        Medal.EXPLORER -> different { routes[it] }
        Medal.MOUNTAIN_GOAT -> highest { it.climbM ?: 0 }
        Medal.EARLY_BIRD -> times { walks[it].start(zone).hour in 4..8 }
        Medal.EVENING_GLOW -> times { walks[it].start(zone).hour in 18..23 }
        Medal.SUNDAY -> times { days[it].dayOfWeek == DayOfWeek.SUNDAY }
        Medal.WINTER -> times { days[it].monthValue in WINTER_MONTHS }
        Medal.ALL_YEAR -> different { days[it].month }
        Medal.HOLIDAY -> different { holiday(days[it]) }
        Medal.LONG_DISTANCE -> walks.runningFold(0.0) { sum, w -> sum + w.distanceM }.drop(1).map { (it / 1000).toInt() }
        Medal.CURIOUS -> collected()
        Medal.NEW_START -> times { it > 0 && walks[it].startedAt - walks[it - 1].endedAt >= LONG_BREAK_MS }
    }

    private fun highest(value: (WalkSummary) -> Int) = walks.runningFold(0) { best, w -> maxOf(best, value(w)) }.drop(1)

    private fun times(fits: (Int) -> Boolean) = walks.indices.runningFold(0) { n, i -> if (fits(i)) n + 1 else n }.drop(1)

    private fun <T : Any> different(key: (Int) -> T?): List<Int> {
        val seen = mutableSetOf<T>()
        return walks.indices.map { i -> key(i)?.let(seen::add); seen.size }
    }

    private fun daysInARow(): List<Int> {
        var row = 0
        return days.indices.map { i ->
            row = when (days.getOrNull(i - 1)) {
                days[i] -> row
                days[i].minusDays(1) -> row + 1
                else -> 1
            }
            row
        }
    }

    private fun weeksWithGoal(): List<Int> {
        val time = mutableMapOf<LocalDate, Long>()
        return walks.map { w ->
            time.merge(weekStart(w.startedAt, zone), w.durationMs, Long::plus)
            time.values.count { it >= goal * 60_000L }
        }
    }

    /** Every walk gets the number of its path. Null if it has no usable path. */
    private val routes: List<Int?> by lazy {
        val known = mutableListOf<List<LatLon>>()
        walks.map { w ->
            if (w.line.size < 2 || w.distanceM < 300) return@map null
            known.indexOfFirst { isSameRoute(it, w.line) }.takeIf { it >= 0 } ?: known.size.also { known += w.line }
        }
    }

    private fun collected(): List<Int> {
        val order = walks.withIndex().associate { (i, w) -> w.id to i }
        // Facts from walks that were deleted since then still count.
        val first = facts.groupBy { it.fact }.values.map { shown -> shown.minOf { order[it.walkId] ?: 0 } }
        return walks.indices.map { i -> first.count { it <= i } }
    }
}
