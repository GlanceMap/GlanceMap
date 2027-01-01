package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherDailyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhoneHikeWeatherSeriesTest {
    private val zone = ZoneId.of("UTC")
    private val departure = Instant.parse("2026-10-15T08:00:00Z")

    @Test
    fun chartCarriesTemperatureRainFreezingLevelAndNightAfterSunset() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(checkpoint(0, 0.0, 180)))
        val timeline = PhoneHikeTimeline(model, plan)
        val lookup = PhoneHikeForecastLookup(model, plan, samples(model, plan, sunset = "2026-10-15T09:30"))

        val chart = phoneHikeWeatherChart(phoneHikeWeatherSteps(timeline, lookup, departure, zone), departure, zone)

        assertTrue(chart.hasRain && chart.hasFreezingLevel)
        assertEquals(0.4, chart.points.first().precipitationMillimeters!!, 0.0)
        assertEquals(1_800.0, chart.points.first().freezingLevelMeters!!, 0.0)
        val night = chart.darkness.single()
        assertTrue(night.start in 5_400.0..6_000.0)
        assertEquals(timeline.totalSeconds, night.endInclusive, 0.001)
    }

    @Test
    fun noSunTimesMeansNoNightShading() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id)
        val timeline = PhoneHikeTimeline(model, plan)
        val lookup = PhoneHikeForecastLookup(model, plan, samples(model, plan, sunset = null))

        val chart = phoneHikeWeatherChart(phoneHikeWeatherSteps(timeline, lookup, departure, zone), departure, zone)

        assertEquals(emptyList<ClosedFloatingPointRange<Double>>(), chart.darkness)
    }

    @Test
    fun routeStripLabelsStartCheckpointsAndFinishInRouteOrder() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val hut = checkpoint(1, .5).copy(name = "Hut")
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(hut))
        val lookup = PhoneHikeForecastLookup(model, plan, samples(model, plan, sunset = null))

        val stops = phoneHikeRouteWeatherStops(model, plan, lookup, departure, zone)

        assertEquals(PhoneHikeStopKind.START, stops.first().kind)
        assertEquals(PhoneHikeStopKind.FINISH, stops.last().kind)
        assertEquals("Hut", stops.single { it.kind == PhoneHikeStopKind.CHECKPOINT }.name)
        assertEquals(stops.sortedBy { it.meters }, stops)
        assertEquals(departure, stops.first().arrival)
        assertEquals(8.0, stops.first().outlook?.temperatureCelsius)

        val unplanned = phoneHikeRouteWeatherStops(model, plan, lookup, null, zone)
        assertNull(unplanned.first().arrival)
        assertFalse(unplanned.any { it.outlook != null })
    }

    @Test
    fun hourMarksSitOnWholeHoursAreThinnedAndTurnToNightAfterSunset() {
        val model = PhoneHikeRouteModel(hikeRoute())
        val plan = PhoneHikePlan(model.route.id, checkpoints = listOf(checkpoint(0, 0.0, 180)))
        val timeline = PhoneHikeTimeline(model, plan)
        val lookup = PhoneHikeForecastLookup(model, plan, samples(model, plan, sunset = "2026-10-15T09:30"))
        val start = Instant.parse("2026-10-15T07:40:00Z")

        val marks = phoneHikeHourMarks(timeline, lookup, start, zone)

        assertEquals(Instant.parse("2026-10-15T08:00:00Z"), marks.first().instant)
        assertEquals(1_200.0, marks.first().seconds, 0.0)
        assertTrue(marks.all { it.instant.epochSecond % 3_600 == 0L })
        assertEquals(PhoneHikeSymbol.RAIN, marks.first().symbol)
        assertEquals(8.0, marks.first().temperatureCelsius)
        assertFalse(marks.first().night)
        assertTrue(marks.last().night)
        assertEquals(2, phoneHikeHourMarks(timeline, lookup, start, zone, maxMarks = 2).size)
    }

    @Test
    fun symbolsSeparateSunPartlyCloudyCloudAndFog() {
        assertEquals(PhoneHikeSymbol.CLEAR, phoneHikeSymbol(0))
        assertEquals(PhoneHikeSymbol.PARTLY_CLOUDY, phoneHikeSymbol(2))
        assertEquals(PhoneHikeSymbol.CLOUDY, phoneHikeSymbol(3))
        assertEquals(PhoneHikeSymbol.FOG, phoneHikeSymbol(45))
        assertEquals(PhoneHikeSymbol.SNOW, phoneHikeSymbol(73))
        assertEquals(PhoneHikeSymbol.STORM, phoneHikeSymbol(95))
        assertNull(phoneHikeSymbol(null))
    }

    private fun sunTimes(sunset: String?) =
        WeatherDailyOutlook(
            date = "2026-10-15",
            weatherCode = null,
            minimumTemperatureCelsius = null,
            maximumTemperatureCelsius = null,
            precipitationProbabilityPercent = null,
            precipitationMillimeters = null,
            windGustKilometersPerHour = null,
            sunriseIso8601 = sunset?.let { "2026-10-15T06:00" },
            sunsetIso8601 = sunset,
        )

    private fun samples(
        model: PhoneHikeRouteModel,
        plan: PhoneHikePlan,
        sunset: String?,
    ): List<PhoneHikeWeatherSample> {
        val hours =
            (6..13).map {
                WeatherHourlyOutlook(
                    precipitationProbabilityPercent = 40.0,
                    precipitationMillimeters = 0.4,
                    weatherCode = 61,
                    windSpeedKilometersPerHour = null,
                    windGustKilometersPerHour = null,
                    visibilityMeters = null,
                    freezingLevelHeightMeters = 1_800.0,
                    timeIso8601 = "2026-10-15T%02d:00".format(it),
                    temperatureCelsius = it.toDouble(),
                )
            }
        val forecast =
            WeatherForecast(
                WeatherForecastLocation(46.0, 11.0, null, "Route"),
                0L,
                WeatherCurrentConditions(null, null, null, null, null),
                null,
                hourly = hours,
                daily = listOf(sunTimes(sunset)),
                timeZoneId = "UTC",
            )
        return phoneHikeWeatherPositions(model, plan).map {
            PhoneHikeWeatherSample(it.segmentIndex, it.fraction, forecast, false)
        }
    }
}
