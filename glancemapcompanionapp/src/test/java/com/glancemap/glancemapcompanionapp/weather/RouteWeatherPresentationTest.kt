package com.glancemap.glancemapcompanionapp.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class RouteWeatherPresentationTest {
    private val now = LocalDateTime.parse("2026-10-17T13:25")

    @Test
    fun `current rain is matched to the actual hour rather than the second midnight entry`() {
        val early = hour("2026-10-17T01:00", rain = 5.0)
        val afternoon = hour("2026-10-17T13:00", rain = 70.0)
        val forecast = forecast(listOf(early, afternoon)).copy(nextHour = early)
        val selected = forecast.weatherSelection(null, now)
        assertEquals(70.0, selected.rainChance)
        assertSame(forecast.current, selected.current)
        assertEquals(12.0, selected.temperature)
        assertEquals(10.0, selected.wind)
        assertEquals(20.0, selected.gusts)
        assertEquals(2500.0, selected.freezingLevel)
    }

    @Test
    fun `hourly strip looks ahead past midnight in order and rejects invalid times`() {
        val hours =
            listOf(
                hour("2026-10-17T15:00"),
                hour("invalid"),
                hour("2026-10-17T12:00"),
                hour("2026-10-18T08:00"),
                hour("2026-10-17T13:00"),
                hour("2026-10-17T14:00"),
            )
        assertEquals(
            listOf("2026-10-17T14:00", "2026-10-17T15:00", "2026-10-18T08:00"),
            forecast(hours).weatherHoursAhead(now).map { it.timeIso8601 },
        )
        assertEquals(
            listOf("2026-10-17T14:00"),
            forecast(hours).weatherHoursAhead(now, count = 1).map { it.timeIso8601 },
        )
    }

    @Test
    fun `forecast timezone sets the local calendar day independently of the phone`() {
        val forecast = forecast(emptyList()).copy(timeZoneId = "Pacific/Auckland")
        val local = forecast.localWeatherTime(Instant.parse("2026-10-17T18:30:00Z").toEpochMilli())
        assertEquals(LocalDateTime.parse("2026-10-18T07:30"), local)
        assertEquals(LocalDate.parse("2026-10-18"), local.toLocalDate())
    }

    @Test
    fun `choosing an hour selects only that hour's values`() {
        val hour = hour("2026-10-18T08:00", rain = 60.0)
        val selected = forecast(listOf(hour)).weatherSelection(hour.timeIso8601, now)
        assertNull(selected.current)
        assertSame(hour, selected.hour)
        assertEquals(8.0, selected.temperature)
        assertEquals(60.0, selected.rainChance)
        assertEquals(14.0, selected.wind)
        assertEquals(35.0, selected.gusts)
        assertEquals(2500.0, selected.freezingLevel)
        assertEquals(5000.0, selected.visibility)
    }

    @Test
    fun `missing hourly values remain absent rather than borrowing current values`() {
        val hour =
            hour("2026-10-18T08:00").copy(
                precipitationProbabilityPercent = null,
                windSpeedKilometersPerHour = null,
                windGustKilometersPerHour = null,
                weatherCode = null,
            )
        val selected = forecast(listOf(hour)).weatherSelection(hour.timeIso8601, now)
        assertNull(selected.rainChance)
        assertNull(selected.wind)
        assertNull(selected.gusts)
        assertNull(selected.code)
    }

    @Test
    fun `legacy cached forecast without hourly data does not invent hourly rain`() {
        val selected =
            forecast(emptyList())
                .copy(nextHour = hour("2026-10-17T01:00"))
                .weatherSelection(null, now)
        assertNull(selected.hour)
        assertNull(selected.rainChance)
        assertNull(selected.freezingLevel)
        assertEquals(12.0, selected.temperature)
    }

    @Test
    fun `day parts split a day into six-hour blocks with the night running into the next morning`() {
        val hours =
            listOf(
                hour("2026-10-18T05:00", rain = 90.0, temperature = -5.0, code = 95),
                hour("2026-10-18T06:00", rain = 5.0, temperature = 3.0, code = 1),
                hour("2026-10-18T11:00", rain = 30.0, temperature = 7.0, code = 61),
                hour("2026-10-18T12:00", rain = 40.0, temperature = 9.0, code = 3),
                hour("2026-10-19T00:00", rain = 0.0, temperature = 1.0, code = 0),
                hour("2026-10-19T05:00", rain = 15.0, temperature = -1.0, code = 71),
                hour("2026-10-19T06:00", rain = 99.0, temperature = 20.0, code = 99),
            )
        val parts = forecast(hours).weatherDayParts(LocalDate.parse("2026-10-18"))
        assertEquals(
            listOf(WeatherDayPartKind.MORNING, WeatherDayPartKind.AFTERNOON, WeatherDayPartKind.NIGHT),
            parts.map { it.kind },
        )
        val morning = parts.first()
        assertEquals(61, morning.weatherCode)
        assertEquals(3.0, morning.minimumTemperatureCelsius)
        assertEquals(7.0, morning.maximumTemperatureCelsius)
        assertEquals(30.0, morning.rainChancePercent)
        val night = parts.last()
        assertEquals(71, night.weatherCode)
        assertEquals(-1.0, night.minimumTemperatureCelsius)
        assertEquals(1.0, night.maximumTemperatureCelsius)
        assertEquals(15.0, night.rainChancePercent)
    }

    @Test
    fun `day parts are empty without hourly data and ignore missing values`() {
        assertEquals(emptyList<WeatherDayPart>(), forecast(emptyList()).weatherDayParts(LocalDate.parse("2026-10-18")))
        val part =
            forecast(
                listOf(
                    hour("2026-10-18T13:00").copy(
                        temperatureCelsius = null,
                        precipitationProbabilityPercent = null,
                        weatherCode = null,
                    ),
                ),
            ).weatherDayParts(LocalDate.parse("2026-10-18")).single()
        assertNull(part.weatherCode)
        assertNull(part.minimumTemperatureCelsius)
        assertNull(part.rainChancePercent)
    }

    @Test
    fun `only notable rain and low visibility are called out`() {
        assertFalse(isNotableRainChance(null))
        assertFalse(isNotableRainChance(9.0))
        assertTrue(isNotableRainChance(10.0))
        assertFalse(isNotableRainChance(Double.NaN))
        assertFalse(isLowWeatherVisibility(null))
        assertFalse(isLowWeatherVisibility(5000.0))
        assertTrue(isLowWeatherVisibility(4999.0))
    }

    @Test
    fun `highlight requires known probabilities with a material increase`() {
        val hours =
            listOf(
                hour("2026-10-17T13:00", rain = 10.0),
                hour("2026-10-17T14:00", rain = 15.0),
                hour("2026-10-17T15:00", rain = 60.0),
            )
        assertSame(hours.last(), rainIncreaseHour(hours))
        assertNull(rainIncreaseHour(hours.take(2)))
        assertNull(rainIncreaseHour(listOf(hours.last())))
        assertNull(rainIncreaseHour(hours.map { it.copy(precipitationProbabilityPercent = null) }))
    }

    private fun forecast(hours: List<WeatherHourlyOutlook>) =
        WeatherForecast(
            location = WeatherForecastLocation(45.0, 6.0, 1500.0, "Route start"),
            fetchedAtEpochMillis = Instant.parse("2026-10-17T13:25:00Z").toEpochMilli(),
            current = WeatherCurrentConditions(12.0, 10.0, 2, 10.0, 20.0),
            nextHour = null,
            hourly = hours,
            daily =
                listOf(
                    WeatherDailyOutlook(
                        "2026-10-18",
                        61,
                        4.0,
                        14.0,
                        80.0,
                        5.0,
                        50.0,
                        "2026-10-18T07:30",
                        "2026-10-18T18:30",
                    ),
                ),
            timeZoneId = "UTC",
        )

    private fun hour(
        time: String,
        rain: Double = 20.0,
        temperature: Double = 8.0,
        code: Int = 61,
    ) = WeatherHourlyOutlook(
        precipitationProbabilityPercent = rain,
        precipitationMillimeters = 1.5,
        weatherCode = code,
        windSpeedKilometersPerHour = 14.0,
        windGustKilometersPerHour = 35.0,
        visibilityMeters = 5000.0,
        freezingLevelHeightMeters = 2500.0,
        timeIso8601 = time,
        temperatureCelsius = temperature,
        apparentTemperatureCelsius = 5.0,
    )
}
