package io.github.hofheinz.easywalk.ui

import android.content.Context
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Highlight
import io.github.hofheinz.easywalk.core.Landmark
import io.github.hofheinz.easywalk.core.Praise
import io.github.hofheinz.easywalk.core.Weeks
import java.text.NumberFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A number and its unit, shown in different sizes. */
data class Quantity(val value: String, val unit: String)

/** Numbers, dates and names in the language of the app. */
class Format(private val context: Context, val zone: ZoneId = ZoneId.systemDefault()) {
    private val resources get() = context.resources
    private val locale: Locale = resources.configuration.locales[0]
    private val whole = NumberFormat.getIntegerInstance(locale)
    private val oneDecimal = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = 1
        maximumFractionDigits = 1
    }

    fun metres(m: Int): String = whole.format(m)

    fun km(m: Double): String = oneDecimal.format(m / 1000)

    fun distance(m: Double) = Quantity(km(m), "km")

    /** An unknown climb is shown as a dash, not as zero. */
    fun climb(m: Int?) = Quantity(m?.let(::metres) ?: "–", "m")

    fun duration(ms: Long): Quantity {
        val minutes = (ms / 60_000).coerceAtLeast(0)
        return if (minutes < 60) {
            Quantity("$minutes", context.getString(R.string.unit_min))
        } else {
            Quantity(hours(minutes), context.getString(R.string.unit_h))
        }
    }

    /** A time in one piece, such as "35 Min." or "1 Std.". */
    fun time(minutes: Int): String {
        if (minutes >= 60 && minutes % 60 == 0) return "${minutes / 60}\u00A0${context.getString(R.string.unit_h)}"
        return duration(minutes * 60_000L).let { "${it.value}\u00A0${it.unit}" }
    }

    /** Hours and minutes, such as "0:35". */
    fun clock(minutes: Int): String = hours(minutes.toLong())

    /** The same with the unit written out, for the recording screen. */
    fun longDuration(ms: Long): Quantity {
        val minutes = (ms / 60_000).coerceAtLeast(0)
        return if (minutes < 60) {
            Quantity("$minutes", context.getString(R.string.minutes_long))
        } else {
            Quantity(hours(minutes), context.getString(R.string.hours_long))
        }
    }

    private fun hours(minutes: Long) = "%d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)

    fun day(time: Long): String =
        DateTimeFormatter.ofPattern(if (locale.language == "de") "EEEE, d. MMMM" else "EEEE d MMMM", locale)
            .format(Instant.ofEpochMilli(time).atZone(zone))

    /** The time of day, such as "um 10:32 Uhr". */
    fun clockTime(time: Long): String =
        context.getString(R.string.at_time, DateTimeFormatter.ofPattern("H:mm", locale).format(Instant.ofEpochMilli(time).atZone(zone)))

    fun month(time: Long): YearMonth = YearMonth.from(Instant.ofEpochMilli(time).atZone(zone))

    fun month(month: YearMonth): String {
        val thisYear = month.year == YearMonth.now(zone).year
        return DateTimeFormatter.ofPattern(if (thisYear) "LLLL" else "LLLL yyyy", locale).format(month)
    }

    fun title(startedAt: Long): String = context.getString(
        when (Instant.ofEpochMilli(startedAt).atZone(zone).hour) {
            in 5..10 -> R.string.walk_morning
            in 11..13 -> R.string.walk_midday
            in 14..17 -> R.string.walk_afternoon
            in 18..21 -> R.string.walk_evening
            else -> R.string.walk_night
        },
    )

    fun walkCount(n: Int): String = resources.getQuantityString(R.plurals.walk_count, n, n)

    private fun ordinal(n: Int): String = when {
        locale.language == "de" -> "$n."
        n % 100 in 11..13 -> "${n}th"
        else -> "$n" + when (n % 10) {
            1 -> "st"
            2 -> "nd"
            3 -> "rd"
            else -> "th"
        }
    }

    /** The bare name, as a chart label. */
    fun name(l: Landmark): String = context.getString(
        when (l) {
            Landmark.COLOGNE_CATHEDRAL -> R.string.lm_cologne_cathedral
            Landmark.EIFFEL_TOWER -> R.string.lm_eiffel_tower
            Landmark.UETLIBERG -> R.string.lm_uetliberg
            Landmark.BROCKEN -> R.string.lm_brocken
            Landmark.RIGI -> R.string.lm_rigi
            Landmark.SAENTIS -> R.string.lm_saentis
            Landmark.ZUGSPITZE -> R.string.lm_zugspitze
            Landmark.MATTERHORN -> R.string.lm_matterhorn
            Landmark.MONT_BLANC -> R.string.lm_mont_blanc
            Landmark.KILIMANJARO -> R.string.lm_kilimanjaro
            Landmark.EVEREST -> R.string.lm_everest
        },
    )

    /** The name with its article, for use in a sentence. German texts must keep it in the nominative. */
    fun the(l: Landmark): String = context.getString(
        when (l) {
            Landmark.COLOGNE_CATHEDRAL -> R.string.the_cologne_cathedral
            Landmark.EIFFEL_TOWER -> R.string.the_eiffel_tower
            Landmark.UETLIBERG -> R.string.the_uetliberg
            Landmark.BROCKEN -> R.string.the_brocken
            Landmark.RIGI -> R.string.the_rigi
            Landmark.SAENTIS -> R.string.the_saentis
            Landmark.ZUGSPITZE -> R.string.the_zugspitze
            Landmark.MATTERHORN -> R.string.the_matterhorn
            Landmark.MONT_BLANC -> R.string.the_mont_blanc
            Landmark.KILIMANJARO -> R.string.the_kilimanjaro
            Landmark.EVEREST -> R.string.the_everest
        },
    )

    fun highlight(h: Highlight): String = when (h) {
        is Highlight.LandmarkReached -> context.getString(R.string.hl_landmark, the(h.landmark), metres(h.landmark.heightM))
        is Highlight.Regular -> weeks(h.weeks)
        Highlight.FirstHour -> context.getString(R.string.hl_first_hour)
        is Highlight.WeeklyGoalReached -> context.getString(R.string.hl_goal, time(h.minutes))
        Highlight.FirstWalk -> context.getString(R.string.hl_first)
        Highlight.LongestWalk -> context.getString(R.string.hl_longest)
        Highlight.MostClimbed -> context.getString(R.string.hl_climb)
        is Highlight.RouteAgain -> {
            val again = context.getString(R.string.hl_route, ordinal(h.times))
            if (h.minutesQuicker < 1) again
            else "$again ${resources.getQuantityString(R.plurals.quicker, h.minutesQuicker, h.minutesQuicker)}"
        }
        is Highlight.WalkCount -> context.getString(R.string.hl_count, ordinal(h.count))
    }

    fun praise(p: Praise): String = context.getString(
        when (p) {
            Praise.WELCOME_BACK -> R.string.praise_welcome_back
            Praise.HOUR -> R.string.praise_hour
            Praise.HALF_HOUR -> R.string.well_done
            Praise.WALK -> R.string.praise_walk
        },
    )

    fun storey(n: Int): String = context.getString(R.string.storey, ordinal(n))

    fun weeks(w: Weeks): String = when (w) {
        is Weeks.InARow -> context.getString(R.string.weeks_in_a_row, w.weeks)
        is Weeks.OfTheLast -> context.getString(R.string.weeks_of_the_last, w.weeks, w.of)
        is Weeks.InTotal -> context.getString(R.string.weeks_in_total, w.weeks)
    }

    /** What research says, for a walk of [minutes]. */
    fun fact(fact: Fact, minutes: Int): String = when (fact) {
        Fact.IN_ONE_GO -> context.getString(R.string.fact_in_one_go)
        Fact.MOOD -> context.getString(R.string.fact_mood)
        Fact.WHO_MINUTES -> context.getString(R.string.fact_who_minutes, minutes)
        Fact.AFTER_A_MEAL -> context.getString(R.string.fact_after_a_meal)
        Fact.CALVES -> context.getString(R.string.fact_calves)
        Fact.DAYLIGHT -> context.getString(R.string.fact_daylight)
        Fact.MEMORY -> context.getString(R.string.fact_memory)
        Fact.BIRDS -> context.getString(R.string.fact_birds)
        Fact.KNEES -> context.getString(R.string.fact_knees)
        Fact.A_LITTLE_MORE -> context.getString(R.string.fact_a_little_more)
        Fact.DOWNHILL -> context.getString(R.string.fact_downhill)
        Fact.BACK -> context.getString(R.string.fact_back)
        Fact.IDEAS -> context.getString(R.string.fact_ideas)
        Fact.ONE_OR_TWO_DAYS -> context.getString(R.string.fact_one_or_two_days)
        Fact.BLOOD_PRESSURE -> context.getString(R.string.fact_blood_pressure)
        Fact.AMAZEMENT -> context.getString(R.string.fact_amazement)
        Fact.SLEEP -> context.getString(R.string.fact_sleep)
        Fact.TALKING -> context.getString(R.string.fact_talking)
        Fact.FOREST -> context.getString(R.string.fact_forest)
        Fact.TOGETHER -> context.getString(R.string.fact_together)
        Fact.TWO_HOURS -> context.getString(R.string.fact_two_hours)
    }
}
