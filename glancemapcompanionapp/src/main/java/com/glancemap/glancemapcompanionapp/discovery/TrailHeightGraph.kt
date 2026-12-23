package com.glancemap.glancemapcompanionapp.discovery

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeChartFrame
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGraphTick
import com.glancemap.glancemapcompanionapp.hike.drawPhoneHikeDistanceAxis
import com.glancemap.glancemapcompanionapp.hike.hikeDistance
import com.glancemap.glancemapcompanionapp.hike.phoneHikeDistanceTicks
import com.glancemap.glancemapcompanionapp.hike.phoneHikeElevationText
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.ceil
import kotlin.math.floor

/** Round heights in metres, lowest first, that hold the whole trail between the first and the last. */
internal fun trailHeightMarks(
    lowest: Double,
    highest: Double,
    isMetric: Boolean,
): List<Double> {
    val unit = if (isMetric) 1.0 else METERS_PER_FOOT
    val low = lowest / unit
    val high = maxOf(highest / unit, low + 1.0)
    val step = HEIGHT_STEPS.firstOrNull { ceil(high / it) - floor(low / it) <= MAX_INTERVALS } ?: HEIGHT_STEPS.last()
    return (floor(low / step).toInt()..ceil(high / step).toInt()).map { it * step * unit }
}

/** The trail's heights with the Activity graph's line and distance axis, and round heights at the left. */
@Composable
internal fun TrailHeightGraph(
    profile: TrailRouteProfile,
    isMetric: Boolean,
) {
    val total = profile.totalDistanceMeters
    val totalLabel = hikeDistance(total, isMetric)
    val drawing =
        remember(profile, isMetric, totalLabel) {
            val heights = profile.points.map { checkNotNull(it.elevationMeters) }
            val marks = trailHeightMarks(heights.min(), heights.max(), isMetric)
            TrailHeightDrawing(
                points = profile.cumulativeDistanceMeters.zip(heights),
                totalMeters = total,
                marks = marks.map { it to phoneHikeElevationText(it, isMetric) },
                ticks = phoneHikeDistanceTicks(0.0..total, total, isMetric, totalLabel),
            )
        }
    val description = stringResource(R.string.trails_profile)
    val line = MaterialTheme.colorScheme.primary
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(
        Modifier.fillMaxWidth().height(GRAPH_HEIGHT).semantics {
            contentDescription = description
            role = Role.Image
        },
    ) { drawTrailHeights(drawing, line, label) }
}

private class TrailHeightDrawing(
    /** Distance along the trail and height, in metres. */
    val points: List<Pair<Double, Double>>,
    val totalMeters: Double,
    val marks: List<Pair<Double, String>>,
    val ticks: List<PhoneHikeGraphTick>,
)

private fun DrawScope.drawTrailHeights(
    drawing: TrailHeightDrawing,
    line: Color,
    label: Color,
) {
    val paint =
        Paint().apply {
            color = label.toArgb()
            textSize = 11.sp.toPx()
            isAntiAlias = true
        }
    val left = drawing.marks.maxOf { paint.measureText(it.second) } + 6.dp.toPx()
    val top = paint.textSize / 2f
    val bottom = size.height - 20.dp.toPx()
    val lowest = drawing.marks.first().first
    val span = drawing.marks.last().first - lowest
    val frame =
        PhoneHikeChartFrame(
            horizontal = left..size.width,
            top = top,
            bottom = bottom,
            xAt = { meters -> left + (size.width - left) * (meters / drawing.totalMeters).toFloat() },
            elevationY = { height -> bottom - (bottom - top) * ((height - lowest) / span).toFloat() },
            elevationRange = null,
        )
    drawing.marks.forEach { (height, text) ->
        val y = frame.elevationY(height)
        drawLine(label.copy(alpha = .2f), Offset(left, y), Offset(size.width, y))
        val start = left - 6.dp.toPx() - paint.measureText(text)
        drawContext.canvas.nativeCanvas.drawText(text, start, y + paint.textSize * .35f, paint)
    }
    val outline = Path()
    drawing.points.forEachIndexed { index, (meters, height) ->
        val x = frame.xAt(meters)
        val y = frame.elevationY(height)
        if (index == 0) outline.moveTo(x, y) else outline.lineTo(x, y)
    }
    val fill =
        Path().apply {
            addPath(outline)
            lineTo(frame.right, bottom)
            lineTo(left, bottom)
            close()
        }
    drawPath(fill, line.copy(alpha = .22f))
    drawPath(outline, line, style = Stroke(2.5.dp.toPx(), join = StrokeJoin.Round))
    drawPhoneHikeDistanceAxis(drawing.ticks, frame, size.height - 4.dp.toPx(), paint, label)
}

private val GRAPH_HEIGHT = 120.dp
private const val METERS_PER_FOOT = 0.3048
private const val MAX_INTERVALS = 3

/** The first step also keeps a nearly flat trail nearly flat. */
private val HEIGHT_STEPS = listOf(25.0, 50.0, 100.0, 200.0, 250.0, 500.0, 1_000.0, 2_000.0, 5_000.0, 10_000.0)
