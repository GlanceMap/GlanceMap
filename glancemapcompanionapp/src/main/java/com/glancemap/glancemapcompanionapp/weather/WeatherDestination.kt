package com.glancemap.glancemapcompanionapp.weather

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.LocationWeatherState
import com.glancemap.glancemapcompanionapp.weather.LocationWeatherViewModel
import com.glancemap.glancemapcompanionapp.weather.RouteWeatherScreen
import com.glancemap.glancemapcompanionapp.weather.RouteWeatherScreenState
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherHistoryActions
import com.glancemap.glancemapcompanionapp.weather.WeatherSource
import com.glancemap.glancemapcompanionapp.weather.rememberCurrentWeatherRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The Weather page. [coroutineScope] outlives the page, so clearing the saved forecasts finishes even if the
 * page is left meanwhile.
 */
@Composable
internal fun WeatherDestination(
    weatherViewModel: LocationWeatherViewModel,
    coroutineScope: CoroutineScope,
    onBack: () -> Unit,
    onPickOnMap: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val controller = weatherViewModel.controller
    val weatherState by controller.state.collectAsStateWithLifecycle()
    var weatherHistoryVersion by remember { mutableIntStateOf(0) }
    val savedForecasts = savedWeatherForecasts(weatherViewModel, weatherState, weatherHistoryVersion)
    val currentWeatherRequest =
        rememberCurrentWeatherRequest { granted ->
            if (granted) {
                controller.current()
            } else {
                controller.locationDenied()
            }
        }
    LifecycleStartEffect(weatherViewModel) {
        onStopOrDispose { controller.cancel() }
    }
    // Before a place is chosen nothing is selected; asking for Here names it while locating.
    val askedForHere = weatherState.isLocating || weatherState.weather.message != null
    RouteWeatherScreen(
        state =
            RouteWeatherScreenState(
                placeLabel =
                    weatherState.location?.label
                        ?: resources.getString(R.string.weather_current_location).takeIf { askedForHere },
                isLocating = weatherState.isLocating,
                isSavedSnapshot = weatherState.isSavedSnapshot,
                savedForecasts = savedForecasts,
                weather = weatherState.weather,
            ),
        onBack = onBack,
        onChooseSource = { source ->
            when (source) {
                WeatherSource.HERE -> currentWeatherRequest()
                WeatherSource.MAP -> onPickOnMap()
            }
        },
        historyActions =
            WeatherHistoryActions(
                onOpen = { forecast -> controller.showSaved(forecast) },
                onClear = {
                    coroutineScope.launch {
                        clearSavedForecasts(context, weatherViewModel)
                        weatherHistoryVersion += 1
                    }
                },
            ),
        onLoadWeather = { forceRefresh ->
            val location = weatherState.location
            if (location == null) {
                currentWeatherRequest()
            } else {
                controller.load(location, forceRefresh)
            }
        },
    )
}

/** The saved forecasts, newest first; with nothing else to show, the newest one opens. */
@Composable
private fun savedWeatherForecasts(
    weatherViewModel: LocationWeatherViewModel,
    weatherState: LocationWeatherState,
    historyVersion: Int,
): List<WeatherForecast> {
    val savedForecasts by produceState(
        emptyList<WeatherForecast>(),
        weatherState.weather.forecast,
        historyVersion,
    ) {
        value = weatherViewModel.savedForecasts()
    }
    // Reopening Weather keeps what it last showed; with nothing to show (first visit,
    // or after the app restarted) it opens the newest saved forecast.
    val showsNothing =
        !weatherState.isLocating &&
            weatherState.location == null &&
            weatherState.weather.forecast == null &&
            weatherState.weather.message == null
    LaunchedEffect(savedForecasts, showsNothing) {
        val newest = savedForecasts.firstOrNull()
        if (showsNothing && newest != null) {
            weatherViewModel.controller.showSaved(newest)
        }
    }
    return savedForecasts
}

private suspend fun clearSavedForecasts(
    context: Context,
    weatherViewModel: LocationWeatherViewModel,
) {
    val cleared = weatherViewModel.clearSavedForecasts()
    if (cleared && weatherViewModel.controller.state.value.isSavedSnapshot) {
        weatherViewModel.controller.clear()
    }
    if (!cleared) {
        Toast
            .makeText(
                context,
                R.string.route_weather_clear_history_failed,
                Toast.LENGTH_LONG,
            ).show()
    }
}
