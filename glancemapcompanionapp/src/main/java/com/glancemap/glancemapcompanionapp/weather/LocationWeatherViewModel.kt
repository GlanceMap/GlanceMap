package com.glancemap.glancemapcompanionapp.weather

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchController
import com.glancemap.glancemapcompanionapp.routes.RouteWeatherUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal class LocationWeatherViewModel(
    deps: LocationWeatherDependencies,
) : ViewModel() {
    private val repository = deps.repository
    private val places = deps.places
    private val sourcePreferences = deps.sources
    private val io = deps.io

    /** The map screen's place search, run here for the Weather page's Search source. */
    val placeSearch = PhoneMapSearchController(viewModelScope, places.search)

    /** Whether online place search is allowed; with it off, Search can only say so. */
    fun isOnlineSearchEnabled(): Boolean = places.onlineSearchEnabled()

    suspend fun rememberedSource(): WeatherSourceChoice? = withContext(io) { sourcePreferences.load() }

    suspend fun savedForecasts(): List<WeatherForecast> = withContext(io) { repository.history() }

    suspend fun clearSavedForecasts(): Boolean = withContext(io) { repository.clearHistory() }

    val controller =
        LocationWeatherController(
            scope = viewModelScope,
            forecast = { location, forceRefresh ->
                withContext(io) {
                    CompanionJourneyDiagnostics.weatherRequested(forceRefresh)
                    val result =
                        runCatching {
                            repository.forecastWithPlaceName(location, forceRefresh) {
                                if (places.onlineSearchEnabled()) {
                                    places.placeName(location.latitude, location.longitude)
                                } else {
                                    null
                                }
                            }
                        }.onFailure { error ->
                            if (error !is CancellationException) CompanionJourneyDiagnostics.weatherFailed(error)
                        }.getOrThrow()
                    CompanionJourneyDiagnostics.weatherSucceeded(result.source)
                    val forecast = result.forecast
                    RouteWeatherUiState(
                        forecast = forecast.copy(location = forecast.location.copy(label = location.label)),
                        isCached = result.source != WeatherForecastSource.NETWORK,
                        isStale = result.source == WeatherForecastSource.STALE_CACHE,
                        savedSnapshotCount = repository.history(location).size,
                    )
                }
            },
            currentLocation = places.currentLocation,
            locationUnavailable = deps.texts.locationUnavailable,
            forecastUnavailable = deps.texts.forecastUnavailable,
            onChosen = sourcePreferences.save,
        )

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    LocationWeatherViewModel(locationWeatherDependencies(checkNotNull(this[APPLICATION_KEY])))
                }
            }
    }
}
