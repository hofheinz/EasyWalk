package io.github.hofheinz.easywalk.ui

import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import io.github.hofheinz.easywalk.R
import io.github.hofheinz.easywalk.core.Fact
import io.github.hofheinz.easywalk.core.Medal

class FactText(@param:StringRes val title: Int, @param:StringRes val text: Int, @param:StringRes val more: Int)

val Fact.text: FactText
    get() = when (this) {
        Fact.IN_ONE_GO -> FactText(R.string.fact_in_one_go_title, R.string.fact_in_one_go, R.string.fact_in_one_go_more)
        Fact.MOOD -> FactText(R.string.fact_mood_title, R.string.fact_mood, R.string.fact_mood_more)
        Fact.WHO_MINUTES -> FactText(R.string.fact_who_minutes_title, R.string.fact_who_minutes, R.string.fact_who_minutes_more)
        Fact.AFTER_A_MEAL -> FactText(R.string.fact_after_a_meal_title, R.string.fact_after_a_meal, R.string.fact_after_a_meal_more)
        Fact.CALVES -> FactText(R.string.fact_calves_title, R.string.fact_calves, R.string.fact_calves_more)
        Fact.DAYLIGHT -> FactText(R.string.fact_daylight_title, R.string.fact_daylight, R.string.fact_daylight_more)
        Fact.MEMORY -> FactText(R.string.fact_memory_title, R.string.fact_memory, R.string.fact_memory_more)
        Fact.BIRDS -> FactText(R.string.fact_birds_title, R.string.fact_birds, R.string.fact_birds_more)
        Fact.KNEES -> FactText(R.string.fact_knees_title, R.string.fact_knees, R.string.fact_knees_more)
        Fact.A_LITTLE_MORE -> FactText(R.string.fact_a_little_more_title, R.string.fact_a_little_more, R.string.fact_a_little_more_more)
        Fact.DOWNHILL -> FactText(R.string.fact_downhill_title, R.string.fact_downhill, R.string.fact_downhill_more)
        Fact.BACK -> FactText(R.string.fact_back_title, R.string.fact_back, R.string.fact_back_more)
        Fact.IDEAS -> FactText(R.string.fact_ideas_title, R.string.fact_ideas, R.string.fact_ideas_more)
        Fact.ONE_OR_TWO_DAYS -> FactText(R.string.fact_one_or_two_days_title, R.string.fact_one_or_two_days, R.string.fact_one_or_two_days_more)
        Fact.BLOOD_PRESSURE -> FactText(R.string.fact_blood_pressure_title, R.string.fact_blood_pressure, R.string.fact_blood_pressure_more)
        Fact.AMAZEMENT -> FactText(R.string.fact_amazement_title, R.string.fact_amazement, R.string.fact_amazement_more)
        Fact.SLEEP -> FactText(R.string.fact_sleep_title, R.string.fact_sleep, R.string.fact_sleep_more)
        Fact.TALKING -> FactText(R.string.fact_talking_title, R.string.fact_talking, R.string.fact_talking_more)
        Fact.FOREST -> FactText(R.string.fact_forest_title, R.string.fact_forest, R.string.fact_forest_more)
        Fact.TOGETHER -> FactText(R.string.fact_together_title, R.string.fact_together, R.string.fact_together_more)
        Fact.TWO_HOURS -> FactText(R.string.fact_two_hours_title, R.string.fact_two_hours, R.string.fact_two_hours_more)
        Fact.TEN_THOUSAND -> FactText(R.string.fact_ten_thousand_title, R.string.fact_ten_thousand, R.string.fact_ten_thousand_more)
        Fact.NEXT_DAY -> FactText(R.string.fact_next_day_title, R.string.fact_next_day, R.string.fact_next_day_more)
        Fact.DOGS -> FactText(R.string.fact_dogs_title, R.string.fact_dogs, R.string.fact_dogs_more)
        Fact.STRONG_HIPS -> FactText(R.string.fact_strong_hips_title, R.string.fact_strong_hips, R.string.fact_strong_hips_more)
        Fact.HUNDRED_STEPS -> FactText(R.string.fact_hundred_steps_title, R.string.fact_hundred_steps, R.string.fact_hundred_steps_more)
        Fact.GREETING -> FactText(R.string.fact_greeting_title, R.string.fact_greeting, R.string.fact_greeting_more)
        Fact.MORNING_PRESSURE -> FactText(R.string.fact_morning_pressure_title, R.string.fact_morning_pressure, R.string.fact_morning_pressure_more)
        Fact.NATURE_SOUNDS -> FactText(R.string.fact_nature_sounds_title, R.string.fact_nature_sounds, R.string.fact_nature_sounds_more)
        Fact.STAY_MOBILE -> FactText(R.string.fact_stay_mobile_title, R.string.fact_stay_mobile, R.string.fact_stay_mobile_more)
        Fact.SWEET_TOOTH -> FactText(R.string.fact_sweet_tooth_title, R.string.fact_sweet_tooth, R.string.fact_sweet_tooth_more)
        Fact.CONCENTRATION -> FactText(R.string.fact_concentration_title, R.string.fact_concentration, R.string.fact_concentration_more)
        Fact.FITTER -> FactText(R.string.fact_fitter_title, R.string.fact_fitter, R.string.fact_fitter_more)
        Fact.UNEVEN_GROUND -> FactText(R.string.fact_uneven_ground_title, R.string.fact_uneven_ground, R.string.fact_uneven_ground_more)
        Fact.FEWER_COLDS -> FactText(R.string.fact_fewer_colds_title, R.string.fact_fewer_colds, R.string.fact_fewer_colds_more)
        Fact.BROODING -> FactText(R.string.fact_brooding_title, R.string.fact_brooding, R.string.fact_brooding_more)
        Fact.LEGS_AFTER_SITTING -> FactText(R.string.fact_legs_after_sitting_title, R.string.fact_legs_after_sitting, R.string.fact_legs_after_sitting_more)
        Fact.MUSIC -> FactText(R.string.fact_music_title, R.string.fact_music, R.string.fact_music_more)
        Fact.STRONG_AT_87 -> FactText(R.string.fact_strong_at_87_title, R.string.fact_strong_at_87, R.string.fact_strong_at_87_more)
        Fact.NEW_PLACES -> FactText(R.string.fact_new_places_title, R.string.fact_new_places, R.string.fact_new_places_more)
        Fact.SUGAR_BALANCE -> FactText(R.string.fact_sugar_balance_title, R.string.fact_sugar_balance, R.string.fact_sugar_balance_more)
        Fact.WINTER_LIGHT -> FactText(R.string.fact_winter_light_title, R.string.fact_winter_light, R.string.fact_winter_light_more)
        Fact.WINDOW -> FactText(R.string.fact_window_title, R.string.fact_window, R.string.fact_window_more)
        Fact.LOW_SPIRITS -> FactText(R.string.fact_low_spirits_title, R.string.fact_low_spirits, R.string.fact_low_spirits_more)
        Fact.COBBLES -> FactText(R.string.fact_cobbles_title, R.string.fact_cobbles, R.string.fact_cobbles_more)
        Fact.CALM_FOREST -> FactText(R.string.fact_calm_forest_title, R.string.fact_calm_forest, R.string.fact_calm_forest_more)
        Fact.MORE_ENERGY -> FactText(R.string.fact_more_energy_title, R.string.fact_more_energy, R.string.fact_more_energy_more)
        Fact.HAPPY_GAIT -> FactText(R.string.fact_happy_gait_title, R.string.fact_happy_gait, R.string.fact_happy_gait_more)
        Fact.OUTDOORS -> FactText(R.string.fact_outdoors_title, R.string.fact_outdoors, R.string.fact_outdoors_more)
        Fact.FOUR_YEARS -> FactText(R.string.fact_four_years_title, R.string.fact_four_years, R.string.fact_four_years_more)
    }

