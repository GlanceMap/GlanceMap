package com.glancemap.glancemapcompanionapp.map.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastModelSelection

/**
 * The map's copy of General settings. The Weather page can change the forecast model on its own (its settings
 * sheet saves straight to the preferences), so the copy follows the published model; otherwise the next General
 * change made on the map would save the old model back.
 */
@Composable
internal fun rememberPhoneGeneralSettingsSlot(
    preferences: PhoneGeneralSettingsPreferences,
): MutableState<PhoneGeneralSettings> {
    val slot = remember(preferences) { mutableStateOf(preferences.load()) }
    val model = WeatherForecastModelSelection.current
    LaunchedEffect(model) {
        if (slot.value.weatherModel != model) slot.value = slot.value.copy(weatherModel = model)
    }
    return slot
}
