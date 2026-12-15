package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLoad
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastRepository
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastSource

/**
 * The forecast a trip day shows for one of its points. Opening a day shows any forecast saved near it at once,
 * even an old one, and only asks the network when that one is old and the phone is online; without a saved one
 * it asks anyway. A refresh ([forceRefresh]) always asks, and falls back to the saved forecast when that fails.
 */
internal suspend fun WeatherForecastRepository.tripDayForecast(
    location: WeatherForecastLocation,
    forceRefresh: Boolean,
): WeatherForecastLoad {
    if (!forceRefresh) {
        val saved = savedNear(location)
        if (saved != null && (saved.source != WeatherForecastSource.STALE_CACHE || !isOnline())) return saved
    }
    return forecast(location, forceRefresh, requireHourlyForecast = true)
}
