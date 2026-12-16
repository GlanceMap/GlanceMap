package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherDailyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhoneHikeWeatherAlertsTest {
    private val zone = ZoneId.of("UTC")
    private val departure = Instant.parse("2026-10-15T08:00:00Z")

    @Test
    fun summaryFlagsFirstWetStretchStrongestGustColdestFeelsLikeAndLateFinish() {
        val hours =
            listOf(
                hour("08:00", code = 0),
                hour("09:00", code = 61, feelsLike = -2.0),
                hour("10:00", code = 95, gust = 60.0),
                hour("11:00", code = 0),
                hour("12:00", code = 61),
            )
        val summary = requireNotNull(summary(hours, sunset = "2026-10-15T10:30"))

        // Codes and gusts describe the hour before their stamp: 09:00 is 08:00–09:00, so the wet stretch starts at
        // the 08:00 departure and ends before the dry 10:00–11:00 hour.
        val wet = summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.Wet>().single()
        assertEquals(PhoneHikeCondition.STORM, wet.condition)
        assertTrue(wet.start in utc("08:00")..utc("08:30"))
        assertTrue(wet.end in utc("09:30")..utc("10:00"))
        assertEquals(
            PhoneHikeWeatherAlert.Storms(utc("09:00"), utc("10:00"), likely = true),
            summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.Storms>().single(),
        )
        val gusts = summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.Gusts>().single()
        val cold = summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.Cold>().single()
        assertEquals(60.0, gusts.kilometersPerHour, 0.0)
        assertEquals(-2.0, cold.feelsLikeCelsius, 0.0)
        val sunset = Instant.parse("2026-10-15T10:30:00Z")
        assertEquals(sunset, summary.sunset)
        assertEquals(PhoneHikeWeatherAlert.AfterSunset(sunset), summary.alerts.last())
    }

    @Test
    fun calmForecastJustBelowThresholdsHasNoAlertsButKeepsSunset() {
        val hours = (8..13).map { hour("%02d:00".format(it), code = 2, gust = 49.0, feelsLike = 1.0) }
        val summary = requireNotNull(summary(hours, sunset = "2026-10-15T18:00"))

        assertEquals(emptyList<PhoneHikeWeatherAlert>(), summary.alerts)
        assertEquals(Instant.parse("2026-10-15T18:00:00Z"), summary.sunset)
    }

    @Test
    fun summaryNeedsADeparture() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id)
        val lookup = PhoneHikeForecastLookup(model, plan, emptyList())
        assertNull(phoneHikeWeatherSummary(PhoneHikeTimeline(model, plan), lookup, null, zone))
    }

    @Test
    fun summaryEstimatesSunsetWithoutWeather() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id)
        val summary =
            requireNotNull(
                phoneHikeWeatherSummary(
                    PhoneHikeTimeline(model, plan),
                    PhoneHikeForecastLookup(model, plan, emptyList()),
                    departure,
                    zone,
                ),
            )
        assertTrue(summary.estimatedSunTimes)
        assertTrue(summary.sunset != null)
        assertTrue(summary.alerts.none { it is PhoneHikeWeatherAlert.Wet })
    }

    private fun utc(time: String): Instant = Instant.parse("2026-10-15T$time:00Z")

    private fun summary(
        hours: List<WeatherHourlyOutlook>,
        sunset: String,
    ): PhoneHikeWeatherSummary? {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(checkpoint(0, 0.0, 180)))
        val forecast =
            WeatherForecast(
                WeatherForecastLocation(46.0, 11.0, null, "Route"),
                0L,
                WeatherCurrentConditions(null, null, null, null, null),
                null,
                hourly = hours,
                daily = listOf(WeatherDailyOutlook("2026-10-15", null, null, null, null, null, null, null, sunset)),
                timeZoneId = "UTC",
            )
        val samples =
            phoneHikeWeatherPositions(model, plan).map {
                PhoneHikeWeatherSample(it.segmentIndex, it.fraction, forecast, false)
            }
        return phoneHikeWeatherSummary(
            PhoneHikeTimeline(model, plan),
            PhoneHikeForecastLookup(model, plan, samples),
            departure,
            zone,
        )
    }

    private fun hour(
        time: String,
        code: Int,
        gust: Double = 10.0,
        feelsLike: Double = 8.0,
    ) = WeatherHourlyOutlook(
        precipitationProbabilityPercent = null,
        precipitationMillimeters = null,
        weatherCode = code,
        windSpeedKilometersPerHour = null,
        windGustKilometersPerHour = gust,
        visibilityMeters = null,
        freezingLevelHeightMeters = null,
        timeIso8601 = "2026-10-15T$time",
        temperatureCelsius = 10.0,
        apparentTemperatureCelsius = feelsLike,
    )
}