class MedalText(@param:StringRes val name: Int, @param:PluralsRes val task: Int, @param:DrawableRes val icon: Int)

val Medal.text: MedalText
    get() = when (this) {
        Medal.FIRST_STEP -> MedalText(R.string.medal_first_step, R.plurals.medal_first_step_task, R.drawable.ic_medal_first_step)
        Medal.LONG_BREATH -> MedalText(R.string.medal_long_breath, R.plurals.medal_long_breath_task, R.drawable.ic_medal_long_breath)
        Medal.LUCKY_STREAK -> MedalText(R.string.medal_lucky_streak, R.plurals.medal_lucky_streak_task, R.drawable.ic_medal_lucky_streak)
        Medal.KEPT_PROMISE -> MedalText(R.string.medal_kept_promise, R.plurals.medal_kept_promise_task, R.drawable.ic_medal_kept_promise)
        Medal.EXTRA_LAP -> MedalText(R.string.medal_extra_lap, R.plurals.medal_extra_lap_task, R.drawable.ic_medal_extra_lap)
        Medal.REGULAR -> MedalText(R.string.medal_regular, R.plurals.medal_regular_task, R.drawable.ic_medal_regular)
        Medal.FAITHFUL -> MedalText(R.string.medal_faithful, R.plurals.medal_faithful_task, R.drawable.ic_medal_faithful)
        Medal.HOME_TURF -> MedalText(R.string.medal_home_turf, R.plurals.medal_home_turf_task, R.drawable.ic_medal_home_turf)
        Medal.EXPLORER -> MedalText(R.string.medal_explorer, R.plurals.medal_explorer_task, R.drawable.ic_medal_explorer)
        Medal.MOUNTAIN_GOAT -> MedalText(R.string.medal_mountain_goat, R.plurals.medal_mountain_goat_task, R.drawable.ic_medal_mountain_goat)
        Medal.EARLY_BIRD -> MedalText(R.string.medal_early_bird, R.plurals.medal_early_bird_task, R.drawable.ic_medal_early_bird)
        Medal.EVENING_GLOW -> MedalText(R.string.medal_evening_glow, R.plurals.medal_evening_glow_task, R.drawable.ic_medal_evening_glow)
        Medal.SUNDAY -> MedalText(R.string.medal_sunday, R.plurals.medal_sunday_task, R.drawable.ic_medal_sunday)
        Medal.WINTER -> MedalText(R.string.medal_winter, R.plurals.medal_winter_task, R.drawable.ic_medal_winter)
        Medal.ALL_YEAR -> MedalText(R.string.medal_all_year, R.plurals.medal_all_year_task, R.drawable.ic_medal_all_year)
        Medal.HOLIDAY -> MedalText(R.string.medal_holiday, R.plurals.medal_holiday_task, R.drawable.ic_medal_holiday)
        Medal.LONG_DISTANCE -> MedalText(R.string.medal_long_distance, R.plurals.medal_long_distance_task, R.drawable.ic_medal_long_distance)
        Medal.CURIOUS -> MedalText(R.string.medal_curious, R.plurals.medal_curious_task, R.drawable.ic_medal_curious)
        Medal.NEW_START -> MedalText(R.string.medal_new_start, R.plurals.medal_new_start_task, R.drawable.ic_medal_new_start)
    }
