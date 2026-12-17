package com.glancemap.glancemapcompanionapp.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeatherHourAtTest {
    private val hours =
        listOf(
            hour("13:00", temperature = 10.0, rain = 0.0, gust = 20.0, code = 0),
            hour("14:00", temperature = 12.0, rain = 2.0, gust = 50.0, code = 61),
        )

    @Test
    fun rainGustsAndCodeComeFromTheHourTheMomentFallsIn() {
        // 13:20 is in the 13:00–14:00 hour, which Open-Meteo stamps 14:00; the temperature is the nearest stamp's.
        val outlook = requireNotNull(at("13:20"))
        assertEquals(10.0, outlook.temperatureCelsius!!, 0.0)
        assertEquals(2.0, outlook.precipitationMillimeters!!, 0.0)
        assertEquals(50.0, outlook.windGustKilometersPerHour!!, 0.0)
        assertEquals(61, outlook.weatherCode)
        assertEquals(90.0, outlook.precipitationProbabilityPercent!!, 0.0)
    }

    @Test
    fun aMomentOnTheHourStartsTheNextHour() {
        assertEquals(2.0, at("13:00")!!.precipitationMillimeters!!, 0.0)
        assertEquals(10.0, at("13:00")!!.temperatureCelsius!!, 0.0)
    }

    @Test
    fun pastTheLastHourTheNearestHourStandsAndFurtherOutNothing() {
        val outlook = requireNotNull(at("14:20"))
        assertEquals(12.0, outlook.temperatureCelsius!!, 0.0)
        assertEquals(2.0, outlook.precipitationMillimeters!!, 0.0)
        assertNull(at("16:00"))
    }

    @Test
    fun detailStepsWidenWithLeadTime() {
        assertEquals(listOf(1, 1, 3, 3, 3, 6, 6), listOf(0L, 1L, 2L, 3L, 4L, 5L, 9L).map(::weatherDetailStepHours))
    }

    private fun at(time: String): WeatherHourlyOutlook? {
        val stamp = { hour: WeatherHourlyOutlook -> seconds(hour.timeIso8601!!.substringAfter('T')) }
        return weatherOutlookAt(hours, seconds(time), stamp, { it })
    }

    private fun seconds(time: String): Long = LocalDateTime.parse("2026-12-15T$time").toEpochSecond(ZoneOffset.UTC)

    private fun hour(
        time: String,
        temperature: Double,
        rain: Double,
        gust: Double,
        code: Int,
    ) = WeatherHourlyOutlook(
        precipitationProbabilityPercent = if (rain > 0) 90.0 else 0.0,
        precipitationMillimeters = rain,
        weatherCode = code,
        windSpeedKilometersPerHour = 10.0,
        windGustKilometersPerHour = gust,
        visibilityMeters = null,
        freezingLevelHeightMeters = 2_000.0,
        timeIso8601 = "2026-12-15T$time",
        temperatureCelsius = temperature,
    )
}
