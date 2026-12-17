package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.R
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Sunrise and sunset on the finish day at the route end. The forecast's times are used where it has them; the rest
 * are calculated on the phone and marked, because they ignore the terrain.
 */
internal data class PhoneHikeSunTimes(
    val finish: Instant,
    val sunrise: Instant?,
    val sunset: Instant?,
    val isSunriseEstimated: Boolean = false,
    val isSunsetEstimated: Boolean = false,
) {
    /** Null after sunset, or without a known sunset. */
    val daylightLeft: PhoneHikeDaylight?
        get() =
            phoneHikeDaylightMinutes(finish, sunrise, sunset)?.takeIf { it > 0 }?.let { minutes ->
                val countsFromSunrise = sunrise != null && finish.isBefore(sunrise)
                PhoneHikeDaylight(minutes, isSunsetEstimated || (isSunriseEstimated && countsFromSunrise))
            }

    /** The warning a calculated sunset gives. One from the forecast is already among the weather's warnings. */
    val estimatedAlert: PhoneHikeWeatherAlert?
        get() = if (isSunsetEstimated) phoneHikeDaylightAlert(finish, sunset, isEstimated = true) else null
}

internal data class PhoneHikeDaylight(
    val minutes: Long,
    val isEstimated: Boolean,
)

/** Needs a departure, but no forecast. */
internal fun phoneHikeSunTimes(
    timeline: PhoneHikeTimeline,
    lookup: PhoneHikeForecastLookup,
    departure: Instant?,
    zone: ZoneId,
): PhoneHikeSunTimes? {
    val finish = departure?.plusSeconds(timeline.totalSeconds.toLong()) ?: return null
    val (sunrise, sunset) = phoneHikeForecastSunTimes(timeline, lookup, finish, zone)
    val (solarSunrise, solarSunset) =
        if (sunrise != null && sunset != null) {
            null to null
        } else {
            val end = timeline.atSeconds(timeline.totalSeconds).coordinate
            phoneHikeSolarTimes(end, finish.atZone(zone).toLocalDate(), zone)
        }
    return PhoneHikeSunTimes(
        finish = finish,
        sunrise = sunrise ?: solarSunrise,
        sunset = sunset ?: solarSunset,
        isSunriseEstimated = sunrise == null && solarSunrise != null,
        isSunsetEstimated = sunset == null && solarSunset != null,
    )
}

/** A finish after sunset, or with less than [PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES] before it. */
internal fun phoneHikeDaylightAlert(
    finish: Instant,
    sunset: Instant?,
    isEstimated: Boolean = false,
): PhoneHikeWeatherAlert? {
    val minutes = sunset?.let { Duration.between(finish, it).toMinutes() }
    return when {
        sunset == null || minutes == null -> null
        finish.isAfter(sunset) -> PhoneHikeWeatherAlert.AfterSunset(sunset, isEstimated)
        minutes < PHONE_HIKE_DAYLIGHT_MARGIN_MINUTES ->
            PhoneHikeWeatherAlert.LowDaylight(sunset, minutes, isEstimated)
        else -> null
    }
}

internal val PhoneHikeWeatherAlert.AfterSunset.textRes: Int
    get() = if (isEstimated) R.string.hike_alert_after_sunset_estimated else R.string.hike_alert_after_sunset

internal val PhoneHikeWeatherAlert.LowDaylight.textRes: Int
    get() = if (isEstimated) R.string.hike_alert_low_daylight_estimated else R.string.hike_alert_low_daylight

internal val PhoneHikeSunTimes.shareTextRes: Int
    get() = if (isSunsetEstimated) R.string.hike_share_sunset_estimated else R.string.hike_share_sunset
