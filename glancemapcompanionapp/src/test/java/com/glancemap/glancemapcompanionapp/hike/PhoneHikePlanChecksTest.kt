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
import java.time.LocalTime
import java.time.ZoneId

class PhoneHikePlanChecksTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.parse("2026-11-14")
    private val model = PhoneHikeRouteModel(hikeRoute())
    private val plan = PhoneHikePlan(model.route.id)
    private val timeline = PhoneHikeTimeline(model, plan)

    @Test
    fun startOnAnEarlierDayIsReportedAsPastEvenWithForecasts() {
        val now = Instant.parse("2026-11-14T19:00:00Z")
        val start = Instant.parse("2026-11-01T10:00:00Z")
        val issue = phoneHikeScheduleIssue(start, start.plusSeconds(3_600), today, zone, samples(dry = 0..23))
        assertEquals(PhoneHikeScheduleIssue.Past, issue)
        val thisMorning = Instant.parse("2026-11-14T08:00:00Z")
        assertNull(phoneHikeScheduleIssue(thisMorning, now.minusSeconds(60), today, zone, emptyList()))
    }

    @Test
    fun hikeEndingAfterTheLastForecastHourNamesTheLastCoveredDay() {
        val start = Instant.parse("2026-11-16T10:00:00Z")
        val issue = phoneHikeScheduleIssue(start, start.plusSeconds(3_600), today, zone, samples(dry = 0..23))
        assertEquals(PhoneHikeScheduleIssue.BeyondForecast(LocalDate.parse("2026-11-15")), issue)
        val covered = Instant.parse("2026-11-15T10:00:00Z")
        assertNull(phoneHikeScheduleIssue(covered, covered.plusSeconds(3_600), today, zone, samples(dry = 0..23)))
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
    fun lookupMatchesTheForecastHourOfItsNearestSampleWhicheverZoneItIsAskedIn() {
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 0..11))
        val start = Instant.parse("2026-11-13T22:00:00Z")
        listOf(zone, ZoneId.of("Europe/Paris"), zone).forEach { askedZone ->
            (0..60).forEach { step ->
                val instant = start.plusSeconds(step * 47L * 60L)
                val position = timeline.atSeconds(timeline.totalSeconds * step / 60.0)
                val sample = requireNotNull(lookup.sampleNear(position))
                assertEquals(sample.outlookAt(instant, askedZone), lookup.at(position, instant, askedZone)?.outlook)
            }
        }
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
        // Day 1's hours stamped 11:00 on are dry; each describes the hour before its stamp, so day 1 is dry from
        // 10:00. Day 2 is dry all day.
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 11..23))
        val options =
            phoneHikeBestStarts(
                PhoneHikeBestStartInputs(timeline, lookup, zone, null),
                Instant.parse("2026-11-14T04:00:00Z"),
                PhoneHikeBestStartSettings(days = 2),
            )
        assertEquals(2, options.size)
        // Both days have a dry window, so the earlier day comes first.
        val firstDay = options.first()
        assertEquals(LocalDate.parse("2026-11-14"), firstDay.start.atZone(zone).toLocalDate())
        assertTrue(firstDay.start.atZone(zone).hour >= 10)
        assertEquals(0.0, firstDay.rainMillimeters, 0.001)
        val wetScore = phoneHikeStartScore(2.0, 10.0, emptyList())
        assertTrue(wetScore > firstDay.score)
        assertTrue(phoneHikeBestStarts(inputs(lookup), Instant.parse("2026-12-01T04:00:00Z")).isEmpty())
    }

    @Test
    fun bestStartNeverSuggestsADarkStartByDefaultAndKeepsTheEarliestTie() {
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 0..23))
        val from = Instant.parse("2026-11-14T02:00:00Z")
        val options = phoneHikeBestStarts(inputs(lookup), from, PhoneHikeBestStartSettings(days = 2))
        assertEquals(2, options.size)
        // The fixture's sun rises at 06:00; every hour is dry and calm, so the first start after sunrise wins.
        options.forEach { assertEquals(6, it.start.atZone(zone).hour) }
    }

    @Test
    fun bestStartFollowsTheStartWindowDaylightRuleAndPlannedTime() {
        val lookup = PhoneHikeForecastLookup(model, plan, samples(dry = 0..23))
        val from = Instant.parse("2026-11-14T02:00:00Z")
        val alpine = PhoneHikeBestStartSettings(earliestHour = 4, daylight = PhoneHikeDaylightRule.DARK_START, days = 1)
        assertEquals(
            4,
            phoneHikeBestStarts(inputs(lookup), from, alpine)
                .single()
                .start
                .atZone(zone)
                .hour,
        )
        // A fixed earliest start still waits for sunrise while hiking in daylight only.
        val daylight = alpine.copy(daylight = PhoneHikeDaylightRule.DAYLIGHT_ONLY)
        assertEquals(
            6,
            phoneHikeBestStarts(inputs(lookup), from, daylight)
                .single()
                .start
                .atZone(zone)
                .hour,
        )
        val nine = LocalTime.of(9, 0)
        val planned = phoneHikeBestStarts(inputs(lookup, at(9)), from, PhoneHikeBestStartSettings(days = 1))
        assertEquals(
            nine,
            planned
                .single()
                .start
                .atZone(zone)
                .toLocalTime(),
        )
        val early = PhoneHikeBestStartSettings(latestHour = 9, days = 1)
        val late = phoneHikeBestStarts(inputs(lookup, at(14)), from, early)
        assertEquals(
            nine,
            late
                .single()
                .start
                .atZone(zone)
                .toLocalTime(),
        )
    }

    @Test
    fun priorityWeightsChangeWhatCountsAgainstAStart() {
        val cold = PhoneHikeStartWeather(0.0, 10.0, emptyList(), minFeelsCelsius = -5.0, maxFeelsCelsius = 2.0)
        val mild = cold.copy(minFeelsCelsius = 4.0)
        assertEquals(phoneHikeStartScore(cold), phoneHikeStartScore(mild), 0.0)
        val avoidCold = PhoneHikeStartPriority.AVOID_COLD.weights
        assertTrue(phoneHikeStartScore(cold, avoidCold) > phoneHikeStartScore(mild, avoidCold))
        val hot = cold.copy(maxFeelsCelsius = 30.0)
        assertTrue(phoneHikeStartScore(hot, PhoneHikeStartPriority.AVOID_HEAT.weights) > 0.0)
        val wet = PhoneHikeStartWeather(1.0, null, emptyList())
        assertTrue(
            phoneHikeStartScore(wet, PhoneHikeStartPriority.STAY_DRY.weights) > phoneHikeStartScore(wet),
        )
        val windy = PhoneHikeStartWeather(0.0, 18.0, emptyList())
        assertEquals(0.0, phoneHikeStartScore(windy), 0.0)
        assertTrue(phoneHikeStartScore(windy, PhoneHikeStartPriority.AVOID_WIND.weights) > 0.0)
        val dark = PhoneHikeStartWeather(0.0, null, listOf(PhoneHikeWeatherAlert.AfterSunset(Instant.EPOCH)))
        assertEquals(25.0, phoneHikeStartScore(dark), 0.0)
        assertEquals(0.0, phoneHikeStartScore(dark, daylight = PhoneHikeDaylightRule.IGNORE), 0.0)
    }

    private fun inputs(
        lookup: PhoneHikeForecastLookup,
        departure: Instant? = null,
    ) = PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure)

    /** A departure at [hour] UTC on the fixture's first day. */
    private fun at(hour: Int): Instant = Instant.parse("2026-11-14T%02d:00:00Z".format(hour))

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
