package com.glancemap.glancemapcompanionapp.map.weather

import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OpenMeteoWeatherMapProviderTest {
    private val grid = WeatherMapGrid(47.0, 11.0, 0.02, 0.03, 2, 2)

    @Test
    fun `the request asks every point for the steps that describe the time range`() {
        // 2026-12-24 13:05 to 14:50 UTC.
        val request = WeatherMapRequest(grid.area, 1_798_117_500L, 1_798_123_800L, WEATHER_MAP_QUARTER_SECONDS)

        val url = weatherMapForecastUrl(request, grid, null)

        assertEquals("47.000,47.000,47.020,47.020", url.queryParameter("latitude"))
        assertEquals("11.000,11.030,11.000,11.030", url.queryParameter("longitude"))
        assertEquals("precipitation,snowfall,weather_code", url.queryParameter("minutely_15"))
        assertEquals("2026-12-24T13:15", url.queryParameter("start_minutely_15"))
        assertEquals("2026-12-24T15:00", url.queryParameter("end_minutely_15"))
        assertNull(url.queryParameter("models"))
    }

    @Test
    fun `a time further ahead is asked for by the hour, with the chosen model`() {
        val request = WeatherMapRequest(grid.area, 1_798_117_500L, 1_798_123_800L, WEATHER_MAP_HOUR_SECONDS)

        val url = weatherMapForecastUrl(request, grid, "dwd_icon_seamless")

        assertEquals("precipitation,snowfall,weather_code", url.queryParameter("hourly"))
        assertEquals("2026-12-24T14:00", url.queryParameter("start_hour"))
        assertEquals("2026-12-24T15:00", url.queryParameter("end_hour"))
        assertEquals("dwd_icon_seamless,best_match", url.queryParameter("models"))
    }

    @Test
    fun `quarter-hour amounts become hourly rates and keep the order of the places`() {
        val forecast = parse(listOf("[0.0,0.5]", "[1.0,0.0]", "[0.0,0.0]", "[0.0,0.0]"))

        assertEquals(2, forecast.frameCount)
        assertEquals(0L, forecast.startEpochSeconds)
        assertEquals(2f, forecast.rate(1, 0), 0f)
        assertEquals(4f, forecast.rate(0, 1), 0f)
        assertEquals(WeatherMapKind.RAIN, forecast.kind(0, 1))
        assertNull(forecast.kind(0, 0))
    }

    @Test
    fun `the forecast stops where a place has no value`() {
        val forecast = parse(listOf("[0.0,0.5]", "[1.0,null]", "[0.0,0.0]", "[0.0,0.0]"))

        assertEquals(1, forecast.frameCount)
    }

    @Test
    fun `a storm without rain is still drawn`() {
        val forecast = parse(List(4) { "[0.0,0.0]" }, code = 95)

        assertEquals(WeatherMapKind.STORM, forecast.kind(0, 0))
        assertEquals(WeatherMapKind.STORM, forecast.conditionAtCell(0, 0.0, 0.0).kind)
    }

    @Test(expected = JsonParseException::class)
    fun `a reply with a place missing is refused`() {
        parse(List(3) { "[0.0,0.0]" })
    }

    @Test(expected = JsonParseException::class)
    fun `a reply without any value is refused`() {
        parse(List(4) { "[null,null]" })
    }

    @Test
    fun `the chosen model's gaps are filled by Automatic`() {
        val place =
            """{"minutely_15":{"time":[900,1800],"precipitation_dwd":[1.0,null],"precipitation_best_match":[9.0,0.5],
            "snowfall_dwd":[0.0,0.0],"snowfall_best_match":[0.0,0.0],
            "weather_code_dwd":[61,61],"weather_code_best_match":[61,61]}}"""
        val forecast =
            OpenMeteoWeatherMapParser.parse(
                JsonParser.parseString("[$place,$place,$place,$place]"),
                grid,
                WEATHER_MAP_QUARTER_SECONDS,
                5L,
                "dwd",
            )

        assertEquals(4f, forecast.rate(0, 0), 0f)
        assertEquals(2f, forecast.rate(1, 0), 0f)
        assertEquals("dwd", forecast.model)
    }

    private fun parse(
        precipitation: List<String>,
        code: Int = 61,
    ): WeatherMapForecast =
        OpenMeteoWeatherMapParser.parse(
            JsonParser.parseString(
                precipitation.joinToString(",", "[", "]") {
                    """{"minutely_15":{"time":[900,1800],"precipitation":$it,"snowfall":[0.0,0.0],
                    "weather_code":[$code,$code]}}"""
                },
            ),
            grid,
            WEATHER_MAP_QUARTER_SECONDS,
            5L,
            null,
        )
}
