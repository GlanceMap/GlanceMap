package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** The sun's centre when its upper edge touches a flat horizon, with average refraction. */
private const val HORIZON_ZENITH_DEGREES = 90.833
private const val SECONDS_PER_DEGREE = 240.0

/**
 * A zone further than this from the sun's own time is not the route's. Real zones stay within about 3 hours of it.
 */
private const val MAXIMUM_ZONE_DIFFERENCE_HOURS = 3.5

/**
 * Approximate sunrise and sunset at a flat horizon, from NOAA's fractional-year equations: the pair around the noon
 * of [date]. In a far northern or southern summer that sunset can fall after midnight. Both are null when the sun
 * does not cross the horizon, and when [zone] cannot be the one at [point].
 */
internal fun phoneHikeSolarTimes(
    point: GeoPoint,
    date: LocalDate,
    zone: ZoneId,
): Pair<Instant?, Instant?> {
    val day =
        (-1L..1L)
            .map { solarDay(point, date.plusDays(it)) }
            .firstOrNull { it.noon.atZone(zone).toLocalDate() == date }
            ?.takeIf { isZoneNear(point, it.noon, zone) }
    val half = day?.halfDaySeconds ?: return null to null
    return day.noon.minusSeconds(half) to day.noon.plusSeconds(half)
}

private class SolarDay(
    val noon: Instant,
    /** From sunrise to noon, and from noon to sunset. */
    val halfDaySeconds: Long?,
)

private fun solarDay(
    point: GeoPoint,
    day: LocalDate,
): SolarDay {
    val gamma = 2.0 * PI / day.lengthOfYear() * (day.dayOfYear - 1)
    val equationMinutes =
        229.18 * (
            0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
                0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma)
        )
    val declination =
        0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) -
            0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma) -
            0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
    val latitude = Math.toRadians(point.latitude)
    val hourCos =
        cos(Math.toRadians(HORIZON_ZENITH_DEGREES)) / (cos(latitude) * cos(declination)) -
            tan(latitude) * tan(declination)
    val noonSeconds = 43_200.0 - point.longitude * SECONDS_PER_DEGREE - equationMinutes * 60.0
    return SolarDay(
        noon = day.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds(noonSeconds.toLong()),
        halfDaySeconds =
            hourCos.takeIf { it in -1.0..1.0 }?.let { (Math.toDegrees(acos(it)) * SECONDS_PER_DEGREE).toLong() },
    )
}

/** Without a forecast the plan's zone falls back to the phone's, which is wrong for a route planned far away. */
private fun isZoneNear(
    point: GeoPoint,
    at: Instant,
    zone: ZoneId,
): Boolean {
    val zoneHours = zone.rules.getOffset(at).totalSeconds / 3_600.0
    val difference = abs(zoneHours - point.longitude / 15.0)
    return minOf(difference, 24.0 - difference) <= MAXIMUM_ZONE_DIFFERENCE_HOURS
}
