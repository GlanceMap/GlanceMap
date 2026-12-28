@file:Suppress("TooManyFunctions") // Splitting or renaming this file is a separate refactor.

package com.glancemap.glancemapcompanionapp.hike

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.ProfileEdgeAutoScrollEffect
import com.glancemap.glancemapcompanionapp.routes.TripProfileWindow
import com.glancemap.glancemapcompanionapp.routes.profileZoomActions
import com.glancemap.glancemapcompanionapp.routes.profileZoomLabels
import com.glancemap.glancemapcompanionapp.ui.theme.freezingLevel
import com.glancemap.glancemapcompanionapp.ui.theme.nightShade
import com.glancemap.glancemapcompanionapp.weather.weatherTemperature
import java.time.Instant
import java.time.ZoneId

private val LivePositionColor = Color(0xFF0284C7)
private val CursorColor = Color(0xFF7C3AED)

/** Dusk orange for the sunset line, apart from the cursor, live-position and checkpoint colours. */
private val SunsetColor = Color(0xFFE07A2F)

internal data class PhoneHikeGraphInputs(
    val model: PhoneHikeRouteModel,
    val plan: PhoneHikePlan,
    val timeline: PhoneHikeTimeline,
    val selectedSeconds: Double,
    val current: PhoneHikePosition?,
    val departure: Instant?,
    val zone: ZoneId,
    val metric: Boolean,
    val bands: List<PhoneHikeWeatherBand>,
    val weather: PhoneHikeWeatherChart? = null,
    val marks: List<PhoneHikeHourMark> = emptyList(),
    val sun: PhoneHikeSunTimes? = null,
    /** Text of the bubble at the cursor, one entry per line. */
    val cursorLines: List<String> = emptyList(),
    /** The loaded forecasts, read around the walk when the graph zooms out past it. */
    val lookup: PhoneHikeForecastLookup? = null,
    /** The freezing-level line, its label and markers; off unless the Weather setting turns it on. */
    val freezingLevel: Boolean = false,
    /** Set while playback is open: the cursor is its marker, and moving the cursor seeks. */
    val playback: PhoneHikeGraphPlayback? = null,
) {
    /** The planned time at which the sun sets, when that is during the activity. */
    val sunsetSeconds: Double?
        get() {
            val start = departure
            val sunset = sun?.sunset
            if (start == null || sunset == null) return null
            return (sunset.epochSecond - start.epochSecond).toDouble().takeIf { it > 0.0 && it < timeline.totalSeconds }
        }
}

