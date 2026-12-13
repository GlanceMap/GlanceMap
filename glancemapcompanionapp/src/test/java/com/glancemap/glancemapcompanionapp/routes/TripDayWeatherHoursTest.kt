package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripDayWeatherHoursTest {
    @Test
    fun `each hour from start to one past arrival comes from the point the hiker is nearest to then`() {
        val weather =
            TripDayWeatherUiState(
                samples =
                    listOf(
                        sample(TripDayWeatherSamplePosition.START, "09:00", celsius = 1.0),
                        sample(TripDayWeatherSamplePosition.MIDPOINT, "12:30", celsius = 5.0),
                        sample(TripDayWeatherSamplePosition.FINISH, "16:52", celsius = -2.0),
                    ),
            )

        val hours = tripDayWeatherHours(weather)

        assertEquals((9..17).map { "2026-12-13T%02d:00".format(it) }, hours.map { it.timeIso8601 })
        assertEquals(listOf(1.0, 1.0, 5.0, 5.0, 5.0, 5.0, -2.0, -2.0, -2.0), hours.map { it.temperatureCelsius })
    }

    @Test
    fun `a day without planned times has no hours`() {
        assertTrue(tripDayWeatherHours(null).isEmpty())
        val unplanned = sample(TripDayWeatherSamplePosition.STAY, null, celsius = 3.0)
        assertTrue(tripDayWeatherHours(TripDayWeatherUiState(samples = listOf(unplanned))).isEmpty())
    }

    private fun sample(
        position: TripDayWeatherSamplePosition,
        time: String?,
        celsius: Double,
    ) = TripDayWeatherSampleUi(
        target = TripDayWeatherSampleTarget(position, 0.0, 0L, LOCATION),
        forecast =
            WeatherForecast(
                location = LOCATION,
                fetchedAtEpochMillis = 1_000L,
                current = WeatherCurrentConditions(null, null, null, null, null),
                nextHour = null,
                hourly = (0..23).map { hour(it, celsius) },
            ),
        scheduledTimeIso8601 = time?.let { "2026-12-13T$it" },
    )

    private fun hour(
        hour: Int,
        celsius: Double,
    ) = WeatherHourlyOutlook(
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        timeIso8601 = "2026-12-13T%02d:00".format(hour),
        temperatureCelsius = celsius,
    )

    private companion object {
        val LOCATION = WeatherForecastLocation(47.4, 11.1, null, "Day 3")
    }
}
