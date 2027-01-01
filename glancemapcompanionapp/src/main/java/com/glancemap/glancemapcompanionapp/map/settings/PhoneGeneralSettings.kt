package com.glancemap.glancemapcompanionapp.map.settings

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastModel
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastModelSelection
import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import com.glancemap.trailcore.recording.RecordingCalorieEstimate
import com.glancemap.trailcore.recording.plannedDayEnergyKcal

internal enum class PhoneActivityProfile(
    val storageValue: String,
    val label: String,
) {
    HIKE("HIKE", "Hike"),
    BIKE("BIKE", "Bike"),
    ;

    companion object {
        fun fromStorageValue(value: String?) = entries.find { it.storageValue == value } ?: HIKE
    }
}

/** Phone-side general settings shared by map, routing, and future activity calculations. */
internal data class PhoneGeneralSettings(
    val isMetric: Boolean = true,
    /** The Hike | Bike Record starts with: its last choice. Routes and settings pages have their own. */
    val recordingActivity: PhoneActivityProfile = PhoneActivityProfile.HIKE,
    val userWeightKg: Float = DEFAULT_PHONE_USER_WEIGHT_KG,
    val backpackWeightKg: Float = DEFAULT_PHONE_BACKPACK_WEIGHT_KG,
    /** Bags on the bike. A ride adds them to the backpack; a hike leaves them out. */
    val luggageWeightKg: Float = DEFAULT_PHONE_LUGGAGE_WEIGHT_KG,
    val bikeWeightKg: Float = DEFAULT_PHONE_BIKE_WEIGHT_KG,
    val timeFormat: PhoneTimeFormat = PhoneTimeFormat.SYSTEM,
    val weatherModel: WeatherForecastModel = WeatherForecastModel.AUTOMATIC,
    /** The hiker's own resting energy for a whole day, in kcal; null uses the estimate from body weight. */
    val restingKcalPerDay: Int? = null,
) {
    fun normalized(): PhoneGeneralSettings =
        copy(
            restingKcalPerDay = restingKcalPerDay?.coerceIn(MIN_PHONE_RESTING_KCAL, MAX_PHONE_RESTING_KCAL),
            userWeightKg = userWeightKg.coerceIn(MIN_PHONE_USER_WEIGHT_KG, MAX_PHONE_USER_WEIGHT_KG),
            backpackWeightKg = backpackWeightKg.coerceIn(MIN_PHONE_BACKPACK_WEIGHT_KG, MAX_PHONE_BACKPACK_WEIGHT_KG),
            luggageWeightKg = luggageWeightKg.coerceIn(MIN_PHONE_LUGGAGE_WEIGHT_KG, MAX_PHONE_LUGGAGE_WEIGHT_KG),
            bikeWeightKg = bikeWeightKg.coerceIn(MIN_PHONE_BIKE_WEIGHT_KG, MAX_PHONE_BIKE_WEIGHT_KG),
        )
}

