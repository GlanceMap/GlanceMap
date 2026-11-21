package com.glancemap.glancemapcompanionapp.hike

import android.graphics.Paint
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import java.time.Instant

/** A label placed on the graph at a point of the planned timeline. */
internal data class PhoneHikeGraphTick(
    val seconds: Double,
    val label: String,
)

private const val METERS_PER_KILOMETER = 1_000.0
private const val METERS_PER_MILE = 1_609.344
private const val MAX_DISTANCE_TICKS = 4
private val NICE_DISTANCE_STEPS = listOf(0.5, 1.0, 2.0, 5.0, 10.0, 20.0, 50.0)

/**
 * Round distances along the route plus the total at the end, placed at the time the plan reaches them.
 * The graph runs in time, so stops and slow climbs spread these marks unevenly.
 */
@Composable
internal fun phoneHikeDistanceTicks(
    model: PhoneHikeRouteModel,
    timeline: PhoneHikeTimeline,
    metric: Boolean,
): List<PhoneHikeGraphTick> {
    val unit = if (metric) METERS_PER_KILOMETER else METERS_PER_MILE
    val placed =
        remember(model, timeline, unit) {
            phoneHikeDistanceSteps(model.totalDistanceMeters / unit).mapNotNull { units ->
                model.atDistance(units * unit)?.let { units * unit to timeline.secondsAt(it) }
            }
        }
    return placed.map { (meters, seconds) -> PhoneHikeGraphTick(seconds, hikeDistance(meters, metric)) }
}

/** Evenly spaced round distances (at most [maxTicks]) that stay clear of the end, then the total itself. */
internal fun phoneHikeDistanceSteps(
    totalUnits: Double,
    maxTicks: Int = MAX_DISTANCE_TICKS,
): List<Double> {
    if (totalUnits <= 0.0) return emptyList()
    val step = NICE_DISTANCE_STEPS.firstOrNull { totalUnits / it <= maxTicks + 1 } ?: (totalUnits / maxTicks)
    val inner = (1..maxTicks).map { it * step }.filter { it < totalUnits - step / 2 }
    return inner + totalUnits
}

/**
 * Distance marks just inside the top of the plot. Drawn from the end backwards so the total always shows
 * and a crowded round mark gives way to it.
 */
internal fun DrawScope.drawPhoneHikeDistanceAxis(
    ticks: List<PhoneHikeGraphTick>,
    frame: PhoneHikeChartFrame,
    paint: Paint,
    tickColor: Color,
) {
    val baseline = frame.top + 13.dp.toPx()
    val gap = 8.dp.toPx()
    var nextEnd = Float.POSITIVE_INFINITY
    ticks.asReversed().forEach { tick ->
        val x = frame.x(tick.seconds)
        val width = paint.measureText(tick.label)
        val start = (x - width / 2f).coerceIn(frame.left, frame.right - width)
        if (start + width + gap <= nextEnd) {
            drawLine(tickColor.copy(alpha = .5f), Offset(x, frame.top), Offset(x, frame.top + 3.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText(tick.label, start, baseline, paint)
            nextEnd = start
        }
    }
}

/**
 * Departure at the bottom left and arrival at the bottom right of the time axis. Returns the spans they
 * use so hourly labels can keep clear of them.
 */
internal fun DrawScope.drawPhoneHikeTimeAnchors(
    departure: String,
    finish: String,
    frame: PhoneHikeChartFrame,
    baseline: Float,
    paint: Paint,
): List<ClosedFloatingPointRange<Float>> {
    val margin = 4.dp.toPx()
    val departureWidth = paint.measureText(departure)
    val finishStart = frame.right - paint.measureText(finish)
    drawContext.canvas.nativeCanvas.drawText(departure, frame.left, baseline, paint)
    if (finishStart > frame.left + departureWidth + margin) {
        drawContext.canvas.nativeCanvas.drawText(finish, finishStart, baseline, paint)
    }
    return listOf(
        (frame.left - margin)..(frame.left + departureWidth + margin),
        (finishStart - margin)..(frame.right + margin),
    )
}

/** A full-height line at sunset when it falls during the activity, so the switch to night stands out. */
internal fun DrawScope.drawPhoneHikeSunsetLine(
    departure: Instant?,
    sunset: Instant?,
    totalSeconds: Double,
    frame: PhoneHikeChartFrame,
    color: Color,
) {
    if (departure == null || sunset == null) return
    val seconds = (sunset.epochSecond - departure.epochSecond).toDouble()
    if (seconds <= 0.0 || seconds >= totalSeconds) return
    val x = frame.x(seconds)
    drawLine(color, Offset(x, 0f), Offset(x, frame.bottom), 2.dp.toPx())
}
