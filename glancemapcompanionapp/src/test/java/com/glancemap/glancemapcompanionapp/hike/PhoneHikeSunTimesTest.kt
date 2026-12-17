package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.weather.WeatherCurrentConditions
import com.glancemap.glancemapcompanionapp.weather.WeatherDailyOutlook
import com.glancemap.glancemapcompanionapp.weather.WeatherForecast
import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.glancemapcompanionapp.weather.WeatherHourlyOutlook
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** At this route the sun rises at about 06:15 and sets at about 15:45 UTC on 14 November. */
class PhoneHikeSunTimesTest {
    private val utc = ZoneId.of("UTC")
    private val model = PhoneHikeRouteModel(hikeRoute())
    private val plan = PhoneHikePlan(model.route.id)
    private val timeline = PhoneHikeTimeline(model, plan)
    private val hikeSeconds = timeline.totalSeconds.toLong()
    private val noForecast = PhoneHikeForecastLookup(model, plan, emptyList())

    private fun at(time: String): Instant = Instant.parse("2026-11-14T$time:00Z")

    /** The sun times of a hike that finishes at [finish]. */
    private fun sunAt(
        finish: Instant,
        lookup: PhoneHikeForecastLookup = noForecast,
    ) = requireNotNull(phoneHikeSunTimes(timeline, lookup, finish.minusSeconds(hikeSeconds), utc))

    private fun assertNear(
        expected: Instant,
        actual: Instant?,
    ) = assertTrue("$actual", Duration.between(expected, requireNotNull(actual)).abs().toMinutes() < 3)

    private fun forecast(
        sunrise: String?,
        sunset: String?,
    ): PhoneHikeForecastLookup {
        val hours =
            (0..23).map { hour ->
                WeatherHourlyOutlook(
                    precipitationProbabilityPercent = 0.0,
                    precipitationMillimeters = 0.0,
                    weatherCode = 0,
                    windSpeedKilometersPerHour = 5.0,
                    windGustKilometersPerHour = 10.0,
                    visibilityMeters = null,
                    freezingLevelHeightMeters = null,
                    timeIso8601 = "2026-11-14T%02d:00".format(hour),
                    temperatureCelsius = 10.0,
                    apparentTemperatureCelsius = 9.0,
                )
            }
        val day = WeatherDailyOutlook("2026-11-14", null, null, null, null, null, null, sunrise, sunset)
        val forecast =
            WeatherForecast(
                WeatherForecastLocation(46.0, 11.0, null, "Route"),
                0L,
                WeatherCurrentConditions(null, null, null, null, null),
                null,
                hourly = hours,
                daily = listOf(day),
                timeZoneId = "UTC",
            )
        val samples =
            phoneHikeWeatherPositions(model, plan).map {
                PhoneHikeWeatherSample(it.segmentIndex, it.fraction, forecast, false)
            }
        return PhoneHikeForecastLookup(model, plan, samples)
    }

    @Test
    fun withoutAForecastTheTimesAreCalculatedAndMarked() {
        val sun = sunAt(at("12:00"))

        assertNear(at("06:15"), sun.sunrise)
        assertNear(at("15:45"), sun.sunset)
        assertTrue(sun.isSunriseEstimated && sun.isSunsetEstimated)
        assertEquals(true, sun.daylightLeft?.isEstimated)
        assertNull(sun.estimatedAlert)
        assertNull(phoneHikeSunTimes(timeline, noForecast, null, utc))
    }

    @Test
    fun aCalculatedSunsetWarnsWithoutAForecast() {
        val late = sunAt(at("16:30")).estimatedAlert as PhoneHikeWeatherAlert.AfterSunset
        assertTrue(late.isEstimated)
        assertNull(sunAt(at("16:30")).daylightLeft)
        val close = sunAt(at("15:15")).estimatedAlert as PhoneHikeWeatherAlert.LowDaylight
        assertTrue(close.isEstimated)
        assertTrue(close.minutesLeft in 27..33)
    }

    @Test
    fun theForecastIsPreferredAndItsWarningIsNotRepeated() {
        val sun = sunAt(at("15:50"), forecast("2026-11-14T06:30", "2026-11-14T15:30"))

        assertEquals(at("06:30"), sun.sunrise)
        assertEquals(at("15:30"), sun.sunset)
        assertFalse(sun.isSunriseEstimated || sun.isSunsetEstimated)
        assertNull(sun.estimatedAlert)
    }

