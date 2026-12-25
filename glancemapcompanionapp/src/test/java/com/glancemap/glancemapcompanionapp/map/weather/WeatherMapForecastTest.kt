package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherMapForecastTest {
    @Test
    fun `a frame describes the step before its stamp`() {
        val forecast = testForecast(frames = 3) { _, _, _ -> WeatherMapCondition.DRY }

        assertNull(forecast.frameAt(TEST_START_SECONDS - 1))
        assertEquals(0, forecast.frameAt(TEST_START_SECONDS))
        assertEquals(0, forecast.frameAt(TEST_START_SECONDS + 899))
        // On the stamp itself the next step begins, as for the app's other forecasts.
        assertEquals(1, forecast.frameAt(TEST_START_SECONDS + 900))
        assertEquals(2, forecast.frameAt(TEST_START_SECONDS + 2_699))
        assertNull(forecast.frameAt(TEST_START_SECONDS + 2_700))
        assertEquals(TEST_START_SECONDS + 2_700, forecast.endEpochSeconds)
    }

    @Test
    fun `rain fades between a wet and a dry point`() {
        val forecast = testForecast { _, _, column -> if (column < 4) rain(4.0) else WeatherMapCondition.DRY }

        assertEquals(4.0, forecast.at(47.05, 11.06).millimetersPerHour, 1e-3)
        val between = forecast.at(47.05, 11.07)
        assertEquals(2.0, between.millimetersPerHour, 1e-3)
        assertEquals(WeatherMapKind.RAIN, between.kind)
        assertFalse(forecast.at(47.05, 11.08).isWet)
        // Nearest to the dry point, yet the shower's edge still reaches it.
        assertEquals(WeatherMapKind.RAIN, forecast.at(47.05, 11.075).kind)
    }

    @Test
    fun `outside its area or time the weather is unknown rather than dry`() {
        val forecast = testForecast { _, _, _ -> WeatherMapCondition.DRY }

        assertEquals(WeatherMapCondition.DRY, forecast.conditionAt(GeoPoint(47.05, 11.05), TEST_START_SECONDS))
        assertNull(forecast.conditionAt(GeoPoint(46.9, 11.05), TEST_START_SECONDS))
        assertNull(forecast.conditionAt(GeoPoint(47.05, 11.05), TEST_START_SECONDS - 1))
    }

    @Test
    fun `reaching and covering a time range`() {
        val forecast = testForecast(frames = 4) { _, _, _ -> WeatherMapCondition.DRY }
        val inside = WeatherMapArea(47.02, 11.02, 47.04, 11.04)
        val end = TEST_START_SECONDS + 3_600

        assertTrue(forecast.covers(TEST_START_SECONDS, end))
        assertFalse(forecast.covers(TEST_START_SECONDS, end + 1))
        assertTrue(forecast.reaches(inside, end - 1, end + 7_200))
        assertFalse(forecast.reaches(inside, end, end + 7_200))
        assertFalse(forecast.reaches(inside.copy(south = 46.0), TEST_START_SECONDS, end))
    }

    @Test
    fun `the kind comes from the weather code, then from the share of snow`() {
        assertNull(weatherMapKind(0.0, 0.0, 3))
        assertEquals(WeatherMapKind.RAIN, weatherMapKind(0.4, 0.0, 61))
        assertEquals(WeatherMapKind.SNOW, weatherMapKind(0.4, 0.0, 73))
        assertEquals(WeatherMapKind.SNOW, weatherMapKind(0.4, 0.28, null))
        assertEquals(WeatherMapKind.RAIN, weatherMapKind(0.4, 0.1, null))
        assertEquals(WeatherMapKind.STORM, weatherMapKind(0.0, null, 95))
        assertEquals(WeatherMapKind.STORM, weatherMapKind(3.0, 0.5, 96))
    }

    private fun WeatherMapForecast.at(
        latitude: Double,
        longitude: Double,
    ): WeatherMapCondition = requireNotNull(conditionAt(GeoPoint(latitude, longitude), TEST_START_SECONDS))
}
