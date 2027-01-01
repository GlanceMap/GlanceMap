package com.glancemap.glancemapcompanionapp.hike

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** With no fixed earliest start, candidates are tried from this time and kept from sunrise on. */
private val SEARCH_FIRST_START: LocalTime = LocalTime.of(3, 0)

/** "From sunrise" without a known sunrise falls back to this earliest start. */
private val NO_SUNRISE_FIRST_START: LocalTime = LocalTime.of(5, 0)
private const val CANDIDATE_STEP_MINUTES = 30L
private const val MIN_FORECAST_COVERAGE = 0.8

/**
 * What a storm window weighs against a start, as half a millimetre (possible) or 1.5 mm (likely) of rain would with
 * the Balanced weights: a storm in the forecast hours also counts through the Wet warning, so this mostly ranks the
 * storm energy (CAPE) that has not become a storm code yet.
 */
private const val STORM_POSSIBLE_SCORE = 5.0
private const val STORM_LIKELY_SCORE = 15.0

/**
 * The plan the best starts are searched for; [preferredStart] breaks ties toward the planned time of day.
 *
 * Equal inputs give the same options, so the dialog keys its search on them: a screen redraw that builds new but
 * equal inputs does not search again. [timeline] and [lookup] compare by identity and are remembered by the screen
 * until the route, its stops or the forecast change. Only the planned start's time of day is kept, as only that
 * changes the result.
 */
internal data class PhoneHikeBestStartInputs(
    val timeline: PhoneHikeTimeline,
    val lookup: PhoneHikeForecastLookup,
    val zone: ZoneId,
    val preferredStart: LocalTime?,
) {
    companion object {
        /** Inputs for a plan that starts at [departure], if it has a start. */
        fun forDeparture(
            timeline: PhoneHikeTimeline,
            lookup: PhoneHikeForecastLookup,
            zone: ZoneId,
            departure: Instant?,
        ) = PhoneHikeBestStartInputs(timeline, lookup, zone, departure?.atZone(zone)?.toLocalTime())
    }
}

/** A start worth suggesting: the best one found for its day, with the numbers shown next to it. */
internal data class PhoneHikeStartOption(
    val start: Instant,
    val finish: Instant,
    /** Lower is better; see [phoneHikeStartScore]. */
    val score: Double,
    val rainMillimeters: Double,
    val maxGustKilometersPerHour: Double?,
    val alerts: List<PhoneHikeWeatherAlert>,
    val minFeelsCelsius: Double? = null,
    val maxFeelsCelsius: Double? = null,
)

/** What one start's hike would meet, read from the loaded forecast. */
internal data class PhoneHikeStartWeather(
    val rainMillimeters: Double,
    val maxGustKilometersPerHour: Double?,
    val alerts: List<PhoneHikeWeatherAlert>,
    val minFeelsCelsius: Double? = null,
    val maxFeelsCelsius: Double? = null,
)

/**
 * Tries a start every half hour inside the [settings] start window for [PhoneHikeBestStartSettings.days] days from
 * [from] and returns the best start of each day, best first. It reads only the already loaded forecasts through the
 * same lookup as the graph. Starts whose hike is mostly outside the forecast are skipped, and so are starts before
 * sunrise unless the settings allow a dark start. Equal scores keep the start closest to the planned departure's
 * time of day, else the earliest. Only starts after [from] are tried, so the result also depends on the time it is
 * searched; the dialog searches once when it opens and does not follow the clock.
 */
internal fun phoneHikeBestStarts(
    inputs: PhoneHikeBestStartInputs,
    from: Instant,
    settings: PhoneHikeBestStartSettings = PhoneHikeBestStartSettings(),
): List<PhoneHikeStartOption> {
    val zone = inputs.zone
    val preferred = inputs.preferredStart
    val firstDay = from.atZone(zone).toLocalDate()
    val closeness = { option: PhoneHikeStartOption ->
        preferred?.let { abs(Duration.between(it, option.start.atZone(zone).toLocalTime()).toMinutes()) } ?: 0L
    }
    return (0 until settings.days)
        .mapNotNull { offset ->
            candidateStarts(firstDay.plusDays(offset.toLong()), zone, settings)
                .filter { it.isAfter(from) }
                .mapNotNull { startOption(inputs, it, settings) }
                .minWithOrNull(compareBy(PhoneHikeStartOption::score).thenBy(closeness))
        }.sortedBy(PhoneHikeStartOption::score)
}

private fun candidateStarts(
    day: LocalDate,
    zone: ZoneId,
    settings: PhoneHikeBestStartSettings,
): Sequence<Instant> {
    val first = settings.earliestHour?.let { LocalTime.of(it, 0) } ?: SEARCH_FIRST_START
    val last = LocalTime.of(settings.latestHour, 0)
    return generateSequence(day.atTime(first)) { it.plusMinutes(CANDIDATE_STEP_MINUTES) }
        .takeWhile { !it.toLocalTime().isAfter(last) && it.toLocalDate() == day }
        .map { it.atZone(zone).toInstant() }
}

