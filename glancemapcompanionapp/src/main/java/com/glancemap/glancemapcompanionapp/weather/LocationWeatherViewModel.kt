package com.glancemap.glancemapcompanionapp.weather

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionJourneyDiagnostics
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchController
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchRepository
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.routes.RouteWeatherUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class LocationWeatherViewModel(
    application: Application,
) : AndroidViewModel(application) {
    private val repository =
        WeatherForecastRepository(
            OpenMeteoWeatherForecastProvider(),
            FileWeatherForecastStore(application),
        )

    private val generalSettings = PhoneGeneralSettingsPreferences(application)
    private val placeNames = WeatherPlaceNameLookup()
    private val sourcePreferences = WeatherSourcePreferences(application)

    /** The map screen's place search, run here for the Weather page's Search source. */
    val placeSearch = PhoneMapSearchController(viewModelScope, PhoneMapSearchRepository(application)::search)

    /** Whether online place search is allowed; with it off, Search can only say so. */
    fun isOnlineSearchEnabled(): Boolean = generalSettings.isOnlineSearchEnabled()

    suspend fun rememberedSource(): WeatherSourceChoice? = withContext(Dispatchers.IO) { sourcePreferences.load() }

    suspend fun savedForecasts(): List<WeatherForecast> = withContext(Dispatchers.IO) { repository.history() }

    suspend fun clearSavedForecasts(): Boolean = withContext(Dispatchers.IO) { repository.clearHistory() }

    val controller =
        LocationWeatherController(
            scope = viewModelScope,
            forecast = { location, forceRefresh ->
                withContext(Dispatchers.IO) {
                    CompanionJourneyDiagnostics.weatherRequested(forceRefresh)
                    val result =
                        runCatching {
                            repository.forecastWithPlaceName(location, forceRefresh) {
                                if (generalSettings.isOnlineSearchEnabled()) {
                                    placeNames.placeName(location.latitude, location.longitude)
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
            currentLocation = {
                requestCurrentWeatherLocation(application, application.getString(R.string.weather_current_location))
            },
            locationUnavailable = application.getString(R.string.weather_location_unavailable),
            forecastUnavailable =
                application.getString(
                    R.string.route_library_weather_forecast_is_unavailable_check_your_connection,
                ),
            onChosen = sourcePreferences::save,
        )
}