    @Test
    fun onlyTheMissingTimeIsCalculated() {
        val noSunset = sunAt(at("16:30"), forecast("2026-11-14T06:30", null))
        assertEquals(at("06:30"), noSunset.sunrise)
        assertFalse(noSunset.isSunriseEstimated)
        assertTrue(noSunset.isSunsetEstimated)
        assertTrue(noSunset.estimatedAlert is PhoneHikeWeatherAlert.AfterSunset)

        val noSunrise = forecast(null, "2026-11-14T15:30")
        assertTrue(sunAt(at("12:00"), noSunrise).isSunriseEstimated)
        assertEquals(PhoneHikeDaylight(210, isEstimated = false), sunAt(at("12:00"), noSunrise).daylightLeft)
        // Before sunrise the daylight counts from the calculated sunrise, so it is an estimate too.
        assertEquals(true, sunAt(at("05:00"), noSunrise).daylightLeft?.isEstimated)
    }

    @Test
    fun aForecastForAnotherDayLeavesTheTimesToTheCalculation() {
        val sun = sunAt(Instant.parse("2026-11-20T12:00:00Z"), forecast("2026-11-14T06:30", "2026-11-14T15:30"))
        assertTrue(sun.isSunriseEstimated && sun.isSunsetEstimated)
    }

    @Test
    fun aFinishAfterMidnightUsesTheNewDayAsWithAForecast() {
        val sun = sunAt(Instant.parse("2026-11-15T00:10:00Z"))

        assertNear(Instant.parse("2026-11-15T15:44:00Z"), sun.sunset)
        assertNull(sun.estimatedAlert)
        // About 06:16 to 15:44, not from 00:10.
        assertTrue(requireNotNull(sun.daylightLeft).minutes in 560..575)
    }

    @Test
    fun polarDayAndNightShowAndWarnNothing() {
        val arctic = PhoneHikeRouteModel(hikeRoute(listOf(15.6, 15.61).map { TrailPoint(GeoPoint(78.2, it)) }))
        val arcticPlan = PhoneHikePlan(arctic.route.id)
        val lookup = PhoneHikeForecastLookup(arctic, arcticPlan, emptyList())
        listOf("2026-06-21T12:00:00Z", "2026-12-21T12:00:00Z").forEach { departure ->
            val sun =
                phoneHikeSunTimes(PhoneHikeTimeline(arctic, arcticPlan), lookup, Instant.parse(departure), utc)
            assertNull(sun?.sunset)
            assertFalse(requireNotNull(sun).isSunsetEstimated)
            assertNull(sun.daylightLeft)
            assertNull(sun.estimatedAlert)
        }
    }

    @Test
    fun everyTextSaysWhetherTheSunsetIsCalculated() {
        val sunset = at("15:45")
        val late = PhoneHikeWeatherAlert.AfterSunset(sunset)
        val close = PhoneHikeWeatherAlert.LowDaylight(sunset, 20)
        assertEquals(R.string.hike_alert_after_sunset, late.textRes)
        assertEquals(R.string.hike_alert_after_sunset_estimated, late.copy(isEstimated = true).textRes)
        assertEquals(R.string.hike_alert_low_daylight, close.textRes)
        assertEquals(R.string.hike_alert_low_daylight_estimated, close.copy(isEstimated = true).textRes)
        assertEquals(R.string.hike_share_sunset_estimated, sunAt(at("12:00")).shareTextRes)
        val known = sunAt(at("12:00"), forecast("2026-11-14T06:30", "2026-11-14T15:30"))
        assertEquals(R.string.hike_share_sunset, known.shareTextRes)
    }

    @Test
    fun bestStartStillUsesOnlyTheForecastsSunTimes() {
        // The calculated sunrise, 06:15, would move the first suggestion to 06:30.
        val lookup = forecast(null, null)
        val inputs = PhoneHikeBestStartInputs(timeline, lookup, utc, null)
        val from = Instant.parse("2026-11-14T02:00:00Z")
        val best = phoneHikeBestStarts(inputs, from, PhoneHikeBestStartSettings(days = 1)).single()
        assertEquals(at("05:00"), best.start)

        val evening = requireNotNull(phoneHikeWeatherSummary(timeline, lookup, at("17:00"), utc))
        assertNull(evening.sunset)
        assertTrue(evening.alerts.isEmpty())
    }
}
