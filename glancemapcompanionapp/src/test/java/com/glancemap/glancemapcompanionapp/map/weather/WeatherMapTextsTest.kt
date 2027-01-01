package com.glancemap.glancemapcompanionapp.map.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.Locale

class WeatherMapTextsTest {
    @Test
    fun aTimeOnAnotherDayNamesTheDay() {
        assertEquals("08:00", weatherMapTimeText(at(28, 8), todayEpochSeconds = at(28, 0), ZoneOffset.UTC))
        val tomorrow = weatherMapTimeText(at(29, 1), todayEpochSeconds = at(28, 0), ZoneOffset.UTC)
        assertTrue(tomorrow, tomorrow.length > "01:00".length && tomorrow.endsWith(" 01:00"))
    }

    @Test
    fun amountsAreRainInMillimetresAndSnowInCentimetresAnHour() {
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            assertEquals("2.4 mm/h", rain(2.4).amountText(metric = true))
            assertEquals("0.09 in/h", rain(2.4).amountText(metric = false))
            assertEquals("1.4 cm/h", snow(2.0).amountText(metric = true))
            assertEquals("0.6 in/h", snow(2.0).amountText(metric = false))
            assertEquals("12.0 mm/h", storm(12.0).amountText(metric = true))
            assertNull(WeatherMapCondition.DRY.amountText())
            assertNull("a storm drawn without a rain forecast", storm(0.5).amountText())
        } finally {
            Locale.setDefault(locale)
        }
    }

    @Test
    fun theForecastIsCreditedOnlyWhereItShows() {
        val credit = weatherMapAttribution(enabled = true, terrain = false).orEmpty()
        assertTrue(credit, "https://open-meteo.com/" in credit && "Open-Meteo.com" in credit)
        assertNull(weatherMapAttribution(enabled = false, terrain = false))
        assertNull(weatherMapAttribution(enabled = true, terrain = true))
    }

    private fun storm(millimetersPerHour: Double) = WeatherMapCondition(WeatherMapKind.STORM, millimetersPerHour)

    private fun at(
        day: Int,
        hour: Int,
    ): Long = LocalDateTime.of(2026, 12, day, hour, 0).toEpochSecond(ZoneOffset.UTC)
}
