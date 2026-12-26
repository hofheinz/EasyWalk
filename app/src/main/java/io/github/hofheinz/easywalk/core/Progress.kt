package io.github.hofheinz.easywalk.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** What the motivation part needs to know about a finished walk. */
data class WalkSummary(
    val id: Long,
    val startedAt: Long,
    val endedAt: Long,
    val distanceM: Double,
    val climbM: Int?,
    val line: List<LatLon> = emptyList(),
    /** How much of the time is estimated, for a beginning that was added later. */
    val addedMs: Long = 0,
    val feeling: Feeling? = null,
) {
    val durationMs get() = endedAt - startedAt
}

/** Landmarks to climb, in order of height. All your climbing together counts. */
enum class Landmark(val heightM: Int) {
    COLOGNE_CATHEDRAL(157),
    EIFFEL_TOWER(330),
    UETLIBERG(870),
    BROCKEN(1141),
    RIGI(1798),
    SAENTIS(2502),
    ZUGSPITZE(2962),
    MATTERHORN(4478),
    MONT_BLANC(4806),
    KILIMANJARO(5895),
    EVEREST(8849),
}

fun nextLandmark(totalClimbM: Int): Landmark? = Landmark.entries.firstOrNull { it.heightM > totalClimbM }

/** Four landmarks around the current total: up to two already reached, the others still ahead. */
fun landmarksAround(totalClimbM: Int): List<Landmark> {
    val all = Landmark.entries
    val reached = all.count { it.heightM <= totalClimbM }
    val from = (reached - 2).coerceIn(0, all.size - 4)
    return all.subList(from, from + 4)
}

/** Shorter recordings, such as one started by mistake, do not count towards the weekly goal. */
const val MIN_COUNTED_MS = 10 * 60_000L

fun weekStart(time: Long, zone: ZoneId): LocalDate =
    Instant.ofEpochMilli(time).atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

/** Walks per week for the last [weeks] weeks, the current week last. */
fun walksPerWeek(walks: List<WalkSummary>, now: Long, zone: ZoneId, weeks: Int): List<Int> {
    val current = weekStart(now, zone)
    val counts = walks.filter { it.durationMs >= MIN_COUNTED_MS }.groupingBy { weekStart(it.startedAt, zone) }.eachCount()
    return (weeks - 1 downTo 0).map { counts[current.minusWeeks(it.toLong())] ?: 0 }
}

/** Minutes on foot in each of the last [weeks] weeks, the current week last. Every walk counts, however short. */
fun minutesPerWeek(walks: List<WalkSummary>, now: Long, zone: ZoneId, weeks: Int): List<Int> {
    val current = weekStart(now, zone)
    val time = walks.groupingBy { weekStart(it.startedAt, zone) }.fold(0L) { sum, walk -> sum + walk.durationMs }
    return (weeks - 1 downTo 0).map { ((time[current.minusWeeks(it.toLong())] ?: 0) / 60_000).toInt() }
}

/** The one thing worth celebrating after a walk. */
sealed interface Highlight {
    data class LandmarkReached(val landmark: Landmark) : Highlight
    data class WeeklyGoalReached(val minutes: Int) : Highlight
    data object FirstWalk : Highlight
    data object FirstHour : Highlight
    data object LongestWalk : Highlight
    data object MostClimbed : Highlight
    data class Regular(val weeks: Weeks) : Highlight
    data class RouteAgain(val times: Int, val minutesQuicker: Int) : Highlight
    data class WalkCount(val count: Int) : Highlight
}

/**
 * Picks the highlight for [walk]. Everything is measured against the walker's own past, and nothing is
 * ever said about having done less than before. [goal] is in minutes per week.
 */
fun highlightFor(walk: WalkSummary, all: List<WalkSummary>, goal: Int, zone: ZoneId): Highlight {
    val earlier = all.filter { it.startedAt < walk.startedAt }
    val climbBefore = earlier.sumOf { it.climbM ?: 0 }
    val climbNow = climbBefore + (walk.climbM ?: 0)
    Landmark.entries.lastOrNull { it.heightM in (climbBefore + 1)..climbNow }?.let { return Highlight.LandmarkReached(it) }
    if (earlier.isEmpty()) return Highlight.FirstWalk
    val thisWeek = walksPerWeek(earlier + walk, walk.startedAt, zone, 1).single()
    val counted = walk.durationMs >= MIN_COUNTED_MS
    if (walk.durationMs >= HOUR_MS && earlier.none { it.durationMs >= HOUR_MS }) return Highlight.FirstHour
    val regular = if (counted && thisWeek == 1) weeksFor(earlier + walk, walk.startedAt, zone) else null
    // Someone who reaches the goal with a single walk would otherwise read the same every week.
    if (regular == null) {
        val before = minutesPerWeek(earlier, walk.startedAt, zone, 1).single()
        val minutes = minutesPerWeek(earlier + walk, walk.startedAt, zone, 1).single()
        if (before < goal && minutes >= goal) return Highlight.WeeklyGoalReached(minutes)
    }
    if (earlier.size >= 3) {
        if (earlier.all { it.distanceM < walk.distanceM }) return Highlight.LongestWalk
        val climb = walk.climbM ?: 0
        if (climb >= 30 && earlier.all { (it.climbM ?: 0) < climb }) return Highlight.MostClimbed
    }
    if (regular != null) return Highlight.Regular(regular)
    return routeHighlight(walk, earlier) ?: Highlight.WalkCount(earlier.size + 1)
}

/** Set if [walk] followed a path that was walked before. */
fun routeHighlight(walk: WalkSummary, earlier: List<WalkSummary>): Highlight.RouteAgain? {
    val same = earlier.filter { isSameRoute(walk.line, it.line) }
    val last = same.maxByOrNull { it.startedAt } ?: return null
    val estimated = last.addedMs > 0 || walk.addedMs > 0
    val quicker = if (estimated) 0 else ((last.durationMs - walk.durationMs) / 60_000).toInt()
    return Highlight.RouteAgain(same.size + 1, quicker.coerceAtLeast(0))
}
