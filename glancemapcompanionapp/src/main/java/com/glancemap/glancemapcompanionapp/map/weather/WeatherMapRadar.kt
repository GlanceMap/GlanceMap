package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/** The radar shows now and the forecast a chosen hour. Their colours would mix, so the last one turned on shows. */
@Composable
internal fun ShowRadarOrForecast(settings: MutableState<PhoneMapSettings>) {
    val forecast = settings.value.weatherOverlayEnabled
    val radar = PhoneConditionsState.layer == PhoneConditionsLayer.RADAR
    LaunchedEffect(forecast) {
        if (forecast && PhoneConditionsState.layer == PhoneConditionsLayer.RADAR) {
            PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        }
    }
    LaunchedEffect(radar) {
        if (radar && settings.value.weatherOverlayEnabled) {
            settings.value = settings.value.copy(weatherOverlayEnabled = false)
        }
    }
}
