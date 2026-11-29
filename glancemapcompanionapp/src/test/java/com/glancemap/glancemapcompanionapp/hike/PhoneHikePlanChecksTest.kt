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
import java.time.LocalDate
import java.time.ZoneId

class PhoneHikePlanChecksTest {
    private val zone = ZoneId.of("UTC")
    private val model = PhoneHikeRouteModel(hikeRoute())
    private val plan = PhoneHikePlan(model.route.id)
    private val timeline = PhoneHikeTimeline(model, plan)

    @Test
    fun startOnAnEarlierDayIsReportedAsPastEvenWithForecasts() {
        val now = Instant.parse("2026-11-14T19:00:00Z")
        val start = Instant.parse("2026-11-01T10:00:00Z")
        val issue = phoneHikeScheduleIssue(start, start.plusSeconds(3_600), now, zone, samples(dry = 0..23))
        assertEquals(PhoneHikeScheduleIssue.Past, issue)
        val thisMorning = Instant.parse("2026-11-14T08:00:00Z")
        assertNull(phoneHikeScheduleIssue(thisMorning, now.minusSeconds(60), now, zone, emptyList()))
    }

    @Test
    fun hikeEndingAfterTheLastForecastHourNamesTheLastCoveredDay() {
        val now = Instant.parse("2026-11-14T06:00:00Z")
        val start = Instant.parse("2026-11-16T10:00:00Z")
        val issue = phoneHikeScheduleIssue(start, start.plusSeconds(3_600), now, zone, samples(dry = 0..23))
        assertEquals(PhoneHikeScheduleIssue.BeyondForecast(LocalDate.parse("2026-11-15")), issue)
        val covered = Instant.parse("2026-11-15T10:00:00Z")
        assertNull(phoneHikeScheduleIssue(covered, covered.plusSeconds(3_600), now, zone, samples(dry = 0..23)))
    }

    @Test
    fun finishingWithinAnHourOfSunsetWarnsAboutDaylight() {
        val start = Instant.parse("2026-11-14T08:00:00Z")
        val finish = start.plusSeconds(timeline.totalSeconds.toLong())
        val sunsetText = finish.plusSeconds(30 * 60).toString().take(16)
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 0..23, sunset = sunsetText))
        val summary = requireNotNull(phoneHikeWeatherSummary(timeline, lookup, start, zone))
        val alert = summary.alerts.filterIsInstance<PhoneHikeWeatherAlert.LowDaylight>().single()
        assertTrue(alert.minutesLeft in 29..30)
        assertEquals(alert.minutesLeft, phoneHikeDaylightMinutes(finish, summary.sunrise, summary.sunset))
        assertTrue(summary.alerts.none { it is PhoneHikeWeatherAlert.AfterSunset })
    }

    @Test
    fun finishingBeforeSunriseCountsDaylightFromSunrise() {
        val finish = Instant.parse("2026-11-14T03:50:00Z")
        val start = Instant.parse("2026-11-14T00:10:00Z")
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 0..23))
        val summary = requireNotNull(phoneHikeWeatherSummary(timeline, lookup, start, zone))
        assertEquals(Instant.parse("2026-11-14T06:00:00Z"), summary.sunrise)
        // 06:00 to 20:00, not 03:50 to 20:00 (16 h 10).
        assertEquals(14 * 60L, phoneHikeDaylightMinutes(finish, summary.sunrise, summary.sunset))
    }

    @Test
    fun daylightCountsFromTheFinishOnceTheSunIsUp() {
        val sunrise = Instant.parse("2026-11-14T06:00:00Z")
        val sunset = Instant.parse("2026-11-14T20:00:00Z")
        assertEquals(14 * 60L, phoneHikeDaylightMinutes(sunrise, sunrise, sunset))
        assertEquals(5 * 60L, phoneHikeDaylightMinutes(sunset.minusSeconds(5 * 3_600), sunrise, sunset))
        assertEquals(-30L, phoneHikeDaylightMinutes(sunset.plusSeconds(1_800), sunrise, sunset))
        assertEquals(60L, phoneHikeDaylightMinutes(sunset.minusSeconds(3_600), null, sunset))
        assertNull(phoneHikeDaylightMinutes(sunset, sunrise, null))
    }

    @Test
    fun bestStartPicksTheDryWindowOfEachDayAndRanksDryDaysFirst() {
        // Day 1 is dry only from 11:00; day 2 is dry all day.
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 11..23))
        val options = phoneHikeBestStarts(timeline, lookup, zone, Instant.parse("2026-11-14T04:00:00Z"), days = 2)
        assertEquals(2, options.size)
        // Both days have a dry window, so the earlier day comes first.
        val firstDay = options.first()
        assertEquals(LocalDate.parse("2026-11-14"), firstDay.start.atZone(zone).toLocalDate())
        assertTrue(firstDay.start.atZone(zone).hour >= 11)
        assertEquals(0.0, firstDay.rainMillimeters, 0.001)
        val wetScore = phoneHikeStartScore(2.0, 10.0, emptyList())
        assertTrue(wetScore > firstDay.score)
        assertTrue(phoneHikeBestStarts(timeline, lookup, zone, Instant.parse("2026-12-01T04:00:00Z")).isEmpty())
    }

    /** Two days of hourly forecasts; on the first day hours outside [dry] rain, the second day is dry. */
    private fun samples(
        dry: IntRange,
        sunset: String? = null,
    ): List<PhoneHikeWeatherSample> {
        val hours =
            listOf("2026-11-14", "2026-11-15").flatMapIndexed { day, date ->
                (0..23).map { hour ->
                    val wet = day == 0 && hour !in dry
                    WeatherHourlyOutlook(
                        precipitationProbabilityPercent = if (wet) 90.0 else 0.0,
                        precipitationMillimeters = if (wet) 2.0 else 0.0,
                        weatherCode = if (wet) 61 else 0,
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
        val daily =
            listOf("2026-11-14", "2026-11-15").map { date ->
                val sunsetTime = sunset ?: "${date}T20:00"
                WeatherDailyOutlook(date, null, null, null, null, null, null, "${date}T06:00", sunsetTime)
            }
        val forecast =
            WeatherForecast(
                WeatherForecastLocation(46.0, 11.0, null, "Route"),
                0L,
                WeatherCurrentConditions(null, null, null, null, null),
                null,
                hourly = hours,
                daily = daily,
                timeZoneId = "UTC",
            )
        return phoneHikeWeatherPositions(model, plan).map {
            PhoneHikeWeatherSample(it.segmentIndex, it.fraction, forecast, false)
        }
    }
}
