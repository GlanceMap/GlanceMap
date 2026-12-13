package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/**
 * Whether the day sheet shows its hourly weather row; hidden until the user opens it, then kept for every day and
 * across restarts until they close it. Kept in General settings' own file, so a reset to defaults clears it.
 */
internal class TripDayWeatherHoursPreference(
    private val preferences: SharedPreferences,
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(GENERAL_SETTINGS_PREFERENCES_NAME, Context.MODE_PRIVATE),
    )

    fun isExpanded(): Boolean = preferences.getBoolean(KEY_EXPANDED, false)

    fun setExpanded(expanded: Boolean) {
        preferences.edit().putBoolean(KEY_EXPANDED, expanded).apply()
    }

    private companion object {
        // PhoneGeneralSettingsPreferences' file, which reset to defaults clears.
        const val GENERAL_SETTINGS_PREFERENCES_NAME = "phone_general_settings"
        const val KEY_EXPANDED = "trip_day_weather_hours_expanded"
    }
}

/** The hourly row's open state for the day sheet: read once, saved on each toggle. */
internal class TripDayWeatherHoursToggle(
    private val state: MutableState<Boolean>,
    private val preference: TripDayWeatherHoursPreference,
) {
    val expanded: Boolean
        get() = state.value

    /** The row's last height in pixels, kept while a day's hours load so nothing under it moves; 0 before any. */
    var rowHeightPx by mutableIntStateOf(0)

    fun toggle() {
        state.value = !state.value
        preference.setExpanded(state.value)
    }
}

@Composable
internal fun rememberTripDayWeatherHoursToggle(): TripDayWeatherHoursToggle {
    val context = LocalContext.current
    return remember(context) {
        val preference = TripDayWeatherHoursPreference(context)
        TripDayWeatherHoursToggle(mutableStateOf(preference.isExpanded()), preference)
    }
}