private class GraphPaints(
    density: Float,
    label: Color,
    freezing: Color,
) {
    val label = paint(label, 10f * density)
    val freezing = paint(freezing, 10f * density)
    val centered = paint(label, 10f * density).apply { textAlign = Paint.Align.CENTER }
    val temperature = paint(label, 11f * density, bold = true).apply { textAlign = Paint.Align.CENTER }
    val checkpoint = paint(label, 10f * density, bold = true)
    val bubble = paint(label, 11f * density)

    private fun paint(
        color: Color,
        size: Float,
        bold: Boolean = false,
    ) = Paint().apply {
        this.color = color.toArgb()
        textSize = size
        isAntiAlias = true
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
}

private class GraphColors(
    scheme: ColorScheme,
) {
    val profile = scheme.primary
    val label = scheme.onSurfaceVariant
    val checkpoint = scheme.tertiary
    val surface = scheme.surface
    val night = scheme.nightShade
    val freezing = scheme.freezingLevel
    val bubble = scheme.inverseSurface
    val onBubble = scheme.inverseOnSurface
}

/**
 * The planned timeline as one graph: the elevation profile in front, the forecast behind it (sky tints,
 * night, rain bars, freezing level) and an hourly icon row on top. The whole hike fits the width; tap or
 * drag to move the cursor. Zoomed out past the walk, the loaded forecast around it shows without a profile.
 */
@Composable
internal fun PhoneHikeGraph(
    inputs: PhoneHikeGraphInputs,
    onInspect: (Double) -> Unit,
) {
    // Read here, so only the graph follows playback ten times a second.
    val playback = inputs.playback
    PhoneHikeGraphContent(inputs.withPlaybackCursor(), playback?.let { it::seek } ?: onInspect)
}

@Composable
private fun PhoneHikeGraphContent(
    inputs: PhoneHikeGraphInputs,
    onInspect: (Double) -> Unit,
) {
    val timeline = inputs.timeline
    val latestInspect by rememberUpdatedState(onInspect)
    val profileDescription = stringResource(R.string.hike_profile_description)
    val checkpoints = remember(inputs.model, inputs.plan.checkpoints) { inputs.model.orderedCheckpoints(inputs.plan) }
    val checkpointLabels = checkpoints.map { (checkpoint, _) -> checkpointLabel(checkpoint) }
    val points = remember(inputs.model, timeline) { phoneHikeProfilePoints(inputs.model, timeline) }
    val runs = remember(points) { phoneHikeProfileRuns(points) }
    val elevations = remember(points) { points.mapNotNull { it.elevation?.takeIf(Double::isFinite) } }
    val axis =
        remember(points, timeline, inputs.model) {
            PhoneHikeGraphAxis.of(points, timeline.totalSeconds, inputs.model.totalDistanceMeters)
        }
    val zoom = rememberPhoneHikeGraphZoom(axis)
    val totalLabel = hikeDistance(inputs.model.totalDistanceMeters, inputs.metric)
    val sunsetLabel = phoneHikeSunsetLabel(inputs.sun, inputs.zone)
    val colors = GraphColors(MaterialTheme.colorScheme)
    val zoomLabels = profileZoomLabels()
    zoom.onInspect = { latestInspect(it) }
    LaunchedEffect(zoom, inputs.selectedSeconds) { zoom.reveal(inputs.selectedSeconds) }
    ProfileEdgeAutoScrollEffect(zoom.edge)
    val around = rememberPhoneHikeForecastAround(inputs, zoom)
    Box(
        Modifier
            .fillMaxWidth()
            .height(GRAPH_HEIGHT)
            .testTag("hike-profile")
            .semantics {
                contentDescription = profileDescription
                progressBarRangeInfo =
                    ProgressBarRangeInfo(inputs.selectedSeconds.toFloat(), 0f..timeline.totalSeconds.toFloat())
                setProgress { value ->
                    latestInspect(value.toDouble().coerceIn(0.0, timeline.totalSeconds))
                    true
                }
                if (zoom.zoomable) {
                    profileZoomActions(zoomLabels, zoom.canZoomOut) { factor ->
                        zoom.zoomBy(factor, inputs.selectedSeconds)
                    }
                }
            }.phoneHikeTimelineGestures(zoom),
    ) {
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            val shape = GraphShape(runs, elevations, checkpoints, checkpointLabels)
            val shown = inputs.visibleIn(zoom.window, axis, around)
            val view = GraphView(zoom.window, axis, totalLabel, sunsetLabel)
            drawGraph(shown, shape.visibleIn(zoom.window), colors, view)
        }
        PhoneHikeGraphFitButton(zoom, fitPlace())
        if (elevations.isEmpty()) {
            Text(
                stringResource(R.string.hike_elevation_unavailable),
                Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun checkpointLabel(checkpoint: PhoneHikeCheckpoint): String =
    if (checkpoint.stopMinutes > 0) {
        "${checkpoint.name.take(16)} · ${stringResource(R.string.hike_stop_minutes, checkpoint.stopMinutes)}"
    } else {
        checkpoint.name.take(18)
    }

internal class GraphShape(
    val runs: List<List<PhoneHikeProfilePoint>>,
    val elevations: List<Double>,
    val checkpoints: List<Pair<PhoneHikeCheckpoint, PhoneHikePosition>>,
    val checkpointLabels: List<String>,
)

/** What part of the distance axis shows, how it maps to time, and the labels that need the app's language. */
private class GraphView(
    val window: TripProfileWindow,
    val axis: PhoneHikeGraphAxis,
    /** The route's total, as the last distance label. */
    val totalLabel: String,
    val sunsetLabel: String?,
)

private fun DrawScope.drawGraph(
    inputs: PhoneHikeGraphInputs,
    shape: GraphShape,
    colors: GraphColors,
    view: GraphView,
) {
    val timeline = inputs.timeline
    val window = view.window
    val paints = GraphPaints(density, colors.label, colors.freezing)
    val inset = PHONE_HIKE_GRAPH_INSET_DP.dp.toPx()
    val plotTop = PLOT_TOP.toPx()
    val profileTop = plotTop + 40.dp.toPx()
    val plotBottom = size.height - 20.dp.toPx()
    val minimum = shape.elevations.minOrNull() ?: 0.0
    val maximum = shape.elevations.maxOrNull() ?: minimum
    val heights =
        ElevationLineScale(
            lowest = minimum,
            highest = maximum.coerceAtLeast(minimum + 1.0),
            top = profileTop,
            bottom = plotBottom,
            lineWidth = PROFILE_STROKE.toPx(),
        )
    val frame =
        PhoneHikeChartFrame(
            horizontal = inset..(size.width - inset),
            top = plotTop,
            bottom = plotBottom,
            xAt = { meters -> inset + (size.width - 2 * inset) * window.fractionOf(meters).toFloat() },
            elevationY = heights::y,
            elevationRange = minimum.takeIf { shape.elevations.isNotEmpty() }?.rangeTo(maximum),
        ).apply { x = { seconds -> xAt(view.axis.metersAt(seconds)) } }
    clipRect(left = frame.left, right = frame.right) {
        drawPhoneHikeSky(inputs.bands, inputs.weather, frame, colors.night)
        drawPhoneHikeSunsetLine(inputs.sunsetSeconds, frame, SunsetColor, inputs.sun?.isSunsetEstimated == true)
        drawProfile(shape.runs, frame, colors.profile)
    }
    drawLine(colors.label.copy(alpha = .5f), Offset(frame.left, plotBottom), Offset(frame.right, plotBottom))
    inputs.weather?.takeIf { inputs.freezingLevel }?.let { chart ->
        drawFreezingLabel(chart, frame, inputs.metric, paints)
    }
    if (shape.elevations.isNotEmpty()) {
        val labelX = frame.left + 2.dp.toPx()
        val maxY = frame.elevationY(maximum) - 4.dp.toPx()
        nativeText(phoneHikeElevationText(maximum, inputs.metric), labelX, maxY, paints.label)
        nativeText(phoneHikeElevationText(minimum, inputs.metric), labelX, plotBottom - 4.dp.toPx(), paints.label)
    }
    drawCheckpoints(shape, frame, colors, paints)
    drawHourRow(inputs, frame, paints, colors.label)
    drawBottomAxis(inputs, frame, paints, colors.label, view)
    val cursorMeters = view.axis.metersAt(inputs.selectedSeconds)
    if (cursorMeters in window.startMeters..window.endMeters) drawCursor(inputs, frame, colors, paints)
    inputs.current?.let { drawLivePosition(it, frame, colors) }
}

/** Live position as a map-style location dot sitting on the profile, not a full-height bar like the cursor. */
private fun DrawScope.drawLivePosition(
    position: PhoneHikePosition,
    frame: PhoneHikeChartFrame,
    colors: GraphColors,
) {
    val x = frame.xAt(position.distanceMeters)
    val y =
        position.elevationMeters
            ?.takeIf { frame.elevationRange != null }
            ?.let(frame.elevationY) ?: frame.bottom
    val center = Offset(x, y)
    drawCircle(LivePositionColor.copy(alpha = .22f), 11.dp.toPx(), center)
    drawCircle(colors.surface, 7.dp.toPx(), center)
    drawCircle(LivePositionColor, 5.dp.toPx(), center)
}

private fun DrawScope.drawProfile(
    runs: List<List<PhoneHikeProfilePoint>>,
    frame: PhoneHikeChartFrame,
    color: Color,
) {
    runs.forEach { run ->
        val line = Path()
        run.forEachIndexed { index, point ->
            val offset = Offset(frame.xAt(point.distanceMeters), frame.elevationY(point.elevation!!))
            if (index == 0) line.moveTo(offset.x, offset.y) else line.lineTo(offset.x, offset.y)
        }
        val fill =
            Path().apply {
                addPath(line)
                lineTo(frame.xAt(run.last().distanceMeters), frame.bottom)
                lineTo(frame.xAt(run.first().distanceMeters), frame.bottom)
                close()
            }
        drawPath(fill, color.copy(alpha = .22f))
        drawPath(line, color, style = elevationLineStroke(PROFILE_STROKE.toPx()))
    }
}

private fun DrawScope.drawCheckpoints(
    shape: GraphShape,
    frame: PhoneHikeChartFrame,
    colors: GraphColors,
    paints: GraphPaints,
) {
    var lastLabelEnd = Float.NEGATIVE_INFINITY
    paints.checkpoint.color = colors.checkpoint.toArgb()
    shape.checkpoints.forEachIndexed { index, (_, point) ->
        val x = frame.xAt(point.distanceMeters)
        val y = point.elevationMeters?.takeIf { shape.elevations.isNotEmpty() }?.let(frame.elevationY) ?: frame.bottom
        drawLine(colors.checkpoint.copy(alpha = .6f), Offset(x, y), Offset(x, frame.bottom), 1.dp.toPx())
        drawCircle(colors.surface, 5.dp.toPx(), Offset(x, y))
        drawCircle(colors.checkpoint, 5.dp.toPx(), Offset(x, y), style = Stroke(2.dp.toPx()))
        val label = shape.checkpointLabels[index]
        val width = paints.checkpoint.measureText(label)
        val start = frame.labelStart(x, width)
        if (start > lastLabelEnd) {
            nativeText(label, start, y - 9.dp.toPx(), paints.checkpoint)
            lastLabelEnd = start + width + 8.dp.toPx()
        }
    }
}

/**
 * The forecast icons at the distance the plan reaches at their hour, each with its hour above and a faint dotted line
 * down into the plot. When the walk goes fast (a descent on a bike) an icon that would overlap the previous one is
 * left out, but its line stays, so the hours still show where they fall.
 */
private fun DrawScope.drawHourRow(
    inputs: PhoneHikeGraphInputs,
    frame: PhoneHikeChartFrame,
    paints: GraphPaints,
    lineColor: Color,
) {
    val iconSize = 20.dp.toPx()
    val gap = 4.dp.toPx()
    val dotted = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
    var lastEnd = Float.NEGATIVE_INFINITY
    inputs.marks.sortedBy { it.seconds }.forEach { mark ->
        val lineX = frame.x(mark.seconds)
        val line = lineColor.copy(alpha = .35f)
        drawLine(line, Offset(lineX, frame.top), Offset(lineX, frame.bottom), 1.dp.toPx(), pathEffect = dotted)
        val hour = phoneHikeTickText(mark, inputs.zone)
        val half = maxOf(iconSize, paints.centered.measureText(hour)) / 2f
        val x = lineX.coerceIn(frame.left + half, frame.right - half)
        if (x - half < lastEnd) return@forEach
        lastEnd = x + half + gap
        nativeText(hour, x, HOUR_BASELINE.toPx(), paints.centered)
        mark.symbol?.let { drawPhoneHikeSymbol(it, mark.night, Offset(x, ICON_CENTER.toPx()), iconSize) }
        mark.temperatureCelsius?.let { celsius ->
            paints.temperature.color = (if (celsius > 0.0) PhoneHikeWarmColor else PhoneHikeRainColor).toArgb()
            nativeText(weatherTemperature(celsius), x, TEMPERATURE_BASELINE.toPx(), paints.temperature)
        }
    }
}

private fun DrawScope.drawFreezingLabel(
    chart: PhoneHikeWeatherChart,
    frame: PhoneHikeChartFrame,
    metric: Boolean,
    paints: GraphPaints,
) {
    val lines = drawPhoneHikeFreezingLevel(chart, frame, Color(paints.freezing.color)) ?: return
    val zero = weatherTemperature(0.0, withUnit = true)
    val textHeight = paints.freezing.textSize
    lines.outside.forEach { (x, above) ->
        val text = "$zero ${if (above) "↑" else "↓"}"
        val left = (x + 2.dp.toPx()).coerceIn(frame.left, frame.right - paints.freezing.measureText(text))
        val y = if (above) frame.top + textHeight + 2.dp.toPx() else frame.bottom - 3.dp.toPx()
        nativeText(text, left, y, paints.freezing)
    }
    val (start, level) = lines.start ?: return
    val text = "$zero · ${phoneHikeElevationText(level, metric)}"
    val x = (start.x + 3.dp.toPx()).coerceAtMost(frame.right - paints.freezing.measureText(text))
    // Near the top the label would meet the highest-point label or the edge, so it goes under the line there.
    val topLabel = frame.elevationRange?.let { frame.elevationY(it.endInclusive) } ?: frame.top
    val under = start.y - textHeight < topLabel + 2.dp.toPx()
    nativeText(text, x, if (under) start.y + textHeight + 2.dp.toPx() else start.y - 3.dp.toPx(), paints.freezing)
}

/**
 * Round distances along the bottom (the total at the end), and the sunset time in orange where it falls when it does
 * not cover a distance. Past the walk there are no distances; the hours above the icons tell the time there.
 */
private fun DrawScope.drawBottomAxis(
    inputs: PhoneHikeGraphInputs,
    frame: PhoneHikeChartFrame,
    paints: GraphPaints,
    tickColor: Color,
    view: GraphView,
) {
    val baseline = size.height - 6.dp.toPx()
    val window = view.window
    val range = window.startMeters..window.endMeters
    val ticks = phoneHikeDistanceTicks(range, view.axis.totalMeters, inputs.metric, view.totalLabel)
    val taken = drawPhoneHikeDistanceAxis(ticks, frame, baseline, paints.label, tickColor)
    val x = inputs.sunsetSeconds?.let(frame.x)
    val text = view.sunsetLabel
    if (text != null && x != null && x in frame.left..frame.right) drawSunsetLabel(text, x, baseline, taken, paints)
}

/** The sunset time in orange under its line, unless a distance label is there. */
private fun DrawScope.drawSunsetLabel(
    text: String,
    x: Float,
    baseline: Float,
    taken: List<ClosedFloatingPointRange<Float>>,
    paints: GraphPaints,
) {
    val width = 12.dp.toPx() + paints.label.measureText(text)
    val left = PHONE_HIKE_GRAPH_INSET_DP.dp.toPx()
    val start = (x - width / 2f).coerceIn(left, (size.width - left - width).coerceAtLeast(left))
    if (taken.any { it.start < start + width && start < it.endInclusive }) return
    val moon = Offset(start + 5.dp.toPx(), baseline - 4.dp.toPx())
    drawPhoneHikeSymbol(PhoneHikeSymbol.CLEAR, night = true, moon, 12.dp.toPx())
    val labelColor = paints.label.color
    paints.label.color = SunsetColor.toArgb()
    nativeText(text, start + 12.dp.toPx(), baseline, paints.label)
    paints.label.color = labelColor
}

private fun DrawScope.drawCursor(
    inputs: PhoneHikeGraphInputs,
    frame: PhoneHikeChartFrame,
    colors: GraphColors,
    paints: GraphPaints,
) {
    val x = frame.x(inputs.selectedSeconds)
    drawLine(CursorColor, Offset(x, frame.top), Offset(x, frame.bottom), 1.5.dp.toPx())
    inputs.timeline
        .atSeconds(inputs.selectedSeconds)
        .elevationMeters
        ?.takeIf { frame.elevationRange != null }
        ?.let { elevation ->
            val center = Offset(x, frame.elevationY(elevation))
            drawCircle(colors.surface, 6.dp.toPx(), center)
            drawCircle(CursorColor, 4.5.dp.toPx(), center)
        }
    if (inputs.cursorLines.isEmpty()) return
    paints.bubble.color = colors.onBubble.toArgb()
    val padding = 8.dp.toPx()
    val lineHeight = 14.dp.toPx()
    val width = inputs.cursorLines.maxOf { paints.bubble.measureText(it) } + padding * 2
    val height = lineHeight * inputs.cursorLines.size + padding
    val left = (x - width / 2f).coerceIn(frame.left, (frame.right - width).coerceAtLeast(frame.left))
    val top = frame.top + 2.dp.toPx()
    drawRoundRect(colors.bubble, Offset(left, top), Size(width, height), CornerRadius(8.dp.toPx()))
    inputs.cursorLines.forEachIndexed { index, line ->
        nativeText(line, left + padding, top + padding / 2f + lineHeight * (index + 1) - 3.dp.toPx(), paints.bubble)
    }
}

/** The hour sits above each icon and the temperature under it; the plot starts below. */
private val HOUR_BASELINE = 10.dp
private val ICON_CENTER = 23.dp
private val TEMPERATURE_BASELINE = 46.dp
private val PLOT_TOP = 50.dp
private val PROFILE_STROKE = 2.5.dp

/** The fit button sits bottom left, above the distance axis (20 dp) and the lowest altitude label. */
private val FIT_START = PHONE_HIKE_GRAPH_INSET_DP.dp
private val FIT_BOTTOM = 34.dp

private fun BoxScope.fitPlace() = Modifier.align(Alignment.BottomStart).padding(start = FIT_START, bottom = FIT_BOTTOM)

private val GRAPH_HEIGHT = 206.dp

private fun DrawScope.nativeText(
    text: String,
    x: Float,
    y: Float,
    paint: Paint,
) = drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
