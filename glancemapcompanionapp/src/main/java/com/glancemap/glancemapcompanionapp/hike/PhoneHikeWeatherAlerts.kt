package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.weather.WeatherLevel
import com.glancemap.glancemapcompanionapp.weather.stormRisk
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Gusts at or above this speed are flagged in the Hike weather warnings. */
internal const val PHONE_HIKE_GUST_ALERT_KMH = 50.0

/** Feels-like temperatures at or below this value are flagged in the Hike weather warnings. */
internal const val PHONE_HIKE_COLD_ALERT_CELSIUS = 0.0

/** Finishing with less daylight than this before sunset is flagged in the Hike weather warnings. */
internal const val PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES = 60L

/** Free-air wind at the 700 hPa level at or above this speed is flagged for exposed ridges. */
internal const val PHONE_HIKE_RIDGE_WIND_ALERT_KMH = 50.0

/**
 * The 700 hPa wind (about 3000 m) only stands for the trail where it comes within this height of that level: lower
 * down, the valley and slope winds decide.
 */
internal const val PHONE_HIKE_RIDGE_WIND_REACH_METERS = 1_000.0

/** Below this rain chance a wet stretch reads "possible" rather than "likely". */
internal const val PHONE_HIKE_WET_LIKELY_PERCENT = 40.0

internal sealed interface PhoneHikeWeatherAlert {
    /** First continuous stretch of rain, snow or storm along the planned timeline. */
    data class Wet(
        val condition: PhoneHikeCondition,
        val start: Instant,
        val end: Instant,
        val startMeters: Double,
        val endMeters: Double,
        /** The highest rain chance over the stretch, when the forecast gives one. */
        val chancePercent: Double? = null,
    ) : PhoneHikeWeatherAlert

    /**
     * When storms could build during the walk, as whole hours: storm timing and place are only known to within
     * hours, so a window is shown rather than a moment. [likely] for a storm in the forecast or a lot of storm
     * energy (CAPE), otherwise possible.
     */
    data class Storms(
        val start: Instant,
        val end: Instant,
        val likely: Boolean,
    ) : PhoneHikeWeatherAlert

    /** Strong wind higher up, where the trail is exposed: the 700 hPa wind, which the 10 m wind under-reads. */
    data class RidgeWind(
        val kilometersPerHour: Double,
        val at: Instant,
        val meters: Double,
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
        /** Calculated on the phone rather than given by the forecast. */
        val isEstimated: Boolean = false,
    ) : PhoneHikeWeatherAlert

    /** The finish is before sunset, but with less than [PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES] to spare. */
    data class LowDaylight(
        val sunset: Instant,
        val minutesLeft: Long,
        val isEstimated: Boolean = false,
    ) : PhoneHikeWeatherAlert
}

internal data class PhoneHikeWeatherSummary(
    val alerts: List<PhoneHikeWeatherAlert>,
    /** Sunrise on the finish day at the route end, when the forecast provides it. */
    val sunrise: Instant?,
    /** Sunset on the finish day at the route end, when the forecast provides it. */
    val sunset: Instant?,
    /** Whole days from now to the departure: further ahead, the forecast shows less detail and says so. */
    val leadDays: Long = 0L,
    /** The walk the warnings' times and places are worded against ("the whole way", "at the finish"). */
    val walk: PhoneHikeAlertWalk? = null,
)

/**
 * Scans the planned timeline with the same nearest-sample/nearest-hour lookup as the profile bands and
 * summarises what a hiker should know before leaving. Returns null without a departure time. It uses only the
 * forecast's own sun times, as Best start does; [phoneHikeSunTimes] adds the calculated ones for the panel.
 */
internal fun phoneHikeWeatherSummary(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    departure: Instant?,
    zone: ZoneId,
    now: Instant = Instant.now(),
): PhoneHikeWeatherSummary? {
    val steps = departure?.let { phoneHikeWeatherSteps(timeline, lookup, it, zone) }.orEmpty()
    if (departure == null || steps.isEmpty()) return null
    val at = { step: PhoneHikeWeatherStep -> departure.plusSeconds(step.seconds.toLong()) }
    val finish = departure.plusSeconds(timeline.totalSeconds.toLong())
    val (sunrise, sunset) = phoneHikeForecastSunTimes(timeline, lookup, finish, zone)
    val alerts =
        listOfNotNull(
            stormAlert(steps, at, zone),
            wetAlert(steps, at),
            ridgeWindAlert(steps, at),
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
            phoneHikeDaylightAlert(finish, sunset),
        )
    val walk = PhoneHikeAlertWalk(departure, finish, timeline.atSeconds(timeline.totalSeconds).distanceMeters)
    return PhoneHikeWeatherSummary(alerts, sunrise, sunset, Duration.between(now, departure).toDays(), walk)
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
    val chance = run.mapNotNull { it.outlook?.precipitationProbabilityPercent?.takeIf(Double::isFinite) }.maxOrNull()
    return PhoneHikeWeatherAlert.Wet(
        worst,
        at(run.first()),
        at(run.last()),
        run.first().meters,
        run.last().meters,
        chance,
    )
}

/** From the first to the last moment of the walk with a medium or high storm risk, widened to whole hours. */
private fun stormAlert(
    steps: List<PhoneHikeWeatherStep>,
    at: (PhoneHikeWeatherStep) -> Instant,
    zone: ZoneId,
): PhoneHikeWeatherAlert.Storms? {
    val risky =
        steps.mapNotNull { step ->
            step.outlook
                ?.stormRisk()
                ?.takeIf { it != WeatherLevel.LOW }
                ?.let { step to it }
        }
    if (risky.isEmpty()) return null
    val start = at(risky.first().first).atZone(zone).truncatedTo(ChronoUnit.HOURS)
    val lastMoment = at(risky.last().first).atZone(zone)
    val end = lastMoment.truncatedTo(ChronoUnit.HOURS).let { if (it == lastMoment) it else it.plusHours(1) }
    val likely = risky.any { it.second == WeatherLevel.HIGH }
    return PhoneHikeWeatherAlert.Storms(start.toInstant(), end.toInstant(), likely)
}

/** The strongest 700 hPa wind where the trail comes near that level, when it is strong enough to matter. */
private fun ridgeWindAlert(
    steps: List<PhoneHikeWeatherStep>,
    at: (PhoneHikeWeatherStep) -> Instant,
): PhoneHikeWeatherAlert.RidgeWind? =
    steps
        .mapNotNull { step -> step.ridgeWindKilometersPerHour()?.let { step to it } }
        .maxByOrNull { it.second }
        ?.takeIf { it.second >= PHONE_HIKE_RIDGE_WIND_ALERT_KMH }
        ?.let { (step, wind) -> PhoneHikeWeatherAlert.RidgeWind(wind, at(step), step.meters) }

private fun PhoneHikeWeatherStep.ridgeWindKilometersPerHour(): Double? {
    val upper = outlook?.upper
    val level = upper?.heightMeters?.takeIf(Double::isFinite)
    val trail = elevationMeters?.takeIf(Double::isFinite)
    val near = level != null && trail != null && trail >= level - PHONE_HIKE_RIDGE_WIND_REACH_METERS
    return upper?.windSpeedKilometersPerHour?.takeIf { near && it.isFinite() }
}

/** The forecast's sunrise and sunset on the finish day at the route end. */
internal fun phoneHikeForecastSunTimes(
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