private fun startOption(
    inputs: PhoneHikeBestStartInputs,
    start: Instant,
    settings: PhoneHikeBestStartSettings,
): PhoneHikeStartOption? {
    val timeline = inputs.timeline
    val steps = phoneHikeWeatherSteps(timeline, inputs.lookup, start, inputs.zone)
    val covered = steps.count { it.outlook != null }
    val summary = phoneHikeWeatherSummary(timeline, inputs.lookup, start, inputs.zone)
    val usable =
        summary != null &&
            steps.isNotEmpty() &&
            covered >= steps.size * MIN_FORECAST_COVERAGE &&
            startsInWindow(start, summary.sunrise, inputs.zone, settings)
    if (!usable || summary == null) return null
    val hoursPerStep = timeline.totalSeconds / steps.size / 3_600.0
    val feels = steps.mapNotNull { it.outlook?.apparentTemperatureCelsius }
    val weather =
        PhoneHikeStartWeather(
            rainMillimeters = steps.sumOf { (it.outlook?.precipitationMillimeters ?: 0.0) * hoursPerStep },
            maxGustKilometersPerHour = steps.mapNotNull { it.outlook?.windGustKilometersPerHour }.maxOrNull(),
            alerts = summary.alerts,
            minFeelsCelsius = feels.minOrNull(),
            maxFeelsCelsius = feels.maxOrNull(),
        )
    return PhoneHikeStartOption(
        start = start,
        finish = start.plusSeconds(timeline.totalSeconds.toLong()),
        score = phoneHikeStartScore(weather, settings.priority.weights, settings.daylight),
        rainMillimeters = weather.rainMillimeters,
        maxGustKilometersPerHour = weather.maxGustKilometersPerHour,
        alerts = weather.alerts,
        minFeelsCelsius = weather.minFeelsCelsius,
        maxFeelsCelsius = weather.maxFeelsCelsius,
    )
}

/**
 * "From sunrise" and "Hike in daylight only" both keep starts from sunrise on. Without a known sunrise, "From
 * sunrise" falls back to 05:00 and daylight only keeps the start.
 */
private fun startsInWindow(
    start: Instant,
    sunrise: Instant?,
    zone: ZoneId,
    settings: PhoneHikeBestStartSettings,
): Boolean {
    val afterSunrise = sunrise?.let { !start.isBefore(it) }
    val fromSunrise = settings.earliestHour == null
    val daylightOnly = settings.daylight == PhoneHikeDaylightRule.DAYLIGHT_ONLY
    return when {
        afterSunrise != null -> afterSunrise || (!fromSunrise && !daylightOnly)
        fromSunrise -> !start.atZone(zone).toLocalTime().isBefore(NO_SUNRISE_FIRST_START)
        else -> true
    }
}

/** Ranks a start with today's Balanced weights; kept for callers that score without preferences. */
internal fun phoneHikeStartScore(
    rainMillimeters: Double,
    maxGustKilometersPerHour: Double?,
    alerts: List<PhoneHikeWeatherAlert>,
): Double = phoneHikeStartScore(PhoneHikeStartWeather(rainMillimeters, maxGustKilometersPerHour, alerts))

/**
 * Ranks a start, lower is better. With the Balanced weights rain counts most, then each warning the plan would show,
 * then wind above a light breeze; a storm or a finish after sunset outweighs a slightly drier alternative. The other
 * priorities weigh rain, wind or the feels-like temperature more, and [daylight] IGNORE drops the sunset warnings.
 */
internal fun phoneHikeStartScore(
    weather: PhoneHikeStartWeather,
    weights: PhoneHikeStartWeights = PhoneHikeStartWeights(),
    daylight: PhoneHikeDaylightRule = PhoneHikeDaylightRule.DAYLIGHT_ONLY,
): Double {
    val gust = weather.maxGustKilometersPerHour ?: 0.0
    val cold = weights.coldBelowCelsius?.let { limit -> weather.minFeelsCelsius?.let { limit - it } } ?: 0.0
    val heat = weights.heatAboveCelsius?.let { limit -> weather.maxFeelsCelsius?.let { it - limit } } ?: 0.0
    return weather.rainMillimeters * weights.rainPerMillimeter +
        (gust - weights.gustFromKmh).coerceAtLeast(0.0) * weights.perGustKmh +
        (cold.coerceAtLeast(0.0) + heat.coerceAtLeast(0.0)) * weights.perDegree +
        weather.alerts.sumOf { alertScore(it, weights, daylight) }
}

private fun alertScore(
    alert: PhoneHikeWeatherAlert,
    weights: PhoneHikeStartWeights,
    daylight: PhoneHikeDaylightRule,
): Double {
    val countsDaylight = daylight != PhoneHikeDaylightRule.IGNORE
    return when (alert) {
        is PhoneHikeWeatherAlert.Wet -> {
            val minutes = ChronoUnit.MINUTES.between(alert.start, alert.end).coerceAtLeast(10)
            val storm = if (alert.condition == PhoneHikeCondition.STORM) 4.0 else 1.0
            minutes / 10.0 * storm * weights.wetAlertFactor
        }
        is PhoneHikeWeatherAlert.Gusts -> weights.gustAlert
        is PhoneHikeWeatherAlert.RidgeWind -> weights.gustAlert
        is PhoneHikeWeatherAlert.Storms -> if (alert.likely) STORM_LIKELY_SCORE else STORM_POSSIBLE_SCORE
        is PhoneHikeWeatherAlert.Cold -> weights.coldAlert
        is PhoneHikeWeatherAlert.AfterSunset -> if (countsDaylight) 25.0 else 0.0
        is PhoneHikeWeatherAlert.LowDaylight -> if (countsDaylight) 5.0 else 0.0
    }
}
