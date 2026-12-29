package com.glancemap.glancemapcompanionapp.map.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class WeatherMapTextsTest {
    @Test
    fun aSpellNamesItsDayOnce() {
        assertEquals("08:00", weatherMapEndText(rain(from = at(28, 5), until = at(28, 8)), ZoneOffset.UTC))
    }

    @Test
    fun aSpellIntoTheNextDayNamesThatDayToo() {
        val end = weatherMapEndText(rain(from = at(28, 22), until = at(29, 1)), ZoneOffset.UTC)
        assertEquals(weatherMapTimeText(at(29, 1), todayEpochSeconds = at(28, 0), ZoneOffset.UTC), end)
        assertTrue(end, end.endsWith(" 01:00"))
    }

    @Test
    fun aStartRoundedToMidnightBelongsToTheNewDay() {
        val spell = rain(from = at(28, 23) + 59 * 60, until = at(29, 2))
        assertEquals("02:00", weatherMapEndText(spell, ZoneOffset.UTC))
    }

    @Test
    fun theForecastIsCreditedOnlyWhereItShows() {
        val credit = weatherMapAttribution(enabled = true, terrain = false).orEmpty()
        assertTrue(credit, "https://open-meteo.com/" in credit && "Open-Meteo.com" in credit)
        assertNull(weatherMapAttribution(enabled = false, terrain = false))
        assertNull(weatherMapAttribution(enabled = true, terrain = true))
    }

    private fun rain(
        from: Long,
        until: Long,
    ) = WeatherMapOutlook.Wet(WeatherMapKind.RAIN, from, until, more = false)

    private fun at(
        day: Int,
        hour: Int,
    ): Long = LocalDateTime.of(2026, 12, day, hour, 0).toEpochSecond(ZoneOffset.UTC)
}
