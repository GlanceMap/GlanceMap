package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope

/**
 * Snow can fall this far below the freezing level: MeteoSwiss puts the snow line commonly 200–400 m below the 0 °C
 * level, lower still in dry air, so the band shows where snow is possible rather than a sharp line.
 */
internal const val PHONE_HIKE_SNOW_BAND_METERS = 400.0

/** The band under the freezing level where snow is possible, clipped to the route's elevations. */
internal fun DrawScope.drawPhoneHikeSnowBand(
    chart: PhoneHikeWeatherChart,
    frame: PhoneHikeChartFrame,
    range: ClosedFloatingPointRange<Double>,
    color: Color,
) {
    val fill = color.copy(alpha = SNOW_BAND_ALPHA)
    chart.points.zipWithNext().forEach { (point, next) ->
        val level = point.freezingLevelMeters?.takeIf(Double::isFinite) ?: return@forEach
        val top = level.coerceAtMost(range.endInclusive)
        val bottom = (level - PHONE_HIKE_SNOW_BAND_METERS).coerceAtLeast(range.start)
        if (top <= bottom) return@forEach
        val left = frame.x(point.seconds)
        val y = frame.elevationY(top)
        drawRect(fill, Offset(left, y), Size(frame.x(next.seconds) - left, frame.elevationY(bottom) - y))
    }
}

private const val SNOW_BAND_ALPHA = .12f
