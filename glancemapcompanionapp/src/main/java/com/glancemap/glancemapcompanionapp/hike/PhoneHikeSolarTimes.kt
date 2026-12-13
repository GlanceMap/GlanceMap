package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** Approximate sunrise and sunset at a flat horizon, from NOAA's fractional-year equations. */
internal fun phoneHikeSolarTimes(
    point: GeoPoint,
    date: LocalDate,
    zone: ZoneId,
): Pair<Instant?, Instant?> {
    fun events(day: LocalDate): Pair<Instant?, Instant?> {
        val gamma = 2.0 * PI / day.lengthOfYear() * (day.dayOfYear - 1)
        val equation =
            229.18 * (
                0.000075 + 0.001868 * cos(gamma) - 0.032077 * sin(gamma) -
                    0.014615 * cos(2 * gamma) - 0.040849 * sin(2 * gamma)
            )
        val declination =
            0.006918 - 0.399912 * cos(gamma) + 0.070257 * sin(gamma) -
                0.006758 * cos(2 * gamma) + 0.000907 * sin(2 * gamma) -
                0.002697 * cos(3 * gamma) + 0.00148 * sin(3 * gamma)
        val latitude = Math.toRadians(point.latitude)
        val denominator = cos(latitude) * cos(declination)
        val hourCos = cos(Math.toRadians(90.833)) / denominator - tan(latitude) * tan(declination)
        if (kotlin.math.abs(denominator) < 1e-12 || hourCos !in -1.0..1.0) return null to null
        val hourDegrees = Math.toDegrees(acos(hourCos))
        val noonMinutes = 720.0 - 4.0 * point.longitude - equation
        val midnight = day.atStartOfDay(ZoneOffset.UTC).toInstant()

        fun instant(minutes: Double) = midnight.plusSeconds((minutes * 60).toLong())
        return instant(noonMinutes - 4 * hourDegrees) to instant(noonMinutes + 4 * hourDegrees)
    }
    val candidates = (-1L..1L).map { events(date.plusDays(it)) }
    return candidates.mapNotNull { it.first }.firstOrNull { it.atZone(zone).toLocalDate() == date } to
        candidates.mapNotNull { it.second }.firstOrNull { it.atZone(zone).toLocalDate() == date }
}
