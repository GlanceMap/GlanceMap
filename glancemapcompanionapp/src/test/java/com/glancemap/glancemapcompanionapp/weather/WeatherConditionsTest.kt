package com.glancemap.glancemapcompanionapp.weather

import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WeatherConditionsTest {
    private val now = LocalDateTime.parse("2026-11-27T09:48")

    @Test
    fun `storm risk follows CAPE bands and a thunderstorm code is always high`() {
        assertNull(weatherStormRisk(null, 3))
        assertEquals(WeatherLevel.LOW, weatherStormRisk(299.0, 3))
        assertEquals(WeatherLevel.MEDIUM, weatherStormRisk(300.0, 3))
        assertEquals(WeatherLevel.HIGH, weatherStormRisk(1_000.0, 3))
        assertEquals(WeatherLevel.HIGH, weatherStormRisk(null, 95))
        assertNull(weatherStormRisk(Double.NaN, 3))
    }

    @Test
    fun `day part condition word names drizzle apart from snow and covers every iconed code`() {
        listOf(51, 53, 55, 56, 57).forEach {
            assertEquals(R.string.route_weather_part_drizzle, weatherPartConditionRes(it))
        }
        listOf(71, 73, 75, 77, 85, 86).forEach {
            assertEquals(R.string.route_weather_part_snow, weatherPartConditionRes(it))
        }
        assertEquals(R.string.route_weather_part_rain, weatherPartConditionRes(61))
        assertEquals(R.string.route_weather_part_showers, weatherPartConditionRes(80))
        assertEquals(R.string.route_weather_part_some_cloud, weatherPartConditionRes(2))
        assertEquals(R.string.route_weather_part_storm, weatherPartConditionRes(99))
        assertNull(weatherPartConditionRes(42))
    }

    @Test
    fun `uv and visibility use fixed bands`() {
        assertEquals(WeatherUvLevel.LOW, weatherUvLevel(2.4))
        assertEquals(WeatherUvLevel.MODERATE, weatherUvLevel(2.5))
        assertEquals(WeatherUvLevel.HIGH, weatherUvLevel(6.0))
        assertEquals(WeatherUvLevel.VERY_HIGH, weatherUvLevel(8.0))
        assertEquals(WeatherUvLevel.EXTREME, weatherUvLevel(11.0))
        assertNull(weatherUvLevel(null))
        assertEquals(WeatherVisibilityLevel.POOR, weatherVisibilityLevel(999.0))
        assertEquals(WeatherVisibilityLevel.MODERATE, weatherVisibilityLevel(4_999.0))
        assertEquals(WeatherVisibilityLevel.GOOD, weatherVisibilityLevel(5_000.0))
    }

    @Test
    fun `compass point rounds to the nearest of eight sectors`() {
        assertEquals(WeatherCompassPoint.N, weatherCompassPoint(359.0))
        assertEquals(WeatherCompassPoint.N, weatherCompassPoint(22.4))
        assertEquals(WeatherCompassPoint.NE, weatherCompassPoint(22.5))
        assertEquals(WeatherCompassPoint.SE, weatherCompassPoint(135.0))
        assertEquals(WeatherCompassPoint.NW, weatherCompassPoint(-45.0))
        assertNull(weatherCompassPoint(null))
    }

    @Test
    fun `higher level is shown only clearly above the forecast point`() {
        val hour = hour("2026-11-27T10:00").copy(upper = WeatherUpperAirOutlook(3_004.0, -6.0, 35.0, 315.0))
        assertSame(hour.upper, hour.upperAboveOrNull(2_400.0))
        assertNull(hour.upperAboveOrNull(2_800.0))
        assertSame(hour.upper, hour.upperAboveOrNull(null))
        assertNull(hour.copy(upper = WeatherUpperAirOutlook(null, -6.0, 35.0, 315.0)).upperAboveOrNull(0.0))
    }

    @Test
    fun `place elevation prefers the GPX height over the provider terrain`() {
        assertEquals(1_500.0, forecast(emptyList()).placeElevationMeters())
        val point = forecast(emptyList()).copy(location = WeatherForecastLocation(45.0, 6.0, null, "Lake"))
        assertNull(point.placeElevationMeters())
        assertEquals(2_390.0, point.copy(modelElevationMeters = 2_390.0).placeElevationMeters())
    }

    @Test
    fun `warnings report the first wet stretch, strongest gust, coldest feel and storm start`() {
        val hours =
            listOf(
                hour("2026-11-27T09:00", rain = 18.0, code = 3, mm = 0.0),
                hour("2026-11-27T10:00", rain = 50.0, code = 3, mm = 0.4),
                hour("2026-11-27T11:00", rain = 68.0, code = 61, mm = 1.6, feels = -2.0),
                hour("2026-11-27T12:00", rain = 20.0, code = 3, mm = 0.0, gust = 55.0),
                hour("2026-11-27T13:00", rain = 70.0, code = 61, mm = 3.0, cape = 450.0),
            )
        val warnings = forecast(hours).weatherWarnings(now)
        val wet = warnings.filterIsInstance<WeatherWarning.Wet>().single()
        assertFalse(wet.snow)
        assertEquals("2026-11-27T10:00", wet.from)
        assertEquals(LocalDateTime.parse("2026-11-27T12:00"), wet.until)
        assertEquals(68.0, wet.maxChancePercent)
        assertEquals(2.0, wet.millimeters, 0.001)
        assertEquals(
            WeatherWarning.Gusts(55.0, "2026-11-27T12:00"),
            warnings.filterIsInstance<WeatherWarning.Gusts>().single(),
        )
        assertEquals(
            WeatherWarning.Cold(-2.0, "2026-11-27T11:00"),
            warnings.filterIsInstance<WeatherWarning.Cold>().single(),
        )
        assertEquals(
            WeatherWarning.Storm(WeatherLevel.MEDIUM, "2026-11-27T13:00"),
            warnings.filterIsInstance<WeatherWarning.Storm>().single(),
        )
    }

    @Test
    fun `calm hours and hours beyond the warning window give no warnings`() {
        val calm = (0 until 24).map { hour("2026-11-27T%02d:00".format(it), rain = 5.0, code = 1, mm = 0.0) }
        assertTrue(forecast(calm).weatherWarnings(now).isEmpty())
        val late = calm + hour("2026-11-27T22:00", rain = 90.0, code = 95, gust = 80.0)
        assertTrue(forecast(late.sortedBy { it.timeIso8601 }).weatherWarnings(now).isEmpty())
    }

    @Test
    fun `snow codes make the wet warning a snow warning`() {
        val hours = listOf(hour("2026-11-27T10:00", rain = 40.0, code = 73, mm = 0.8))
        assertTrue(
            forecast(hours)
                .weatherWarnings(now)
                .filterIsInstance<WeatherWarning.Wet>()
                .single()
                .snow,
        )
    }

    @Test
    fun `day notes put storm before snow before rain and add strong gusts`() {
        val hours = listOf(hour("2026-11-28T15:00", cape = 1_200.0))
        val forecast = forecast(hours)
        val stormDay = daily("2026-11-28", rain = 5.0, snow = 8.0, gust = 30.0)
        assertEquals(WeatherDayNote(true, null, null, null), forecast.dayNote(stormDay))
        val snowDay = daily("2026-11-29", rain = 5.0, snow = 8.0, gust = 55.0)
        assertEquals(WeatherDayNote(false, 8.0, null, 55.0), forecast.dayNote(snowDay))
        val rainDay = daily("2026-11-29", rain = 5.0, snow = 0.4, gust = 39.0)
        assertEquals(WeatherDayNote(false, null, 5.0, null), forecast.dayNote(rainDay))
        assertTrue(forecast.dayNote(daily("2026-11-29", rain = 0.5, snow = 0.0, gust = 10.0)).isDry)
    }

    @Test
    fun `uv peak and daylight left come from the forecast day`() {
        val hours = listOf(hour("2026-11-27T11:00", uv = 2.0), hour("2026-11-27T13:00", uv = 3.1))
        val forecast = forecast(hours).copy(daily = listOf(daily("2026-11-27", sunrise = "07:58", sunset = "17:22")))
        assertEquals(WeatherUvPeak(3.1, "2026-11-27T13:00"), forecast.uvPeak(LocalDate.parse("2026-11-27")))
        assertNull(forecast.uvPeak(LocalDate.parse("2026-11-28")))
        assertEquals(454L, forecast.daylight(now)?.minutesLeft)
        assertNull(forecast.daylight(LocalDateTime.parse("2026-11-27T18:00"))?.minutesLeft)
        assertNull(forecast.daylight(LocalDateTime.parse("2026-11-27T06:00"))?.minutesLeft)
        assertNull(forecast.daylight(LocalDateTime.parse("2026-11-30T12:00")))
    }

    private fun forecast(hours: List<WeatherHourlyOutlook>) =
        WeatherForecast(
            location = WeatherForecastLocation(45.0, 6.0, 1_500.0, "Route start"),
            fetchedAtEpochMillis = 0L,
            current = WeatherCurrentConditions(6.0, 2.0, 3, 11.0, 22.0, 135.0),
            nextHour = null,
            hourly = hours,
            daily = emptyList(),
            timeZoneId = "UTC",
        )

    @Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
    private fun daily(
        date: String,
        rain: Double = 0.0,
        snow: Double = 0.0,
        gust: Double = 20.0,
        sunrise: String = "07:30",
        sunset: String = "17:30",
    ) = WeatherDailyOutlook(
        date,
        3,
        2.0,
        8.0,
        40.0,
        rain,
        gust,
        "${date}T$sunrise",
        "${date}T$sunset",
        snowfallCentimeters = snow,
    )

    @Suppress("LongParameterList")
    private fun hour(
        time: String,
        rain: Double = 20.0,
        code: Int = 3,
        mm: Double = 0.0,
        gust: Double = 30.0,
        feels: Double = 4.0,
        cape: Double = 0.0,
        uv: Double = 0.0,
    ) = WeatherHourlyOutlook(
        precipitationProbabilityPercent = rain,
        precipitationMillimeters = mm,
        weatherCode = code,
        windSpeedKilometersPerHour = 12.0,
        windGustKilometersPerHour = gust,
        visibilityMeters = 20_000.0,
        freezingLevelHeightMeters = 2_350.0,
        timeIso8601 = time,
        temperatureCelsius = 6.0,
        apparentTemperatureCelsius = feels,
        capeJoulesPerKilogram = cape,
        uvIndex = uv,
    )
}
