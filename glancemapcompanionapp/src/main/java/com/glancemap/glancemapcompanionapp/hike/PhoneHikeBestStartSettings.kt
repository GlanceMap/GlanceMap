package com.glancemap.glancemapcompanionapp.hike

import android.content.Context

/** Whether best starts must stay in daylight. */
internal enum class PhoneHikeDaylightRule {
    /** Never starts before sunrise; finishing after sunset weighs heavily. */
    DAYLIGHT_ONLY,

    /** May start in the dark (alpine starts); finishing after sunset still weighs heavily. */
    DARK_START,

    /** Sunrise and sunset do not count. */
    IGNORE,
}

/** What the hiker minds most, which sets the weights of [phoneHikeStartScore]. */
internal enum class PhoneHikeStartPriority(
    val weights: PhoneHikeStartWeights,
) {
    BALANCED(PhoneHikeStartWeights()),
    STAY_DRY(PhoneHikeStartWeights(rainPerMillimeter = 25.0, wetAlertFactor = 2.0)),
    AVOID_WIND(PhoneHikeStartWeights(gustFromKmh = 10.0, perGustKmh = 0.5, gustAlert = 15.0)),
    AVOID_COLD(PhoneHikeStartWeights(coldAlert = 6.0, coldBelowCelsius = 5.0)),
    AVOID_HEAT(PhoneHikeStartWeights(heatAboveCelsius = 24.0)),
}

/**
 * How much each part of the forecast counts against a start. The defaults are the Balanced weights: rain counts
 * most, then each warning, then wind above a light breeze; temperature only through the cold warning.
 */
internal data class PhoneHikeStartWeights(
    val rainPerMillimeter: Double = 10.0,
    val gustFromKmh: Double = 20.0,
    val perGustKmh: Double = 0.2,
    val wetAlertFactor: Double = 1.0,
    val gustAlert: Double = 6.0,
    val coldAlert: Double = 3.0,
    /** Each degree the coldest feels-like temperature is below this counts [perDegree]; null ignores it. */
    val coldBelowCelsius: Double? = null,
    /** Each degree the warmest feels-like temperature is above this counts [perDegree]; null ignores it. */
    val heatAboveCelsius: Double? = null,
    val perDegree: Double = 1.5,
)

/** The hiker's idea of a good start, set once in the TBT settings and used by Find best start. */
internal data class PhoneHikeBestStartSettings(
    /** Earliest start hour, local time; null starts at sunrise. */
    val earliestHour: Int? = null,
    /** Latest start hour, local time. */
    val latestHour: Int = 15,
    val daylight: PhoneHikeDaylightRule = PhoneHikeDaylightRule.DAYLIGHT_ONLY,
    val priority: PhoneHikeStartPriority = PhoneHikeStartPriority.BALANCED,
    /** Today and the following days, as far as the forecast goes. */
    val days: Int = 3,
)

internal val PHONE_HIKE_EARLIEST_START_HOURS = (3..10).toList()
internal val PHONE_HIKE_LATEST_START_HOURS = (9..18).toList()
internal val PHONE_HIKE_BEST_START_DAYS = (1..3).toList()

/** Saves [PhoneHikeBestStartSettings] on the phone. */
internal class PhoneHikeBestStartPreferences(
    context: Context,
) {
    private val preferences = context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): PhoneHikeBestStartSettings {
        val defaults = PhoneHikeBestStartSettings()
        val earliest = preferences.getInt(KEY_EARLIEST, SUNRISE)
        return PhoneHikeBestStartSettings(
            earliestHour = earliest.takeIf { it in PHONE_HIKE_EARLIEST_START_HOURS },
            latestHour =
                preferences.getInt(KEY_LATEST, defaults.latestHour).takeIf { it in PHONE_HIKE_LATEST_START_HOURS }
                    ?: defaults.latestHour,
            daylight = enumOrDefault(preferences.getString(KEY_DAYLIGHT, null), defaults.daylight),
            priority = enumOrDefault(preferences.getString(KEY_PRIORITY, null), defaults.priority),
            days =
                preferences.getInt(KEY_DAYS, defaults.days).takeIf { it in PHONE_HIKE_BEST_START_DAYS }
                    ?: defaults.days,
        )
    }

    fun save(settings: PhoneHikeBestStartSettings) {
        preferences
            .edit()
            .putInt(KEY_EARLIEST, settings.earliestHour ?: SUNRISE)
            .putInt(KEY_LATEST, settings.latestHour)
            .putString(KEY_DAYLIGHT, settings.daylight.name)
            .putString(KEY_PRIORITY, settings.priority.name)
            .putInt(KEY_DAYS, settings.days)
            .apply()
    }

    /** Settings' Reset to defaults: the store holds nothing else. */
    fun reset() {
        preferences.edit().clear().commit()
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_hike_best_start"
        const val KEY_EARLIEST = "earliest_hour"
        const val KEY_LATEST = "latest_hour"
        const val KEY_DAYLIGHT = "daylight"
        const val KEY_PRIORITY = "priority"
        const val KEY_DAYS = "days"
        const val SUNRISE = -1
    }
}

private inline fun <reified T : Enum<T>> enumOrDefault(
    name: String?,
    default: T,
): T = enumValues<T>().firstOrNull { it.name == name } ?: default
