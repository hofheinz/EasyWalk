package io.github.hofheinz.easywalk.core

import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

/**
 * The headline after a walk. For the people this app is made for, half an hour is good and an hour is a serious
 * achievement. A shorter walk gets a friendly word, but no praise that would sound hollow.
 */
enum class Praise { WELCOME_BACK, HOUR, HALF_HOUR, WALK }

private const val HALF_HOUR_MS = 30 * 60_000L
internal const val HOUR_MS = 60 * 60_000L
internal const val LONG_BREAK_MS = 14L * 24 * HOUR_MS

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
    /** How many facts there are in the collection, this one included. */
    val collected: Int = 0,
    /** The stars that this walk has earned. */
    val medals: List<EarnedMedal> = emptyList(),
)

fun encouragementFor(
    walk: WalkSummary, all: List<WalkSummary>, facts: List<ShownFact>, medals: List<EarnedMedal>, goal: Int, zone: ZoneId,
) = Encouragement(
    praise = praiseFor(walk, all),
    highlight = highlightFor(walk, all, goal, zone),
    record = feelingRecord(all),
    oftenWorse = oftenWorse(walk, all),
    fact = facts.find { it.walkId == walk.id }?.fact,
    collected = facts.map { it.fact }.distinct().size,
    medals = medals.filter { it.walkId == walk.id }.newest(),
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
    /** The study or recommendation, and where to read it. */
    val source: String,
    val link: String,
    private val minutes: IntRange = EVER,
    private val months: Set<Int> = (1..12).toSet(),
    private val hours: Set<Int> = (0..23).toSet(),
    private val minClimbM: Int = 0,
) {
    IN_ONE_GO("del Pozo Cruz et al. 2025, Annals of Internal Medicine", pubmed(41144973), minutes = 10..Int.MAX_VALUE),
    MOOD("Nisbet, Zelenski 2011, Psychological Science", pubmed(21828351)),
    WHO_MINUTES("Bull et al. 2020, WHO guidelines, British Journal of Sports Medicine", pubmed(33239350), minutes = 30..149),
    AFTER_A_MEAL("Buffey et al. 2022, Sports Medicine", pubmed(35147898), hours = setOf(12, 13, 14, 18, 19, 20)),
    CALVES("Recek 2013, International Journal of Angiology", pubmed(24436580)),
    DAYLIGHT("Brown et al. 2022, PLOS Biology", pubmed(35298459), months = setOf(10, 11, 12, 1, 2, 3), hours = (8..15).toSet()),
    MEMORY("Erickson et al. 2011, PNAS", pubmed(21282661), minutes = 30..Int.MAX_VALUE),
    BIRDS("Hammoud et al. 2022, Scientific Reports", pubmed(36302928), months = (3..7).toSet(), hours = (5..20).toSet()),
    KNEES("Lo et al. 2022, Arthritis & Rheumatology", pubmed(35673832)),
    A_LITTLE_MORE("Ding et al. 2025, The Lancet Public Health", pubmed(40713949)),
    DOWNHILL("Drexel et al. 2021, Scientific Reports", pubmed(34267272), minClimbM = 50),
    BACK("Pocovi et al. 2024, The Lancet", pubmed(38908392)),
    IDEAS("Oppezzo, Schwartz 2014, Journal of Experimental Psychology", pubmed(24749966)),
    ONE_OR_TWO_DAYS("Hamaya et al. 2025, British Journal of Sports Medicine", pubmed(41120219), minutes = 30..Int.MAX_VALUE),
    BLOOD_PRESSURE("Lee et al. 2021, Cochrane Database of Systematic Reviews", pubmed(33630309)),
    AMAZEMENT("Sturm et al. 2022, Emotion", pubmed(32955293), minutes = 15..Int.MAX_VALUE),
    SLEEP("Geng et al. 2025, Frontiers in Public Health", pubmed(40115345)),
    TALKING("CDC, Measuring Physical Activity Intensity", "https://www.cdc.gov/physical-activity-basics/measuring/", minutes = 10..Int.MAX_VALUE),
    FOREST("Antonelli et al. 2019, International Journal of Biometeorology", pubmed(31001682)),
    TOGETHER("Hanson, Jones 2015, British Journal of Sports Medicine", pubmed(25601182)),
    TWO_HOURS("White et al. 2019, Scientific Reports", pubmed(31197192), minutes = 30..Int.MAX_VALUE),
    TEN_THOUSAND("Lee et al. 2019, JAMA Internal Medicine", pubmed(31141585)),
    NEXT_DAY("Bloomberg et al. 2024, International Journal of Behavioral Nutrition and Physical Activity", pubmed(39654035), minutes = 20..Int.MAX_VALUE),
    DOGS("Westgarth et al. 2019, Scientific Reports", pubmed(31000795)),
    STRONG_HIPS("Feskanich et al. 2002, JAMA", pubmed(12425707)),
    HUNDRED_STEPS("Tudor-Locke et al. 2021, International Journal of Behavioral Nutrition and Physical Activity", pubmed(34556146)),
    GREETING("Epley, Schroeder 2014, Journal of Experimental Psychology: General", pubmed(25019381)),
    MORNING_PRESSURE("Wheeler et al. 2019, Hypertension", pubmed(30782027), minutes = 20..Int.MAX_VALUE, hours = (5..10).toSet()),
    NATURE_SOUNDS("Buxton et al. 2021, PNAS", pubmed(33753555)),
    STAY_MOBILE("Pahor et al. 2014, JAMA (LIFE study)", pubmed(24866862)),
    SWEET_TOOTH("Ledochowski et al. 2015, PLOS ONE", pubmed(25760042), minutes = 15..Int.MAX_VALUE),
    CONCENTRATION("Berman et al. 2008, Psychological Science", pubmed(19121124)),
    FITTER("Murtagh et al. 2015, Preventive Medicine", pubmed(25579505)),
    UNEVEN_GROUND("Voloshina et al. 2013, Journal of Experimental Biology", pubmed(23913951)),
    FEWER_COLDS("Nieman et al. 2011, British Journal of Sports Medicine", pubmed(21041243), months = setOf(9, 10, 11, 12, 1, 2, 3)),
    BROODING("Bratman et al. 2015, PNAS", pubmed(26124129)),
    LEGS_AFTER_SITTING("Restaino et al. 2015, Experimental Physiology", pubmed(25929229), minutes = 10..Int.MAX_VALUE),
    MUSIC("Terry et al. 2020, Psychological Bulletin", pubmed(31804098)),
    STRONG_AT_87("Fiatarone et al. 1994, New England Journal of Medicine", pubmed(8190152)),
    NEW_PLACES("Heller et al. 2020, Nature Neuroscience", pubmed(32424287)),
    SUGAR_BALANCE("Jeon et al. 2007, Diabetes Care", pubmed(17327354)),
    WINTER_LIGHT("Wirz-Justice et al. 1996, Journal of Affective Disorders", pubmed(8731073), months = setOf(11, 12, 1, 2)),
    WINDOW("Ulrich 1984, Science", pubmed(6143402)),
    LOW_SPIRITS("Pearce et al. 2022, JAMA Psychiatry", pubmed(35416941)),
    COBBLES("Li et al. 2005, Journal of the American Geriatrics Society", pubmed(16078955)),
    CALM_FOREST("Sudimac et al. 2022, Molecular Psychiatry", pubmed(36059042), minutes = 30..Int.MAX_VALUE),
    MORE_ENERGY("Puetz et al. 2008, Psychotherapy and Psychosomatics", pubmed(18277063)),
    HAPPY_GAIT("Michalak et al. 2015, Journal of Behavior Therapy and Experimental Psychiatry", pubmed(25310681)),
    OUTDOORS("Thompson Coon et al. 2011, Environmental Science & Technology", pubmed(21291246)),
    FOUR_YEARS("Harris et al. 2019, PLOS Medicine", pubmed(31237875));

    fun fits(walk: WalkSummary, zone: ZoneId): Boolean {
        val start = Instant.ofEpochMilli(walk.startedAt).atZone(zone)
        return (walk.durationMs / 60_000).toInt() in minutes && start.monthValue in months && start.hour in hours &&
            (walk.climbM ?: 0) >= minClimbM
    }
}

private const val MIN_FACT_MS = 5 * 60_000L

/**
 * The fact to show after [walk]. [shown] is what was shown before, the oldest first. As long as there are new facts, it is
 * a new one, if possible one that fits the walk. After that it is any that fits, but not one of the last few.
 */
fun nextFact(walk: WalkSummary, shown: List<Fact>, zone: ZoneId, random: Random = Random): Fact? {
    if (walk.durationMs < MIN_FACT_MS) return null
    val new = Fact.entries.filter { it !in shown }
    if (new.isNotEmpty()) return new.firstOrNull { it.fits(walk, zone) } ?: new.first()
    val recent = shown.takeLast(10)
    return Fact.entries.filter { it.fits(walk, zone) && it !in recent }.random(random)
}

/** A walk that earns several stars of the same medal at once shows them as one. */
private fun List<EarnedMedal>.newest() = groupBy { it.medal }.map { (_, stars) -> stars.maxBy { it.level } }

private fun pubmed(id: Int) = "https://pubmed.ncbi.nlm.nih.gov/$id/"
