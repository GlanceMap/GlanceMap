package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCondition
import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherDailyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class MissionDayWeatherSummaryTest {
    @Test
    fun `nothing to show before a forecast is loaded`() {
        assertNull(missionDayWeatherSummary(null))
        assertNull(missionDayWeatherSummary(MissionDayWeatherUiState(isLoading = true)))
    }

    @Test
    fun `folds the planned-time outlooks into range, rain, gusts and the worst sky`() {
        val summary =
            missionDayWeatherSummary(
                weather(
                    sample(hour("08:00", 4.0, gust = 20.0, code = 1).withRain(10.0), fetched = 2_000L),
                    sample(hour("10:00", 9.0, gust = 30.0, code = 3).withRain(5.0), fetched = 1_000L),
                ),
            )!!

        assertEquals(4.0, summary.minimumCelsius!!, 0.0)
        assertEquals(9.0, summary.maximumCelsius!!, 0.0)
        assertEquals(10.0, summary.rainPercent!!, 0.0)
        assertEquals(30.0, summary.gustKilometersPerHour!!, 0.0)
        assertEquals(PhoneHikeCondition.CLOUDY, summary.condition)
        assertEquals(1_000L, summary.fetchedAtEpochMillis)
        assertNull(summary.warning)
    }

    @Test
    fun `wet weather is the warning, with the time it starts`() {
        val summary =
            missionDayWeatherSummary(
                weather(
                    sample(hour("13:00", celsius = 8.0, code = 61, gust = 60.0, feels = -2.0)),
                    sample(hour("08:00", celsius = 4.0, code = 1)),
                ),
            )!!

        assertEquals(MissionDayWeatherWarning.Wet(PhoneHikeCondition.RAIN, LocalTime.of(13, 0)), summary.warning)
    }

    @Test
    fun `strong gusts come before cold, and cold warns at freezing feels-like`() {
        val gusty = missionDayWeatherSummary(weather(sample(hour("08:00", gust = 55.0, feels = -3.0))))!!
        val cold = missionDayWeatherSummary(weather(sample(hour("08:00", gust = 20.0, feels = 0.0))))!!

        assertEquals(MissionDayWeatherWarning.Gusts(55.0), gusty.warning)
        assertEquals(MissionDayWeatherWarning.Cold(0.0), cold.warning)
    }

    @Test
    fun `a day without planned times uses its daily outlook and warns about nothing`() {
        val daily =
            WeatherDailyOutlook(
                date = "2026-12-08",
                weatherCode = 61,
                minimumTemperatureCelsius = -1.0,
                maximumTemperatureCelsius = 6.0,
                precipitationProbabilityPercent = 70.0,
                precipitationMillimeters = 3.0,
                windGustKilometersPerHour = 80.0,
                sunriseIso8601 = null,
                sunsetIso8601 = null,
            )
        val summary = missionDayWeatherSummary(weather(sample(null, daily = daily, stale = true)))!!

        assertEquals(-1.0, summary.minimumCelsius!!, 0.0)
        assertEquals(6.0, summary.maximumCelsius!!, 0.0)
        assertEquals(70.0, summary.rainPercent!!, 0.0)
        assertEquals(PhoneHikeCondition.RAIN, summary.condition)
        assertNull(summary.warning)
        assertTrue(summary.stale)
    }

    private fun weather(vararg all: MissionDayWeatherSampleUi) = MissionDayWeatherUiState(samples = all.toList())

    private fun sample(
        outlook: WeatherHourlyOutlook?,
        fetched: Long = 1_000L,
        daily: WeatherDailyOutlook? = null,
        stale: Boolean = false,
    ) = MissionDayWeatherSampleUi(
        target =
            MissionDayWeatherSampleTarget(
                MissionDayWeatherSamplePosition.START,
                distanceFromDayStartMeters = 0.0,
                plannedOffsetSeconds = 0L,
                location = LOCATION,
            ),
        forecast =
            WeatherForecast(
                location = LOCATION,
                fetchedAtEpochMillis = fetched,
                current = WeatherCurrentConditions(null, null, null, null, null),
                nextHour = null,
            ),
        dailyOutlook = daily,
        scheduledOutlook = outlook,
        isStale = stale,
    )

    private fun hour(
        time: String,
        celsius: Double? = null,
        gust: Double? = null,
        code: Int? = null,
        feels: Double? = null,
    ) = WeatherHourlyOutlook(
        precipitationProbabilityPercent = null,
        precipitationMillimeters = null,
        weatherCode = code,
        windSpeedKilometersPerHour = null,
        windGustKilometersPerHour = gust,
        visibilityMeters = null,
        freezingLevelHeightMeters = null,
        timeIso8601 = "2026-12-08T$time",
        temperatureCelsius = celsius,
        apparentTemperatureCelsius = feels,
    )

    private fun WeatherHourlyOutlook.withRain(percent: Double) = copy(precipitationProbabilityPercent = percent)

    private companion object {
        val LOCATION = WeatherForecastLocation(46.0, 11.0, null, "Day 1 start")
    }
}
