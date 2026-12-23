package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.abs
import kotlin.math.cos

/** A box in degrees. Only used by sources in Europe, so it never meets the date line. */
internal data class TrailBounds(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
) {
    fun contains(point: GeoPoint) = point.longitude in west..east && point.latitude in south..north
}

/** The searched area, wider by [marginMeters] on each side. */
internal fun TrailDiscoveryQuery.bounds(marginMeters: Double = 0.0): TrailBounds {
    val latitudeDelta = (radiusMeters + marginMeters) / METERS_PER_DEGREE
    val longitudeDelta = latitudeDelta / cos(Math.toRadians(center.latitude)).coerceAtLeast(0.001)
    return TrailBounds(
        west = center.longitude - longitudeDelta,
        south = center.latitude - latitudeDelta,
        east = center.longitude + longitudeDelta,
        north = center.latitude + latitudeDelta,
    )
}

/** A closed outline written as latitude and longitude in degrees, such as "47.05,9.48 47.06,9.68". */
internal fun trailOutline(points: String): List<GeoPoint> =
    points.split(' ').map { point ->
        val (latitude, longitude) = point.split(',').map(String::toDouble)
        GeoPoint(latitude, longitude)
    }

/** Whether the closed [outline] and the box share any ground. */
internal fun TrailBounds.touches(outline: List<GeoPoint>): Boolean {
    val center = GeoPoint((south + north) / 2, (west + east) / 2)
    return passedBy(outline) || outline.surrounds(center)
}

/** Whether any part of [line] is in the box. */
internal fun TrailBounds.passedBy(line: List<GeoPoint>): Boolean {
    val crossed = line.zipWithNext().any { (from, to) -> crosses(from, to) }
    return crossed || line.any(::contains)
}

/** Whether the straight way between two points enters the box. */
private fun TrailBounds.crosses(
    from: GeoPoint,
    to: GeoPoint,
): Boolean {
    val eastward = inside(from.longitude, to.longitude, west, east)
    val northward = inside(from.latitude, to.latitude, south, north)
    if (eastward == null || northward == null) return false
    return maxOf(eastward.start, northward.start, 0.0) <= minOf(eastward.endInclusive, northward.endInclusive, 1.0)
}

private fun inside(
    from: Double,
    to: Double,
    low: Double,
    high: Double,
): ClosedFloatingPointRange<Double>? {
    val step = to - from
    if (abs(step) < TINY_DEGREES) return if (from in low..high) 0.0..1.0 else null
    val first = (low - from) / step
    val second = (high - from) / step
    return minOf(first, second)..maxOf(first, second)
}

private fun List<GeoPoint>.surrounds(point: GeoPoint): Boolean =
    zipWithNext().count { (from, to) ->
        val passes = (from.latitude > point.latitude) != (to.latitude > point.latitude)
        val share = if (passes) (point.latitude - from.latitude) / (to.latitude - from.latitude) else 0.0
        passes && point.longitude < from.longitude + (to.longitude - from.longitude) * share
    } % 2 == 1

private const val METERS_PER_DEGREE = 111195.0
private const val TINY_DEGREES = 1e-12
