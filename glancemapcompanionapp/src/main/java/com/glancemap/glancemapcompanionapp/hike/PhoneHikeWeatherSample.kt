package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLoad
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class PhoneHikeWeatherSample(
    val segmentIndex: Int,
    val fraction: Double,
    val forecast: WeatherForecast,
    val stale: Boolean,
)

/** At most this many route forecasts are fetched at once. */
private const val PHONE_HIKE_FORECAST_PARALLELISM = 2

/**
 * Fetches one forecast per route position, [PHONE_HIKE_FORECAST_PARALLELISM] at a time, in route order. A position
 * whose forecast fails is left out; cancellation still propagates.
 */
@Suppress(
    "InstanceOfCheckForException",
    "TooGenericExceptionCaught",
) // Moved unchanged from PhoneHikeViewModel.loadWeather: one failed position must not fail the others.
internal suspend fun fetchPhoneHikeWeatherSamples(
    positions: List<PhoneHikePosition>,
    forecast: suspend (WeatherForecastLocation) -> WeatherForecastLoad,
): List<PhoneHikeWeatherSample> {
    val semaphore = Semaphore(PHONE_HIKE_FORECAST_PARALLELISM)
    return coroutineScope {
        positions
            .map { point ->
                async {
                    semaphore.withPermit {
                        try {
                            point.weatherSample(forecast(point.weatherLocation()))
                        } catch (error: Exception) {
                            if (error is CancellationException) throw error
                            null
                        }
                    }
                }
            }.awaitAll()
            .filterNotNull()
    }
}

/**
 * The forecasts already saved for [positions], read without any request, so a trip day whose weather was
 * downloaded shows it as soon as it opens. Positions with nothing saved nearby are left out.
 */
internal suspend fun savedPhoneHikeWeatherSamples(
    positions: List<PhoneHikePosition>,
    saved: suspend (WeatherForecastLocation) -> WeatherForecastLoad?,
): List<PhoneHikeWeatherSample> {
    val samples = positions.mapNotNull { point -> saved(point.weatherLocation())?.let(point::weatherSample) }
    return samples
}

private fun PhoneHikePosition.weatherLocation(): WeatherForecastLocation {
    val label = "Route forecast"
    return WeatherForecastLocation(coordinate.latitude, coordinate.longitude, elevationMeters, label)
}

private fun PhoneHikePosition.weatherSample(load: WeatherForecastLoad): PhoneHikeWeatherSample {
    val stale = load.source == WeatherForecastSource.STALE_CACHE
    return PhoneHikeWeatherSample(segmentIndex, fraction, load.forecast, stale)
}

/** The notice shown once route forecasts load: some positions without a forecast make it partial. */
internal fun phoneHikeWeatherLoadedMessage(
    sampleCount: Int,
    positionCount: Int,
): Int? = if (sampleCount < positionCount) R.string.hike_weather_partial else null
