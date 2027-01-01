package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/**
 * The radar and the snow cover show what is there now, the forecast a chosen hour. Their colours would mix, so the last
 * one turned on shows.
 */
@Composable
internal fun ShowRadarOrForecast(settings: MutableState<PhoneMapSettings>) {
    val forecast = settings.value.weatherOverlayEnabled
    val live = PhoneConditionsState.layer.takeIf { it.mixesWithForecast }
    LaunchedEffect(forecast) {
        if (forecast && PhoneConditionsState.layer.mixesWithForecast) {
            PhoneConditionsState.select(PhoneConditionsLayer.NONE)
        }
    }
    LaunchedEffect(live) {
        if (live != null && settings.value.weatherOverlayEnabled) {
            settings.value = settings.value.copy(weatherOverlayEnabled = false)
        }
    }
}

/** The radar and the forecast both colour rain; snow on the ground and snow to come are both violet. */
internal val PhoneConditionsLayer.mixesWithForecast: Boolean
    get() = this == PhoneConditionsLayer.RADAR || this == PhoneConditionsLayer.SNOW
