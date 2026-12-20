package com.glancemap.glancemapcompanionapp.hike

import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneClockFormat
import java.text.NumberFormat
import java.time.ZoneId
import kotlin.math.ceil

/** A label on the graph's distance axis, at [meters] along the route. */
internal data class PhoneHikeGraphTick(
    val meters: Double,
    val label: String,
)

internal const val METERS_PER_KILOMETER = 1_000.0
internal const val METERS_PER_MILE = 1_609.344
private const val MAX_DISTANCE_INTERVALS = 5
private val NICE_DISTANCE_STEPS = listOf(0.1, 0.2, 0.25, 0.5, 1.0, 2.0, 2.5, 5.0, 10.0, 20.0, 25.0, 50.0, 100.0)

/**
 * Round distances (in km or miles) inside [fromUnits]..[toUnits] of a route [totalUnits] long, at most about five
 * intervals across the view, with 0 when it shows and the total at the end when it shows; a round mark too close to
 * the total gives way to it.
 */
internal fun phoneHikeDistanceSteps(
    fromUnits: Double,
    toUnits: Double,
    totalUnits: Double,
): List<Double> {
    val from = fromUnits.coerceIn(0.0, totalUnits.coerceAtLeast(0.0))
    val to = toUnits.coerceIn(0.0, totalUnits.coerceAtLeast(0.0))
    if (totalUnits <= 0.0 || to <= from) return emptyList()
    val step = NICE_DISTANCE_STEPS.firstOrNull { (to - from) / it <= MAX_DISTANCE_INTERVALS } ?: ((to - from) / 4)
    val first = ceil(from / step - EPSILON).toLong()
    val showsTotal = totalUnits <= to + EPSILON
    val round =
        generateSequence(first) { it + 1 }
            .map { it * step }
            .takeWhile { it <= to + EPSILON }
            .filter { !showsTotal || it < totalUnits - step / 2 }
            .toList()
    return if (showsTotal) round + totalUnits else round
}

private const val EPSILON = 1e-9

/** The distance ticks of [window] metres: numbers alone, the unit only on the total. */
internal fun phoneHikeDistanceTicks(
    window: ClosedFloatingPointRange<Double>,
    totalMeters: Double,
    metric: Boolean,
    totalLabel: String,
): List<PhoneHikeGraphTick> {
    val unit = if (metric) METERS_PER_KILOMETER else METERS_PER_MILE
    val totalUnits = totalMeters / unit
    val number = NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
    return phoneHikeDistanceSteps(window.start / unit, window.endInclusive / unit, totalUnits).map { units ->
        val label = if (units == totalUnits) totalLabel else number.format(units)
        PhoneHikeGraphTick(units * unit, label)
    }
}

/**
 * Distance marks along the bottom of the plot. Drawn from the end backwards so the total always shows and a crowded
 * round mark gives way to it. Returns the spans they use, so the sunset label can keep clear of them.
 */
internal fun DrawScope.drawPhoneHikeDistanceAxis(
    ticks: List<PhoneHikeGraphTick>,
    frame: PhoneHikeChartFrame,
    baseline: Float,
    paint: Paint,
    tickColor: Color,
): List<ClosedFloatingPointRange<Float>> {
    val gap = 8.dp.toPx()
    var nextEnd = Float.POSITIVE_INFINITY
    val taken = mutableListOf<ClosedFloatingPointRange<Float>>()
    ticks.asReversed().forEach { tick ->
        val x = frame.xAt(tick.meters)
        val width = paint.measureText(tick.label)
        val start = (x - width / 2f).coerceIn(frame.left, frame.right - width)
        if (start + width + gap <= nextEnd) {
            drawLine(tickColor.copy(alpha = .5f), Offset(x, frame.bottom), Offset(x, frame.bottom + 3.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText(tick.label, start, baseline, paint)
            nextEnd = start
            taken += (start - gap / 2f)..(start + width + gap / 2f)
        }
    }
    return taken
}

/**
 * A full-height line at sunset when it falls during the activity, so the switch to night stands out. A calculated
 * sunset is dashed.
 */
internal fun DrawScope.drawPhoneHikeSunsetLine(
    seconds: Double?,
    frame: PhoneHikeChartFrame,
    color: Color,
    isEstimated: Boolean,
) {
    if (seconds == null) return
    val x = frame.x(seconds)
    val dash = floatArrayOf(6.dp.toPx(), 4.dp.toPx()).takeIf { isEstimated }?.let(PathEffect::dashPathEffect)
    drawLine(color, Offset(x, 0f), Offset(x, frame.bottom), 2.dp.toPx(), pathEffect = dash)
}

/** The sunset time under its line, marked when it is calculated. */
@Composable
internal fun phoneHikeSunsetLabel(
    sun: PhoneHikeSunTimes?,
    zone: ZoneId,
): String? {
    val time = sun?.sunset?.atZone(zone)?.format(PhoneClockFormat.time) ?: return null
    return if (sun.isSunsetEstimated) stringResource(R.string.hike_estimated_short, time) else time
}
