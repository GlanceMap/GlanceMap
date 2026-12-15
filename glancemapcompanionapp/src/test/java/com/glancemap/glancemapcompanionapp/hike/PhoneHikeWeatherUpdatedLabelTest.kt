package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class PhoneHikeWeatherUpdatedLabelTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 13)

    @Test
    fun `a forecast from today shows its time`() {
        val label = phoneHikeWeatherUpdatedLabel(listOf(sample(today, 15)), zone, today)
        assertTrue(label.orEmpty().contains("15"))
    }

    @Test
    fun `a forecast from earlier this week shows only its weekday so it fits under the icon`() {
        val day = today.minusDays(2)
        val label = phoneHikeWeatherUpdatedLabel(listOf(sample(day, 15)), zone, today)
        assertEquals(day.format(DateTimeFormatter.ofPattern("EEE")), label)
    }

    @Test
    fun `an older forecast shows its day and month, from the oldest sample`() {
        val old = today.minusDays(9)
        val label = phoneHikeWeatherUpdatedLabel(listOf(sample(today, 10), sample(old, 8)), zone, today)
        assertEquals(old.format(DateTimeFormatter.ofPattern("d MMM")), label)
    }

    @Test
    fun `no forecast has no label`() {
        assertNull(phoneHikeWeatherUpdatedLabel(emptyList(), zone, today))
    }

    private fun sample(
        day: LocalDate,
        hour: Int,
    ) = PhoneHikeWeatherSample(
        segmentIndex = 0,
        fraction = 0.0,
        forecast =
            WeatherForecast(
                WeatherForecastLocation(46.0, 11.0, 1_000.0, "Route forecast"),
                day.atTime(hour, 0).toInstant(zone).toEpochMilli(),
                WeatherCurrentConditions(null, null, null, null, null),
                null,
            ),
        stale = false,
    )
}
