package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherUpperAirOutlook
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class PhoneHikeMountainWeatherTest {
    private val zone = ZoneId.of("UTC")
    private val departure = Instant.parse("2026-12-15T08:00:00Z")

    @Test
    fun theHighAndLowPointsAreSampledEvenWithManyCheckpoints() {
        val points =
            listOf(300.0, 1_900.0, 900.0, 700.0, 500.0, 600.0, 800.0, 1_000.0, 200.0, 400.0)
                .mapIndexed { index, elevation -> TrailPoint(GeoPoint(46.0, 11.0 + index * 0.01), elevation) }
        val model = PhoneHikeRouteModel(hikeRoute(points))
        val plan = PhoneHikePlan(model.route.id, checkpoints = (0..8).map { checkpoint(it, 0.5) })
        val positions = phoneHikeWeatherPositions(model, plan)
        assertEquals(8, positions.size)
        assertTrue(positions.any { it.elevationMeters == 1_900.0 })
        assertTrue(positions.any { it.elevationMeters == 200.0 })
        assertEquals(0.0, positions.first().distanceMeters, 0.0)
        assertEquals(model.totalDistanceMeters, positions.last().distanceMeters, 0.001)
    }

    @Test
    fun temperatureFollowsTheTrailHeightAndNothingElseDoes() {
        val hour = hour().copy(apparentTemperatureCelsius = 8.0, precipitationMillimeters = 1.0)
        val higher = hour.atTrailHeight(1_000.0, 2_000.0)
        assertEquals(3.5, higher.temperatureCelsius!!, 0.000_1)
        assertEquals(1.5, higher.apparentTemperatureCelsius!!, 0.000_1)
        assertEquals(1.0, higher.precipitationMillimeters!!, 0.0)
        assertEquals(hour.freezingLevelHeightMeters, higher.freezingLevelHeightMeters)
        assertEquals(hour, hour.atTrailHeight(null, 2_000.0))
        assertEquals(hour, hour.atTrailHeight(1_000.0, null))
    }

    @Test
    fun ridgeWindIsFlaggedOnlyWhereTheTrailNearsThe700HectopascalLevel() {
        val upper = WeatherUpperAirOutlook(3_000.0, -8.0, 65.0, 270.0)
        val high = summary(listOf(2_400.0, 2_600.0, 2_500.0)) { it.copy(upper = upper) }
        val ridge = high.alerts.filterIsInstance<PhoneHikeWeatherAlert.RidgeWind>().single()
        assertEquals(65.0, ridge.kilometersPerHour, 0.0)
        val low = summary(listOf(400.0, 600.0, 500.0)) { it.copy(upper = upper) }
        assertTrue(low.alerts.none { it is PhoneHikeWeatherAlert.RidgeWind })
    }

    @Test
    fun stormEnergyGivesAWholeHourStormWindow() {
        val summary = summary(listOf(400.0, 600.0, 500.0)) { it.copy(capeJoulesPerKilogram = 500.0) }
        val storms = summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.Storms>().single()
        assertEquals(departure, storms.start)
        assertEquals(0L, storms.end.epochSecond % 3_600L)
        assertTrue(!storms.likely)
        val calm = summary(listOf(400.0, 600.0, 500.0)) { it.copy(capeJoulesPerKilogram = 100.0) }
        assertTrue(calm.alerts.none { it is PhoneHikeWeatherAlert.Storms })
    }

    @Test
    fun aWetStretchWithALowChanceReadsPossible() {
        val summary =
            summary(listOf(400.0, 600.0, 500.0)) { it.copy(weatherCode = 61, precipitationProbabilityPercent = 30.0) }
        val wet = summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.Wet>().single()
        assertEquals(30.0, wet.chancePercent!!, 0.0)
        assertTrue(!wet.isLikely())
        assertTrue(wet.copy(chancePercent = null).isLikely())
    }

    @Test
    fun theSummaryCountsWholeDaysAhead() {
        val summary = summary(listOf(400.0, 600.0, 500.0), now = departure.minusSeconds(3L * 86_400L + 60L)) { it }
        assertEquals(3L, summary.leadDays)
        val elevations = listOf(400.0, 600.0, 500.0)
        assertNull(phoneHikeWeatherSummary(timeline(elevations), lookup(elevations) { it }, null, zone))
    }

    private fun summary(
        elevations: List<Double>,
        now: Instant = departure,
        change: (WeatherHourlyOutlook) -> WeatherHourlyOutlook,
    ): PhoneHikeWeatherSummary {
        val lookup = lookup(elevations, change)
        return requireNotNull(phoneHikeWeatherSummary(timeline(elevations), lookup, departure, zone, now))
    }

    private fun model(elevations: List<Double>): PhoneHikeRouteModel {
        val points = elevations.mapIndexed { index, height -> TrailPoint(GeoPoint(46.0, 11.0 + index * 0.01), height) }
        return PhoneHikeRouteModel(hikeRoute(points))
    }

    private fun timeline(elevations: List<Double>): PhoneHikeTimeline {
        val model = model(elevations)
        return PhoneHikeTimeline(model, PhoneHikePlan(model.route.id))
    }

    private fun lookup(
        elevations: List<Double>,
        change: (WeatherHourlyOutlook) -> WeatherHourlyOutlook,
    ): PhoneHikeForecastLookup {
        val model = model(elevations)
        val plan = PhoneHikePlan(model.route.id)
        val hours = (6..14).map { change(hour().copy(timeIso8601 = "2026-12-15T%02d:00".format(it))) }
        val samples =
            phoneHikeWeatherPositions(model, plan).map {
                PhoneHikeWeatherSample(
                    it.segmentIndex,
                    it.fraction,
                    WeatherForecast(
                        WeatherForecastLocation(46.0, 11.0, it.elevationMeters, "Route"),
                        0L,
                        WeatherCurrentConditions(null, null, null, null, null),
                        null,
                        hourly = hours,
                        timeZoneId = "UTC",
                    ),
                    stale = false,
                )
            }
        return PhoneHikeForecastLookup(model, plan, samples)
    }

    private fun hour() =
        WeatherHourlyOutlook(
            precipitationProbabilityPercent = 0.0,
            precipitationMillimeters = 0.0,
            weatherCode = 0,
            windSpeedKilometersPerHour = 10.0,
            windGustKilometersPerHour = 20.0,
            visibilityMeters = null,
            freezingLevelHeightMeters = 2_500.0,
            temperatureCelsius = 10.0,
        )
}
