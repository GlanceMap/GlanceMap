package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.routes.RouteWeatherUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

internal data class LocationWeatherState(
    val location: WeatherForecastLocation? = null,
    val isLocating: Boolean = false,
    val weather: RouteWeatherUiState = RouteWeatherUiState(),
    val isSavedSnapshot: Boolean = false,
    /** Where the shown place came from; null before a choice and for a saved snapshot. */
    val source: WeatherSource? = null,
)

/** Explicit location forecasts have independent state from route, mission and live-hike weather. */
internal class LocationWeatherController(
    private val scope: CoroutineScope,
    private val forecast: suspend (WeatherForecastLocation, Boolean) -> RouteWeatherUiState,
    private val currentLocation: suspend () -> WeatherForecastLocation?,
    private val locationUnavailable: String,
    private val forecastUnavailable: String,
    /** Called with each place the user picks, so the next start opens on it. */
    private val onChosen: (WeatherSourceChoice) -> Unit = {},
) {
    private val mutableState = MutableStateFlow(LocationWeatherState())
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    private var generation = 0L

    fun current() {
        onChosen(WeatherSourceChoice(WeatherSource.HERE))
        request(null, false, WeatherSource.HERE)
    }

    /** A place picked on the map unless [source] says otherwise, such as a searched place. */
    fun load(
        location: WeatherForecastLocation,
        forceRefresh: Boolean = false,
        source: WeatherSource = WeatherSource.MAP,
    ) {
        if (source != WeatherSource.HERE) onChosen(WeatherSourceChoice(source, location))
        request(location, forceRefresh, source)
    }

    fun showSaved(forecast: WeatherForecast) {
        cancel()
        mutableState.value =
            LocationWeatherState(
                location = forecast.location,
                weather = RouteWeatherUiState(forecast = forecast, isCached = true),
                isSavedSnapshot = true,
            )
    }

    fun cancel() {
        generation++
        job?.cancel()
        mutableState.value = state.value.copy(isLocating = false, weather = state.value.weather.copy(isLoading = false))
    }

    fun locationDenied() {
        cancel()
        mutableState.value =
            LocationWeatherState(
                weather = RouteWeatherUiState(message = locationUnavailable),
                source = WeatherSource.HERE,
            )
    }

    fun clear() {
        cancel()
        mutableState.value = LocationWeatherState()
    }

    private fun request(
        location: WeatherForecastLocation?,
        forceRefresh: Boolean,
        source: WeatherSource,
    ) {
        cancel()
        val requestGeneration = generation
        val previous = state.value.takeIf { location != null && it.location == location }
        mutableState.value =
            LocationWeatherState(
                location = location,
                isLocating = location == null,
                weather = (previous?.weather ?: RouteWeatherUiState()).copy(isLoading = true, message = null),
                isSavedSnapshot = previous?.isSavedSnapshot == true,
                source = source,
            )
        job =
            scope.launch {
                runCatching {
                    val target = location ?: currentLocation() ?: error("Location unavailable")
                    coroutineContext.ensureActive()
                    if (generation == requestGeneration) {
                        mutableState.value = state.value.copy(location = target, isLocating = false)
                    }
                    target to forecast(target, forceRefresh)
                }.onSuccess { (target, weather) ->
                    if (generation == requestGeneration) {
                        mutableState.value = LocationWeatherState(target, weather = weather, source = source)
                    }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    if (generation == requestGeneration) {
                        val message = if (state.value.location == null) locationUnavailable else forecastUnavailable
                        mutableState.value =
                            state.value.copy(
                                isLocating = false,
                                weather = state.value.weather.copy(isLoading = false, message = message),
                            )
                    }
                }
            }
    }
}
