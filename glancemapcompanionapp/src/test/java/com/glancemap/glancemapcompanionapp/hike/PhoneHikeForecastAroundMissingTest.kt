package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

/** Regression: a missing start or finish forecast must not take away the zoom out past the walk. */
class PhoneHikeForecastAroundMissingTest {
    private val zone = ZoneOffset.UTC
    private val model = PhoneHikeRouteModel(hikeRoute())
    private val plan = PhoneHikePlan(model.route.id)
    private val timeline = PhoneHikeTimeline(model, plan)
    private val departure = Instant.parse("2026-11-14T10:00:00Z")

    @Test
    fun theNearestLoadedForecastStandsInForAFailedStartOrFinish() {
        val positions = phoneHikeWeatherPositions(model, plan)
        val middleOnly = positions.filter { it.distanceMeters > 0.0 && it.distanceMeters < model.totalDistanceMeters }
        val samples = middleOnly.map { PhoneHikeWeatherSample(it.segmentIndex, it.fraction, forecast(), false) }
        val lookup = PhoneHikeForecastLookup(model, plan, samples)
        val inputs =
            PhoneHikeGraphInputs(model, plan, timeline, 0.0, null, departure, zone, true, emptyList(), lookup = lookup)

        val around = assertNotNull(phoneHikeForecastAround(inputs, lookup, departure))

        assertTrue(around.axis.start < 0.0)
        assertTrue(around.axis.endInclusive > timeline.totalSeconds)
    }

    private fun assertNotNull(value: PhoneHikeForecastAround?): PhoneHikeForecastAround {
        assertNotNull("forecast around the walk", value)
        return value!!
    }

    private fun forecast(): WeatherForecast {
        val hours =
            listOf("2026-11-14", "2026-11-15").flatMap { date ->
                (0..23).map { hour ->
                    WeatherHourlyOutlook(
                        precipitationProbabilityPercent = 0.0,
                        precipitationMillimeters = 0.0,
                        weatherCode = 0,
                        windSpeedKilometersPerHour = 5.0,
                        windGustKilometersPerHour = 10.0,
                        visibilityMeters = null,
                        freezingLevelHeightMeters = null,
                        timeIso8601 = "%sT%02d:00".format(date, hour),
                        temperatureCelsius = 10.0,
                        apparentTemperatureCelsius = 9.0,
                    )
                }
            }
        return WeatherForecast(
            WeatherForecastLocation(46.0, 11.0, null, "Route"),
            0L,
            WeatherCurrentConditions(null, null, null, null, null),
            null,
            hourly = hours,
            timeZoneId = "UTC",
        )
    }
}
