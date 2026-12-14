package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TripDayWeatherHoursTest {
    @Test
    fun `each hour from start to one past arrival comes from the point the hiker is nearest to then`() {
        val weather =
            TripDayWeatherUiState(
                samples =
                    listOf(
                        sample(TripDayWeatherSamplePosition.START, "09:00", celsius = 1.0),
                        sample(TripDayWeatherSamplePosition.ALONG, "12:30", celsius = 5.0),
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

    @Test
    fun `further ahead the hour row keeps every third and then every sixth hour`() {
        val today = LocalDate.parse("2026-12-14")
        val hours = { date: String -> (0..23).map { hour(date, it) } }
        assertEquals(24, hours("2026-12-15").coarserFurtherAhead(today).size)
        assertEquals(listOf(0, 3, 6, 9, 12, 15, 18, 21), hours("2026-12-17").coarserFurtherAhead(today).map(::hourOf))
        assertEquals(listOf(0, 6, 12, 18), hours("2026-12-20").coarserFurtherAhead(today).map(::hourOf))
        assertEquals(listOf(7), listOf(hour("2026-12-20", 7)).coarserFurtherAhead(today).map(::hourOf))
    }

    private fun hour(
        date: String,
        hour: Int,
    ) = WeatherHourlyOutlook(
        null,
        null,
        null,
        null,
        null,
        null,
        null,
        "%sT%02d:00".format(date, hour),
    )

    private fun hourOf(outlook: WeatherHourlyOutlook): Int =
        outlook.timeIso8601!!
            .substringAfter('T')
            .take(2)
            .toInt()
}
