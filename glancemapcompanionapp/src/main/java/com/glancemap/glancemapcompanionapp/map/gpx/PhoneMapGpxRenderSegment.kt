package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.buildCumulativeDistancesMeters
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.geo.initialBearingDegrees
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

internal data class PhoneMapGpxRenderSegment(
    val points: List<GeoPoint>,
    val colorArgb: Int,
    /** The line width as a share of the track width; direction arrows are drawn thinner than the track. */
    val widthScale: Float = 1f,
)

internal fun List<PhoneMapRouteSegment>.toPhoneMapGpxRenderSegments(
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxRenderSegment> {
    val trackSegments =
        flatMap { segment ->
            when {
                segment.isGap -> listOf(PhoneMapGpxRenderSegment(segment.points, PHONE_MAP_GPX_GAP_COLOR_ARGB))
                settings.colorMode == PhoneMapGpxColorMode.ELEVATION -> segment.toElevationRenderSegments()
                else -> listOf(PhoneMapGpxRenderSegment(segment.points, settings.trackColorArgb))
            }
        }
    if (!settings.directionArrowsEnabled) return trackSegments

    return trackSegments +
        filterNot(PhoneMapRouteSegment::isGap).flatMap { segment ->
            segment.toDirectionArrowSegments(settings.trackWidth)
        }
}

private fun PhoneMapRouteSegment.toElevationRenderSegments(): List<PhoneMapGpxRenderSegment> {
    if (points.size < 2) return emptyList()

    val result = mutableListOf<PhoneMapGpxRenderSegment>()
    var currentColor: Int? = null
    var currentPoints = mutableListOf<GeoPoint>()

    fun flush() {
        val color = currentColor
        if (color != null && currentPoints.size >= 2) {
            result += PhoneMapGpxRenderSegment(currentPoints.toList(), color)
        }
        currentColor = null
        currentPoints = mutableListOf()
    }

    for (index in 1..points.lastIndex) {
        val from = points[index - 1]
        val to = points[index]
        val color = elevationSegmentColor(elevationAt(index - 1), elevationAt(index), from, to)
        if (color != currentColor) {
            flush()
            currentColor = color
            currentPoints = mutableListOf(from, to)
        } else {
            currentPoints += to
        }
    }
    flush()
    return result
}

private fun PhoneMapRouteSegment.toDirectionArrowSegments(trackWidth: Float): List<PhoneMapGpxRenderSegment> =
    if (points.size < 2) {
        emptyList()
    } else {
        val cumulative = buildCumulativeDistancesMeters(points)
        val totalDistance = cumulative.lastOrNull() ?: 0.0
        if (totalDistance < DIRECTION_ARROW_FIRST_DISTANCE_METERS) {
            emptyList()
        } else {
            buildDirectionArrowSegments(points, cumulative, totalDistance, directionArrowLengthMeters(trackWidth))
        }
    }

private fun buildDirectionArrowSegments(
    points: List<GeoPoint>,
    cumulative: List<Double>,
    totalDistance: Double,
    armLengthMeters: Double,
): List<PhoneMapGpxRenderSegment> {
    val arrows = mutableListOf<PhoneMapGpxRenderSegment>()
    var distance = DIRECTION_ARROW_FIRST_DISTANCE_METERS
    while (distance < totalDistance && arrows.size < MAX_DIRECTION_ARROWS_PER_SEGMENT) {
        val center = pointAtDistance(points, cumulative, distance)
        val before =
            pointAtDistance(
                points,
                cumulative,
                (distance - DIRECTION_ARROW_HEADING_SAMPLE_METERS).coerceAtLeast(0.0),
            )
        val after =
            pointAtDistance(
                points,
                cumulative,
                (distance + DIRECTION_ARROW_HEADING_SAMPLE_METERS).coerceAtMost(totalDistance),
            )
        val heading = initialBearingDegrees(before, after)
        val leftBase =
            destination(
                center,
                heading + 180.0 - DIRECTION_ARROW_ARM_ANGLE_DEGREES,
                armLengthMeters,
            )
        val tip = destination(center, heading, armLengthMeters)
        val rightBase =
            destination(
                center,
                heading + 180.0 + DIRECTION_ARROW_ARM_ANGLE_DEGREES,
                armLengthMeters,
            )
        arrows +=
            PhoneMapGpxRenderSegment(
                listOf(leftBase, tip, rightBase),
                DIRECTION_ARROW_COLOR_ARGB,
                widthScale = DIRECTION_ARROW_WIDTH_SCALE,
            )
        distance += DIRECTION_ARROW_SPACING_METERS
    }
    return arrows
}

private fun elevationSegmentColor(
    fromElevation: Double?,
    toElevation: Double?,
    from: GeoPoint,
    to: GeoPoint,
): Int {
    val gradePercent =
        if (fromElevation == null || toElevation == null) {
            null
        } else {
            val distanceMeters = haversineDistanceMeters(from, to)
            if (distanceMeters > 0.0) ((toElevation - fromElevation) / distanceMeters) * 100.0 else null
        }
    return when {
        gradePercent == null -> rgbColor(217, 227, 234)
        gradePercent >= 8.0 -> rgbColor(255, 138, 60)
        gradePercent >= 2.0 -> rgbColor(255, 200, 87)
        gradePercent <= -8.0 -> rgbColor(59, 130, 246)
        gradePercent <= -2.0 -> rgbColor(115, 194, 251)
        else -> rgbColor(217, 227, 234)
    }
}

private fun PhoneMapRouteSegment.elevationAt(index: Int): Double? = elevationMeters.getOrNull(index)

private fun pointAtDistance(
    points: List<GeoPoint>,
    cumulative: List<Double>,
    distance: Double,
): GeoPoint {
    val index =
        cumulative
            .indexOfFirst { value -> value >= distance }
            .takeIf { it > 0 }
            ?: cumulative.lastIndex
    if (index <= 0) return points.first()
    val startDistance = cumulative[index - 1]
    val segmentDistance = (cumulative[index] - startDistance).coerceAtLeast(0.001)
    val fraction = ((distance - startDistance) / segmentDistance).coerceIn(0.0, 1.0)
    val start = points[index - 1]
    val end = points[index]
    return GeoPoint(
        latitude = start.latitude + (end.latitude - start.latitude) * fraction,
        longitude = start.longitude + (end.longitude - start.longitude) * fraction,
    )
}

private fun destination(
    origin: GeoPoint,
    bearingDegrees: Double,
    distanceMeters: Double,
): GeoPoint {
    val radiusMeters = 6_371_000.0
    val angularDistance = distanceMeters / radiusMeters
    val bearing = Math.toRadians(bearingDegrees)
    val latitude = Math.toRadians(origin.latitude)
    val longitude = Math.toRadians(origin.longitude)
    val destinationLatitude =
        asin(
            sin(latitude) * cos(angularDistance) +
                cos(latitude) * sin(angularDistance) * cos(bearing),
        )
    val destinationLongitude =
        longitude +
            atan2(
                sin(bearing) * sin(angularDistance) * cos(latitude),
                cos(angularDistance) - sin(latitude) * sin(destinationLatitude),
            )
    return GeoPoint(
        latitude = Math.toDegrees(destinationLatitude),
        longitude = ((Math.toDegrees(destinationLongitude) + 540.0) % 360.0) - 180.0,
    )
}

private fun rgbColor(
    red: Int,
    green: Int,
    blue: Int,
): Int = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

private const val DIRECTION_ARROW_SPACING_METERS = 180.0
private const val DIRECTION_ARROW_FIRST_DISTANCE_METERS = 90.0
private const val DIRECTION_ARROW_HEADING_SAMPLE_METERS = 12.0

/**
 * Arm (and tip) length of the chevron, in metres, for a track drawn [trackWidth] wide: arrows follow the line
 * width, so a thin line gets small arrows. The default 8-wide track gets 3.6 m arms (about 6.4 m long and
 * 4.6 m wide); the earlier fixed 5 m chevron looked too large on thin lines.
 */
internal fun directionArrowLengthMeters(trackWidth: Float): Double = trackWidth * DIRECTION_ARROW_METERS_PER_TRACK_WIDTH

private const val DIRECTION_ARROW_METERS_PER_TRACK_WIDTH = 0.45

/** Arrows at the full track width merge into blobs on a thick selected stage. */
internal const val DIRECTION_ARROW_WIDTH_SCALE = 0.3f
private const val DIRECTION_ARROW_ARM_ANGLE_DEGREES = 40.0
private const val MAX_DIRECTION_ARROWS_PER_SEGMENT = 36
internal const val DIRECTION_ARROW_COLOR_ARGB = 0xFFFFFFFF.toInt()
internal const val PHONE_MAP_GPX_GAP_COLOR_ARGB = 0xFF9E9E9E.toInt()
