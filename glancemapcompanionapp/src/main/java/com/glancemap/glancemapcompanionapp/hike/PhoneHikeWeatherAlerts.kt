package com.glancemap.glancemapcompanionapp.hike

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Gusts at or above this speed are flagged in the Hike weather warnings. */
internal const val PHONE_HIKE_GUST_ALERT_KMH = 50.0

/** Feels-like temperatures at or below this value are flagged in the Hike weather warnings. */
internal const val PHONE_HIKE_COLD_ALERT_CELSIUS = 0.0

/** Finishing with less daylight than this before sunset is flagged in the Hike weather warnings. */
internal const val PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES = 60L

internal sealed interface PhoneHikeWeatherAlert {
    /** First continuous stretch of rain, snow or storm along the planned timeline. */
    data class Wet(
        val condition: PhoneHikeCondition,
        val start: Instant,
        val end: Instant,
        val startMeters: Double,
        val endMeters: Double,
    ) : PhoneHikeWeatherAlert

    data class Gusts(
        val kilometersPerHour: Double,
        val at: Instant,
        val meters: Double,
    ) : PhoneHikeWeatherAlert

    data class Cold(
        val feelsLikeCelsius: Double,
        val at: Instant,
        val meters: Double,
    ) : PhoneHikeWeatherAlert

    data class AfterSunset(
        val sunset: Instant,
    ) : PhoneHikeWeatherAlert

    /** The finish is before sunset, but with less than [PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES] to spare. */
    data class LowDaylight(
        val sunset: Instant,
        val minutesLeft: Long,
    ) : PhoneHikeWeatherAlert
}

internal data class PhoneHikeWeatherSummary(
    val alerts: List<PhoneHikeWeatherAlert>,
    /** Sunrise on the finish day at the route end, when the forecast provides it. */
    val sunrise: Instant?,
    /** Sunset on the finish day at the route end, when the forecast provides it. */
    val sunset: Instant?,
    val estimatedSunTimes: Boolean = false,
)

/**
 * Scans the planned timeline with the same nearest-sample/nearest-hour lookup as the profile bands and
 * summarises what a hiker should know before leaving. Returns null without a departure time.
 */
internal fun phoneHikeWeatherSummary(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    departure: Instant?,
    zone: ZoneId,
): PhoneHikeWeatherSummary? {
    val steps = departure?.let { phoneHikeWeatherSteps(timeline, lookup, it, zone) }.orEmpty()
    if (departure == null || steps.isEmpty()) return null
    val at = { step: PhoneHikeWeatherStep -> departure.plusSeconds(step.seconds.toLong()) }
    val finish = departure.plusSeconds(timeline.totalSeconds.toLong())
    val (sunrise, sunset, estimatedSunset) = phoneHikeFinishSunTimes(timeline, lookup, finish, zone)
    val alerts =
        listOfNotNull(
            wetAlert(steps, at),
            steps
                .mapNotNull { step -> step.outlook?.windGustKilometersPerHour?.let { step to it } }
                .maxByOrNull { it.second }
                ?.takeIf { it.second >= PHONE_HIKE_GUST_ALERT_KMH }
                ?.let { (step, gust) -> PhoneHikeWeatherAlert.Gusts(gust, at(step), step.meters) },
            steps
                .mapNotNull { step -> step.outlook?.apparentTemperatureCelsius?.let { step to it } }
                .minByOrNull { it.second }
                ?.takeIf { it.second <= PHONE_HIKE_COLD_ALERT_CELSIUS }
                ?.let { (step, feels) -> PhoneHikeWeatherAlert.Cold(feels, at(step), step.meters) },
            sunset?.takeIf { finish.isAfter(it) }?.let(PhoneHikeWeatherAlert::AfterSunset),
            sunset
                ?.let { Duration.between(finish, it).toMinutes() }
                ?.takeIf { it in 0 until PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES }
                ?.let { PhoneHikeWeatherAlert.LowDaylight(sunset, it) },
        )
    return PhoneHikeWeatherSummary(alerts, sunrise, sunset, estimatedSunset)
}

private fun phoneHikeFinishSunTimes(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    finish: Instant,
    zone: ZoneId,
): Triple<Instant?, Instant?, Boolean> {
    val (forecastSunrise, forecastSunset) = routeEndSunTimes(timeline, lookup, finish, zone)
    val estimated =
        if (forecastSunrise == null || forecastSunset == null) {
            phoneHikeSolarTimes(
                timeline.atSeconds(timeline.totalSeconds).coordinate,
                finish.atZone(zone).toLocalDate(),
                zone,
            )
        } else {
            null
        }
    val sunrise = forecastSunrise ?: estimated?.first
    val sunset = forecastSunset ?: estimated?.second
    return Triple(sunrise, sunset, forecastSunset == null && sunset != null)
}

private fun wetAlert(
    steps: List<PhoneHikeWeatherStep>,
    at: (PhoneHikeWeatherStep) -> Instant,
): PhoneHikeWeatherAlert.Wet? {
    val wet = { step: PhoneHikeWeatherStep -> phoneHikeCondition(step.outlook?.weatherCode).isWet() }
    val first = steps.indexOfFirst(wet).takeIf { it >= 0 } ?: return null
    val run = steps.drop(first).takeWhile(wet)
    val worst =
        run
            .mapNotNull { phoneHikeCondition(it.outlook?.weatherCode) }
            .maxBy(PhoneHikeCondition::severity)
    return PhoneHikeWeatherAlert.Wet(worst, at(run.first()), at(run.last()), run.first().meters, run.last().meters)
}

/** Sunrise and sunset on the finish day at the route end. */
private fun routeEndSunTimes(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    finish: Instant,
    zone: ZoneId,
): Pair<Instant?, Instant?> {
    val sample = lookup.at(timeline.atSeconds(timeline.totalSeconds), finish, zone)?.sample ?: return null to null
    val sampleZone = sample.forecast.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
    val finishDate = finish.atZone(sampleZone).toLocalDate().toString()
    val day = sample.forecast.daily.firstOrNull { it.date == finishDate }
    val instant = { text: String? ->
        text?.let { runCatching { LocalDateTime.parse(it).atZone(sampleZone).toInstant() }.getOrNull() }
    }
    return instant(day?.sunriseIso8601) to instant(day?.sunsetIso8601)
}

private val wetConditions = setOf(PhoneHikeCondition.RAIN, PhoneHikeCondition.SNOW, PhoneHikeCondition.STORM)

private fun PhoneHikeCondition?.isWet(): Boolean = this in wetConditions

private fun PhoneHikeCondition.severity(): Int =
    when (this) {
        PhoneHikeCondition.CLEAR -> 0
        PhoneHikeCondition.CLOUDY -> 1
        PhoneHikeCondition.RAIN -> 2
        PhoneHikeCondition.SNOW -> 3
        PhoneHikeCondition.STORM -> 4
    }