internal class PhoneGeneralSettingsPreferences(
    private val preferences: SharedPreferences,
    /** Whether the phone itself shows 24-hour time. */
    private val phoneUses24HourFormat: () -> Boolean,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE),
        { DateFormat.is24HourFormat(context.applicationContext) },
    )

    /**
     * Loading also refreshes [PhoneClockFormat], which picks up a change to the phone's own setting, and
     * publishes the weather units and forecast model.
     */
    fun load(): PhoneGeneralSettings =
        PhoneGeneralSettings(
            isMetric = preferences.getBoolean(KEY_IS_METRIC, true),
            recordingActivity =
                PhoneActivityProfile.fromStorageValue(
                    preferences.getString(KEY_ACTIVITY_PROFILE, PhoneActivityProfile.HIKE.storageValue),
                ),
            userWeightKg = preferences.getFloat(KEY_USER_WEIGHT_KG, DEFAULT_PHONE_USER_WEIGHT_KG),
            backpackWeightKg = preferences.getFloat(KEY_BACKPACK_WEIGHT_KG, DEFAULT_PHONE_BACKPACK_WEIGHT_KG),
            // Older versions kept one weight for both, as the backpack's; it still counts once for rides.
            luggageWeightKg = preferences.getFloat(KEY_LUGGAGE_WEIGHT_KG, DEFAULT_PHONE_LUGGAGE_WEIGHT_KG),
            bikeWeightKg = preferences.getFloat(KEY_BIKE_WEIGHT_KG, DEFAULT_PHONE_BIKE_WEIGHT_KG),
            timeFormat = PhoneTimeFormat.fromStorageValue(preferences.getString(KEY_TIME_FORMAT, null)),
            weatherModel = WeatherForecastModel.fromStorageValue(preferences.getString(KEY_WEATHER_MODEL, null)),
            restingKcalPerDay = preferences.getInt(KEY_RESTING_KCAL, 0).takeIf { it > 0 },
        ).normalized().also(::applyFormats)

    private fun applyFormats(settings: PhoneGeneralSettings) {
        PhoneClockFormat.apply(settings.timeFormat, phoneUses24HourFormat())
        WeatherUnits.apply(settings.isMetric)
        WeatherForecastModelSelection.apply(settings.weatherModel)
    }

    fun isOnlineSearchEnabled(): Boolean = preferences.getBoolean(KEY_ONLINE_SEARCH_ENABLED, true)

    fun setOnlineSearchEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ONLINE_SEARCH_ENABLED, enabled).apply()
    }

    /**
     * The one online routing switch, for GPX creation and live routing: both route with the routing files on this
     * phone first and only ask BRouter online where they are missing, while this is on. Off until the user turns it
     * on, or offered from a card when files are missing. It replaces Online routing (once on by default) and the
     * live routing online fallback: a phone keeps it on if Online routing was switched on by hand, or the live
     * fallback was on with Online routing allowed.
     */
    fun isOnlineRoutingEnabled(): Boolean =
        if (preferences.contains(KEY_ONLINE_FALLBACK)) {
            preferences.getBoolean(KEY_ONLINE_FALLBACK, false)
        } else {
            val legacyOnline = preferences.getBoolean(KEY_ONLINE_ROUTING_ENABLED, true)
            val switchedOn = preferences.contains(KEY_ONLINE_ROUTING_ENABLED) && legacyOnline
            switchedOn || (legacyOnline && preferences.getBoolean(KEY_LIVE_ROUTE_ONLINE_FALLBACK, false))
        }

    fun setOnlineRoutingEnabled(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ONLINE_FALLBACK, enabled).apply()
    }

    /** Calls [onChange] when the online routing choice changes, as from GPX creation; returns the stop. */
    fun observeOnlineRouting(onChange: () -> Unit): () -> Unit {
        // Held here: SharedPreferences keeps only a weak reference to its listeners. A reset reports no key.
        val listener =
            SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key == KEY_ONLINE_FALLBACK) onChange()
            }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        return { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun save(settings: PhoneGeneralSettings): PhoneGeneralSettings {
        val normalized = settings.normalized()
        preferences
            .edit()
            .putBoolean(KEY_IS_METRIC, normalized.isMetric)
            .putString(KEY_ACTIVITY_PROFILE, normalized.recordingActivity.storageValue)
            .putFloat(KEY_USER_WEIGHT_KG, normalized.userWeightKg)
            .putFloat(KEY_BACKPACK_WEIGHT_KG, normalized.backpackWeightKg)
            .putFloat(KEY_LUGGAGE_WEIGHT_KG, normalized.luggageWeightKg)
            .putFloat(KEY_BIKE_WEIGHT_KG, normalized.bikeWeightKg)
            .putString(KEY_TIME_FORMAT, normalized.timeFormat.storageValue)
            .putString(KEY_WEATHER_MODEL, normalized.weatherModel.storageValue)
            .putInt(KEY_RESTING_KCAL, normalized.restingKcalPerDay ?: 0)
            .apply()
        applyFormats(normalized)
        return normalized
    }

    private companion object {
        const val PREFERENCES_NAME = "phone_general_settings"
        const val KEY_IS_METRIC = "is_metric"
        const val KEY_ACTIVITY_PROFILE = "activity_profile"
        const val KEY_USER_WEIGHT_KG = "user_weight_kg"
        const val KEY_BACKPACK_WEIGHT_KG = "backpack_weight_kg"
        const val KEY_LUGGAGE_WEIGHT_KG = "luggage_weight_kg"
        const val KEY_BIKE_WEIGHT_KG = "bike_weight_kg"
        const val KEY_TIME_FORMAT = "time_format"
        const val KEY_WEATHER_MODEL = "weather_model"
        const val KEY_RESTING_KCAL = "resting_kcal_per_day"
        const val KEY_ONLINE_SEARCH_ENABLED = "online_search_enabled"
        const val KEY_ONLINE_ROUTING_ENABLED = "online_routing_enabled"
        const val KEY_LIVE_ROUTE_ONLINE_FALLBACK = "live_route_online_fallback_enabled"
        const val KEY_ONLINE_FALLBACK = "routing_online_fallback_enabled"
    }
}

internal const val DEFAULT_PHONE_USER_WEIGHT_KG = 75f
internal const val MIN_PHONE_USER_WEIGHT_KG = 35f
internal const val MAX_PHONE_USER_WEIGHT_KG = 160f
internal const val DEFAULT_PHONE_BACKPACK_WEIGHT_KG = 0f
internal const val MIN_PHONE_BACKPACK_WEIGHT_KG = 0f
internal const val MAX_PHONE_BACKPACK_WEIGHT_KG = 40f
internal const val DEFAULT_PHONE_LUGGAGE_WEIGHT_KG = 0f
internal const val MIN_PHONE_LUGGAGE_WEIGHT_KG = 0f
internal const val MAX_PHONE_LUGGAGE_WEIGHT_KG = 40f
internal const val DEFAULT_PHONE_BIKE_WEIGHT_KG = 12f
internal const val MIN_PHONE_BIKE_WEIGHT_KG = 5f
internal const val MAX_PHONE_BIKE_WEIGHT_KG = 40f

/** Resting energy for a whole day estimated from body weight, at the calorie model's 1 kcal per kg per hour. */
internal fun PhoneGeneralSettings.estimatedRestingKcal(): Double = plannedDayEnergyKcal(NO_ACTIVITY, userWeightKg)

private val NO_ACTIVITY = RecordingCalorieEstimate()

/** Resting energy for a whole day: the hiker's own value when set, else the estimate from body weight. */
internal fun PhoneGeneralSettings.restingKcal(): Double = restingKcalPerDay?.toDouble() ?: estimatedRestingKcal()

internal const val MIN_PHONE_RESTING_KCAL = 800
internal const val MAX_PHONE_RESTING_KCAL = 4_000
