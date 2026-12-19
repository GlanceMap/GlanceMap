package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters

internal data class PhoneMapGpxRenderSegment(
    val points: List<GeoPoint>,
    val colorArgb: Int,
)

/** The coloured lines of a route; direction arrows go above them in screen space ([phoneGpxDirectionArrowRuns]). */
internal fun List<PhoneMapRouteSegment>.toPhoneMapGpxRenderSegments(
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxRenderSegment> =
    flatMap { segment ->
        when {
            segment.isGap -> listOf(PhoneMapGpxRenderSegment(segment.points, PHONE_MAP_GPX_GAP_COLOR_ARGB))
            settings.colorMode == PhoneMapGpxColorMode.ELEVATION -> segment.toElevationRenderSegments()
            else -> listOf(PhoneMapGpxRenderSegment(segment.points, settings.trackColorArgb))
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

private fun rgbColor(
    red: Int,
    green: Int,
    blue: Int,
): Int = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue

internal const val PHONE_MAP_GPX_GAP_COLOR_ARGB = 0xFF9E9E9E.toInt()
