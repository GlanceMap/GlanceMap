package com.glancemap.glancemapcompanionapp.weather

import android.app.Application
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchReply
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchRepository
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchRequest
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Everything [LocationWeatherViewModel] reads or starts outside itself. [locationWeatherDependencies] builds it
 * from the app; tests pass in-memory stand-ins and a test dispatcher.
 */
internal class LocationWeatherDependencies(
    val repository: WeatherForecastRepository,
    val places: LocationWeatherPlaces,
    val sources: LocationWeatherSources,
    val texts: LocationWeatherTexts,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

/** Place lookups: the online-search setting, reverse geocoding, place search and the phone's own position. */
internal class LocationWeatherPlaces(
    val onlineSearchEnabled: () -> Boolean,
    val placeName: suspend (latitude: Double, longitude: Double) -> String?,
    val search: suspend (PhoneMapSearchRequest, (PhoneMapSearchReply) -> Unit) -> PhoneMapSearchReply,
    val currentLocation: suspend () -> WeatherForecastLocation?,
)

/** The remembered source the Weather page opens on. */
internal class LocationWeatherSources(
    val load: () -> WeatherSourceChoice?,
    val save: (WeatherSourceChoice) -> Unit,
)

internal class LocationWeatherTexts(
    val locationUnavailable: String,
    val forecastUnavailable: String,
)

internal fun locationWeatherDependencies(application: Application): LocationWeatherDependencies {
    val repository =
        WeatherForecastRepository(
            OpenMeteoWeatherForecastProvider(),
            FileWeatherForecastStore(application),
        )
    val generalSettings = PhoneGeneralSettingsPreferences(application)
    val placeNames = WeatherPlaceNameLookup()
    val sourcePreferences = WeatherSourcePreferences(application)
    return LocationWeatherDependencies(
        repository = repository,
        places =
            LocationWeatherPlaces(
                onlineSearchEnabled = generalSettings::isOnlineSearchEnabled,
                placeName = placeNames::placeName,
                search = PhoneMapSearchRepository(application)::search,
                currentLocation = {
                    requestCurrentWeatherLocation(application, application.getString(R.string.weather_current_location))
                },
            ),
        sources = LocationWeatherSources(load = sourcePreferences::load, save = sourcePreferences::save),
        texts =
            LocationWeatherTexts(
                locationUnavailable = application.getString(R.string.weather_location_unavailable),
                forecastUnavailable =
                    application.getString(
                        R.string.route_library_weather_forecast_is_unavailable_check_your_connection,
                    ),
            ),
    )
}
