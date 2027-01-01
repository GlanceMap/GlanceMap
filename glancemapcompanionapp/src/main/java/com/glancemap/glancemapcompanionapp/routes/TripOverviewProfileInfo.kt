package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.weather.weatherHeight

// The trip profile's reading aids: elevation guides, the selected day's high point and the day numbers.

/** The trip's lowest and highest elevation, for the two faint guides; null when the GPX has no elevation. */
internal fun List<TripOverviewProfileStage>.elevationRange(): ClosedFloatingPointRange<Double>? {
    val elevations = flatMap { stage -> stage.points.mapNotNull { it.second } }
    val low = elevations.minOrNull() ?: return null
    return low..(elevations.maxOrNull() ?: low)
}

/** A day's highest point as trip distance and elevation; null when the day has no elevation. */
internal fun TripOverviewProfileStage.highPoint(): Pair<Double, Double>? {
    val withElevation = points.mapNotNull { (distance, elevation) -> elevation?.let { distance to it } }
    return withElevation.maxByOrNull { it.second }
}

/** Two faint dashed lines at the trip's lowest and highest elevation, each with its altitude at the left. */
internal fun DrawScope.drawElevationGuides(
    profile: List<TripOverviewProfileStage>,
    window: TripProfileWindow,
    colors: TripProfileColors,
    text: TextMeasurer,
) {
    val range = profile.elevationRange()?.takeIf { it.endInclusive > it.start } ?: return
    val scale = TripProfileScale(this, profile, window)
    val dash = PathEffect.dashPathEffect(floatArrayOf(GUIDE_DASH.toPx(), GUIDE_DASH.toPx()))
    listOf(range.endInclusive, range.start).forEach { elevation ->
        val y = scale.y(elevation)
        drawLine(colors.baseline, Offset(0f, y), Offset(size.width, y), pathEffect = dash)
        val label = text.measure(weatherHeight(elevation), colors.labelStyle.copy(color = colors.label))
        val labelTop = (y - label.size.height - 1f).coerceAtLeast(0f)
        drawRect(colors.marker, Offset(0f, labelTop), Size(label.size.width + 4f, label.size.height.toFloat()))
        drawText(label, topLeft = Offset(2f, labelTop))
    }
}

/** The selected day's highest point: a small triangle above the line with its altitude. */
internal fun DrawScope.drawSelectedHighPoint(
    profile: List<TripOverviewProfileStage>,
    window: TripProfileWindow,
    selectedDayId: String?,
    colors: TripProfileColors,
    text: TextMeasurer,
) {
    val stage = profile.firstOrNull { it.dayId == selectedDayId }
    val (distance, elevation) = stage?.highPoint() ?: return
    val scale = TripProfileScale(this, profile, window)
    val x = scale.x(distance)
    if (x < 0f || x > size.width) return
    val tip = scale.y(elevation) - HIGH_POINT_GAP.toPx()
    val half = HIGH_POINT_SIZE.toPx() / 2f
    val triangle =
        Path().apply {
            moveTo(x, tip)
            lineTo(x - half, tip - half * 2f)
            lineTo(x + half, tip - half * 2f)
            close()
        }
    val color = Color(stage.colorArgb)
    drawPath(triangle, color)
    val label = text.measure(weatherHeight(elevation), colors.labelStyle.copy(color = colors.selectedLabel))
    val left = (x - label.size.width / 2f).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f))
    val labelTop = (tip - half * 2f - label.size.height).coerceAtLeast(0f)
    drawText(label, topLeft = Offset(left, labelTop))
}

/** "D1", "D2"… centred under each day's stretch; the selected day in full colour, the others muted. */
private fun DrawScope.drawDayLabels(
    profile: List<TripOverviewProfileStage>,
    window: TripProfileWindow,
    selectedDayId: String?,
    colors: TripProfileColors,
    text: TextMeasurer,
) {
    val scale = TripProfileScale(this, profile, window)
    profile.forEach { stage ->
        val start = scale.x(stage.startMeters).coerceAtLeast(0f)
        val end = scale.x(stage.endMeters).coerceAtMost(size.width)
        val selected = stage.dayId == selectedDayId
        val style =
            colors.labelStyle.copy(
                color = if (selected) colors.selectedLabel else colors.label,
                fontWeight = if (selected) FontWeight.Bold else null,
            )
        val label = text.measure("D${stage.dayNumber}", style)
        // A stretch too narrow for its label stays unlabelled rather than overlapping its neighbours.
        if (end - start < label.size.width + DAY_LABEL_GAP.toPx()) return@forEach
        drawText(label, topLeft = Offset((start + end - label.size.width) / 2f, 0f))
    }
}

/** Day numbers under each day's stretch, following the profile's zoom and pan. */
@Composable
internal fun TripOverviewDayLabels(
    profile: List<TripOverviewProfileStage>,
    window: TripProfileWindow,
    selectedDayId: String?,
    colors: TripProfileColors,
    text: TextMeasurer,
) {
    Canvas(Modifier.fillMaxWidth().height(DAY_LABEL_HEIGHT).clipToBounds()) {
        drawDayLabels(profile, window, selectedDayId, colors, text)
    }
}

private val DAY_LABEL_HEIGHT = 16.dp
private val DAY_LABEL_GAP = 4.dp
private val GUIDE_DASH = 3.dp
private val HIGH_POINT_SIZE = 7.dp
private val HIGH_POINT_GAP = 3.dp
