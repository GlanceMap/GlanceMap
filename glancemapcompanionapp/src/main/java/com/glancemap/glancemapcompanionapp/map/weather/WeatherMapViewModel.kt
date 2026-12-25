package com.glancemap.glancemapcompanionapp.map.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture

/** Keeps the map's weather across rotation; [WeatherMapController] does the work. */
internal class WeatherMapViewModel(
    provider: WeatherMapProvider,
    store: WeatherMapForecastStore,
) : ViewModel() {
    val controller =
        WeatherMapController(
            scope = viewModelScope,
            provider = provider,
            store = store,
            log = { PhoneDebugCapture.log("Weather", it) },
        )

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    val application = checkNotNull(this[APPLICATION_KEY])
                    WeatherMapViewModel(OpenMeteoWeatherMapProvider(), FileWeatherMapForecastStore(application))
                }
            }
    }
}
