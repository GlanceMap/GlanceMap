package com.glancemap.glancemapcompanionapp.weather

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
    var searching by rememberSaveable { mutableStateOf(false) }
    val currentWeatherRequest =
        rememberCurrentWeatherRequest { granted -> if (granted) controller.current() else controller.locationDenied() }
    val savedForecasts =
        savedWeatherForecasts(weatherViewModel, weatherState, weatherHistoryVersion, currentWeatherRequest)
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
                source = if (searching) WeatherSource.SEARCH else weatherState.source,
            ),
        onBack = onBack,
        sourceControls =
            weatherSourceControls(weatherViewModel, weatherState, searching, { searching = it }) { source ->
                when (source) {
                    WeatherSource.HERE -> currentWeatherRequest()
                    WeatherSource.MAP -> onPickOnMap()
                    WeatherSource.SEARCH -> Unit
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
                controller.load(location, forceRefresh, weatherState.source ?: WeatherSource.MAP)
            }
        },
    )
}

/**
 * The source chips' actions: Search toggles its field, the other sources close it and run [onSource]. A picked
 * place loads as a Search place.
 */
@Composable
private fun weatherSourceControls(
    weatherViewModel: LocationWeatherViewModel,
    weatherState: LocationWeatherState,
    searching: Boolean,
    onSearching: (Boolean) -> Unit,
    onSource: (WeatherSource) -> Unit,
): WeatherSourceControls {
    val remembered by produceState<WeatherSourceChoice?>(null) { value = weatherViewModel.rememberedSource() }
    val search = weatherViewModel.placeSearch
    return WeatherSourceControls(
        onChoose = { source ->
            val open = source == WeatherSource.SEARCH && !searching
            onSearching(open)
            if (!open) search.cancel()
            onSource(source)
        },
        searchContent = {
            if (searching) {
                WeatherPlaceSearch(
                    search = search,
                    online = remember { weatherViewModel.isOnlineSearchEnabled() },
                    bias = weatherSearchBias(weatherState.location, remembered?.location),
                ) { place ->
                    onSearching(false)
                    search.cancel()
                    weatherViewModel.controller.load(place, source = WeatherSource.SEARCH)
                }
            }
        },
    )
}

/**
 * The saved forecasts, newest first. With nothing else to show (first visit, or after the app restarted) the
 * page opens on the last source used, a remembered Map or Search place included, else the newest saved forecast.
 */
@Composable
private fun savedWeatherForecasts(
    weatherViewModel: LocationWeatherViewModel,
    weatherState: LocationWeatherState,
    historyVersion: Int,
    onHere: () -> Unit,
): List<WeatherForecast> {
    val savedForecasts by produceState<List<WeatherForecast>?>(
        null,
        weatherState.weather.forecast,
        historyVersion,
    ) {
        value = weatherViewModel.savedForecasts()
    }
    val showsNothing =
        !weatherState.isLocating &&
            weatherState.location == null &&
            weatherState.weather.forecast == null &&
            weatherState.weather.message == null
    // Once per page visit, after the saved forecasts have loaded, so a later Clear does not reopen one.
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(savedForecasts, showsNothing) {
        val saved = savedForecasts ?: return@LaunchedEffect
        if (started || !showsNothing) {
            started = true
            return@LaunchedEffect
        }
        started = true
        val controller = weatherViewModel.controller
        when (val startup = weatherStartup(weatherViewModel.rememberedSource(), saved.firstOrNull())) {
            WeatherStartup.Here -> onHere()
            is WeatherStartup.Place -> controller.load(startup.location, source = startup.source)
            is WeatherStartup.Saved -> controller.showSaved(startup.forecast)
            WeatherStartup.Nothing -> Unit
        }
    }
    return savedForecasts.orEmpty()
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
