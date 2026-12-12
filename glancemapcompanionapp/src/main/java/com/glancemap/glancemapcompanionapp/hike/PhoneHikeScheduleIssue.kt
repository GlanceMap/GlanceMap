package com.glancemap.glancemapcompanionapp.hike

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Why a planned start cannot be matched with a forecast. */
internal sealed interface PhoneHikeScheduleIssue {
    /** The planned day is already over. */
    data object Past : PhoneHikeScheduleIssue

    /** The hike ends after the last loaded forecast hour, on [lastDay]. */
    data class BeyondForecast(
        val lastDay: LocalDate,
    ) : PhoneHikeScheduleIssue
}

/**
 * A start on an earlier day than today is reported first, because no forecast will ever cover it. Otherwise a
 * hike that ends after the loaded forecasts is reported with the last covered day.
 */
internal fun phoneHikeScheduleIssue(
    departure: Instant?,
    finish: Instant?,
    now: Instant,
    zone: ZoneId,
    samples: List<PhoneHikeWeatherSample>,
): PhoneHikeScheduleIssue? {
    if (departure == null || finish == null) return null
    val lastHour = samples.mapNotNull { it.lastForecastHour(zone) }.minOrNull()
    return if (departure.atZone(zone).toLocalDate() < now.atZone(zone).toLocalDate()) {
        PhoneHikeScheduleIssue.Past
    } else {
        lastHour?.takeIf { finish.isAfter(it.plusSeconds(HOUR_MATCH_SECONDS)) }?.let {
            PhoneHikeScheduleIssue.BeyondForecast(it.atZone(zone).toLocalDate())
        }
    }
}

private const val HOUR_MATCH_SECONDS = 90L * 60L

private fun PhoneHikeWeatherSample.lastForecastHour(fallbackZone: ZoneId): Instant? {
    val zone = forecast.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
    return forecast.hourly
        .mapNotNull { hour ->
            hour.timeIso8601?.let { runCatching { LocalDateTime.parse(it).atZone(zone).toInstant() }.getOrNull() }
        }.maxOrNull()
}

/**
 * Minutes of daylight left when the hike finishes; negative after sunset, null when sunset is unknown. A finish
 * before [sunrise] counts from sunrise, because the night before it is not daylight.
 */
internal fun phoneHikeDaylightMinutes(
    finish: Instant?,
    sunrise: Instant?,
    sunset: Instant?,
): Long? {
    if (finish == null || sunset == null) return null
    val from = sunrise?.takeIf { finish.isBefore(it) } ?: finish
    return Duration.between(from, sunset).toMinutes()
}

/**
 * The plan a route opens with: a start that is missing, or on a day already over, becomes [now] so the
 * forecast can cover it. A start later today or on a future day is the user's choice and is kept.
 */
internal fun phoneHikePlanStartingNow(
    plan: PhoneHikePlan,
    now: Instant,
    fallbackZone: ZoneId,
): PhoneHikePlan {
    val zone = plan.zoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallbackZone
    val today = now.atZone(zone)
    val departure = plan.departureInstant(zone)
    if (departure != null && departure.atZone(zone).toLocalDate() >= today.toLocalDate()) return plan
    return plan.copy(date = today.toLocalDate().toString(), startTime = today.toLocalTime().format(HIKE_TIME_FORMAT))
}
