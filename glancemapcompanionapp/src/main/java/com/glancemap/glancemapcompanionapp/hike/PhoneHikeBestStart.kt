package com.glancemap.glancemapcompanionapp.hike

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Candidate starts are tried from this local time of day. */
private val FIRST_START: LocalTime = LocalTime.of(5, 0)

/** Candidate starts are tried up to this local time of day. */
private val LAST_START: LocalTime = LocalTime.of(15, 0)
private const val CANDIDATE_STEP_MINUTES = 30L
private const val MIN_FORECAST_COVERAGE = 0.8

/** A start worth suggesting: the best one found for its day, with the numbers shown next to it. */
internal data class PhoneHikeStartOption(
    val start: Instant,
    val finish: Instant,
    /** Lower is better; see [phoneHikeStartScore]. */
    val score: Double,
    val rainMillimeters: Double,
    val maxGustKilometersPerHour: Double?,
    val alerts: List<PhoneHikeWeatherAlert>,
)

/**
 * Tries a start every half hour between 05:00 and 15:00 local time for [days] days from [from] and returns the
 * best start of each day, best first. It reads only the already loaded forecasts through the same lookup as the
 * graph. Starts whose hike is mostly outside the forecast are skipped.
 */
internal fun phoneHikeBestStarts(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    zone: ZoneId,
    from: Instant,
    days: Int = 3,
): List<PhoneHikeStartOption> {
    val firstDay = from.atZone(zone).toLocalDate()
    return (0 until days)
        .mapNotNull { offset ->
            val day = firstDay.plusDays(offset.toLong())
            generateSequence(day.atTime(FIRST_START)) { it.plusMinutes(CANDIDATE_STEP_MINUTES) }
                .takeWhile { !it.toLocalTime().isAfter(LAST_START) && it.toLocalDate() == day }
                .map { it.atZone(zone).toInstant() }
                .filter { it.isAfter(from) }
                .mapNotNull { startOption(timeline, lookup, zone, it) }
                .minByOrNull(PhoneHikeStartOption::score)
        }.sortedBy(PhoneHikeStartOption::score)
}

private fun startOption(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    zone: ZoneId,
    start: Instant,
): PhoneHikeStartOption? {
    val steps = phoneHikeWeatherSteps(timeline, lookup, start, zone)
    val covered = steps.count { it.outlook != null }
    val summary = phoneHikeWeatherSummary(timeline, lookup, start, zone)
    if (steps.isEmpty() || summary == null || covered < steps.size * MIN_FORECAST_COVERAGE) return null
    val hoursPerStep = timeline.totalSeconds / steps.size / 3_600.0
    val rain = steps.sumOf { (it.outlook?.precipitationMillimeters ?: 0.0) * hoursPerStep }
    val gust = steps.mapNotNull { it.outlook?.windGustKilometersPerHour }.maxOrNull()
    return PhoneHikeStartOption(
        start,
        start.plusSeconds(timeline.totalSeconds.toLong()),
        phoneHikeStartScore(rain, gust, summary.alerts),
        rain,
        gust,
        summary.alerts,
    )
}

/**
 * Ranks a start: rain counts most, then each warning the plan would show, then wind above a light breeze.
 * A storm or a finish after sunset outweighs a slightly drier alternative.
 */
internal fun phoneHikeStartScore(
    rainMillimeters: Double,
    maxGustKilometersPerHour: Double?,
    alerts: List<PhoneHikeWeatherAlert>,
): Double =
    rainMillimeters * 10.0 +
        ((maxGustKilometersPerHour ?: 0.0) - 20.0).coerceAtLeast(0.0) * 0.2 +
        alerts.sumOf { alert ->
            when (alert) {
                is PhoneHikeWeatherAlert.Wet -> {
                    val minutes = ChronoUnit.MINUTES.between(alert.start, alert.end).coerceAtLeast(10)
                    minutes / 10.0 * if (alert.condition == PhoneHikeCondition.STORM) 4.0 else 1.0
                }
                is PhoneHikeWeatherAlert.Gusts -> 6.0
                is PhoneHikeWeatherAlert.Cold -> 3.0
                is PhoneHikeWeatherAlert.AfterSunset -> 25.0
                is PhoneHikeWeatherAlert.LowDaylight -> 5.0
            }
        }
