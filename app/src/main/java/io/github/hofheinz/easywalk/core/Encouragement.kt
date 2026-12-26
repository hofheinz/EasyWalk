package io.github.hofheinz.easywalk.core

import java.time.Instant
import java.time.ZoneId

/**
 * The headline after a walk. For the people this app is made for, half an hour is good and an hour is a serious
 * achievement. A shorter walk gets a friendly word, but no praise that would sound hollow.
 */
enum class Praise { WELCOME_BACK, HOUR, HALF_HOUR, WALK }

private const val HALF_HOUR_MS = 30 * 60_000L
internal const val HOUR_MS = 60 * 60_000L
private const val LONG_BREAK_MS = 14L * 24 * HOUR_MS

fun praiseFor(walk: WalkSummary, all: List<WalkSummary>): Praise {
    val lastEnd = all.filter { it.startedAt < walk.startedAt }.maxOfOrNull { it.endedAt }
    return when {
        lastEnd != null && walk.startedAt - lastEnd >= LONG_BREAK_MS -> Praise.WELCOME_BACK
        walk.durationMs >= HOUR_MS -> Praise.HOUR
        walk.durationMs >= HALF_HOUR_MS -> Praise.HALF_HOUR
        else -> Praise.WALK
    }
}

/** Everything encouraging about a finished walk. */
data class Encouragement(
    val praise: Praise,
    val highlight: Highlight,
    val record: FeelingRecord,
    val oftenWorse: Boolean,
    val fact: Fact?,
)

fun encouragementFor(walk: WalkSummary, all: List<WalkSummary>, goal: Int, zone: ZoneId) = Encouragement(
    praise = praiseFor(walk, all),
    highlight = highlightFor(walk, all, goal, zone),
    record = feelingRecord(all),
    oftenWorse = oftenWorse(walk, all),
    fact = factFor(walk, all, zone),
)

// ---------- Weeks ----------

/** Something good to say about how regularly someone walks. A week without a walk is never mentioned. */
sealed interface Weeks {
    data class InARow(val weeks: Int) : Weeks
    data class OfTheLast(val weeks: Int, val of: Int) : Weeks
    data class InTotal(val weeks: Int) : Weeks
}

fun weeksFor(walks: List<WalkSummary>, now: Long, zone: ZoneId): Weeks? {
    val walked = walks.filter { it.durationMs >= MIN_COUNTED_MS }.map { weekStart(it.startedAt, zone) }.toSet()
    if (walked.size < 2) return null
    // The current week only counts once there was a walk. Until then it is simply not over yet.
    val current = weekStart(now, zone)
    val last = if (current in walked) current else current.minusWeeks(1)
    val inARow = generateSequence(last) { it.minusWeeks(1) }.takeWhile { it in walked }.count()
    if (inARow >= 2) return Weeks.InARow(inARow)
    val recent = generateSequence(last) { it.minusWeeks(1) }.take(10).takeWhile { it >= walked.min() }.toList()
    val active = recent.count { it in walked }
    if (recent.size >= 5 && active * 10 >= recent.size * 7) return Weeks.OfTheLast(active, recent.size)
    return Weeks.InTotal(walked.size).takeIf { it.weeks >= 4 }
}

// ---------- How a walk felt ----------

/** The user's answer after a walk. [stored] is what the database holds. */
enum class Feeling(val stored: Int) {
    BETTER(1),
    SAME(0),
    WORSE(-1);

    companion object {
        fun of(stored: Int?) = entries.find { it.stored == stored }
    }
}

/** After how many of the walks with an answer the user felt better. */
data class FeelingRecord(val better: Int, val answered: Int) {
    /** Only worth showing once it says something, and only if it is encouraging. */
    val encouraging get() = answered >= 3 && better * 2 > answered
}

fun feelingRecord(walks: List<WalkSummary>) = FeelingRecord(walks.count { it.feeling == Feeling.BETTER }, walks.count { it.feeling != null })

/** Whether the user felt worse after this walk and after another one of the last three. */
fun oftenWorse(walk: WalkSummary, all: List<WalkSummary>): Boolean {
    if (walk.feeling != Feeling.WORSE) return false
    val recent = all.filter { it.feeling != null && it.startedAt <= walk.startedAt }.sortedByDescending { it.startedAt }.take(3)
    return recent.count { it.feeling == Feeling.WORSE } >= 2
}

// ---------- Good to know ----------

private val EVER = 0..Int.MAX_VALUE

/**
 * What research says about walking. One of these is shown after each walk, if it fits the walk. The wording
 * and the sources are in docs/good-to-know.md. None of them mentions death, dementia or weight: this is
 * meant as a reward and not as a warning.
 */
enum class Fact(
    private val minutes: IntRange = EVER,
    private val months: Set<Int> = (1..12).toSet(),
    private val hours: Set<Int> = (0..23).toSet(),
    private val minClimbM: Int = 0,
) {
    IN_ONE_GO(minutes = 10..Int.MAX_VALUE),
    MOOD,
    WHO_MINUTES(minutes = 30..149),
    AFTER_A_MEAL(hours = setOf(12, 13, 14, 18, 19, 20)),
    CALVES,
    DAYLIGHT(months = setOf(10, 11, 12, 1, 2, 3), hours = (8..15).toSet()),
    MEMORY(minutes = 30..Int.MAX_VALUE),
    BIRDS(months = (3..7).toSet(), hours = (5..20).toSet()),
    KNEES,
    A_LITTLE_MORE,
    DOWNHILL(minClimbM = 50),
    BACK,
    IDEAS,
    ONE_OR_TWO_DAYS(minutes = 30..Int.MAX_VALUE),
    BLOOD_PRESSURE,
    AMAZEMENT(minutes = 15..Int.MAX_VALUE),
    SLEEP,
    TALKING(minutes = 10..Int.MAX_VALUE),
    FOREST,
    TOGETHER,
    TWO_HOURS(minutes = 30..Int.MAX_VALUE);

    fun fits(walk: WalkSummary, zone: ZoneId): Boolean {
        val start = Instant.ofEpochMilli(walk.startedAt).atZone(zone)
        return (walk.durationMs / 60_000).toInt() in minutes && start.monthValue in months && start.hour in hours &&
            (walk.climbM ?: 0) >= minClimbM
    }
}

private const val MIN_FACT_MS = 5 * 60_000L

/**
 * The fact for [walk]: of those that fit, the one that was not shown for the longest time. What was shown
 * before follows from the earlier walks, so nothing has to be stored.
 */
fun factFor(walk: WalkSummary, all: List<WalkSummary>, zone: ZoneId): Fact? {
    if (walk.durationMs < MIN_FACT_MS) return null
    val shownAt = mutableMapOf<Fact, Int>()
    var fact: Fact? = null
    (all.filter { it.startedAt < walk.startedAt && it.durationMs >= MIN_FACT_MS }.sortedBy { it.startedAt } + walk).forEachIndexed { i, w ->
        fact = Fact.entries.filter { it.fits(w, zone) }.minBy { shownAt[it] ?: -1 }.also { shownAt[it] = i }
    }
    return fact
}
