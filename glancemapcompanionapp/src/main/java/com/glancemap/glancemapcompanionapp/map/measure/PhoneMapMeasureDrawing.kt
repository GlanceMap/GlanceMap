package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.atan2

/**
 * The measurement as a triangle, each value on the part it measures: degrees in the angle, percent along the line,
 * the height difference on the upright side, the distance below. It is steeper for a steeper slope, in the steps of
 * [PhoneMapMeasureStep], and turns around when B is lower than A. Screen readers skip it: the row above says the same.
 */
@Composable
internal fun PhoneMapMeasureDrawing(texts: PhoneMapMeasureTexts) {
    val density = LocalDensity.current
    // The row above follows any text size; here the labels stop growing before they would cover each other.
    val capped = Density(density.density, density.fontScale.coerceAtMost(MAX_FONT_SCALE))
    CompositionLocalProvider(LocalDensity provides capped) {
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
        val colors =
            MeasureDrawingColors(
                text = MaterialTheme.colorScheme.onSurface,
                line = MaterialTheme.colorScheme.primary,
                fill = MaterialTheme.colorScheme.secondaryContainer,
                guide = MaterialTheme.colorScheme.outline,
            )
        val widest = remember(capped, style) { MeasureWidestWidths() }
        val height = 56.dp + with(capped) { style.lineHeight.toDp() } * 2
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clearAndSetSemantics { testTag = "map-measure-drawing" },
        ) {
            val labels = MeasureDrawingLabels(measurer, style, texts, widest)
            when (val shape = texts.shape) {
                PhoneMapMeasureShape.Unknown -> drawLevel(labels, colors, known = false)
                PhoneMapMeasureShape.Level -> drawLevel(labels, colors, known = true)
                is PhoneMapMeasureShape.Slope -> drawSlope(labels, colors, shape)
            }
        }
    }
}

private data class MeasureDrawingColors(
    val text: Color,
    val line: Color,
    val fill: Color,
    val guide: Color,
)

private class MeasureDrawingLabels(
    measurer: TextMeasurer,
    style: TextStyle,
    texts: PhoneMapMeasureTexts,
    widest: MeasureWidestWidths,
) {
    val first = measurer.measure("A ${texts.first}", style, maxLines = 1)
    val second = measurer.measure("B ${texts.second}", style, maxLines = 1)
    val distance = measurer.measure(texts.distance, style, maxLines = 1)
    val difference = measurer.measure(texts.difference, style, maxLines = 1)
    val percent = measurer.measure(texts.percent, style, maxLines = 1)
    val degrees = measurer.measure(texts.degrees, style, maxLines = 1)
    val slope = measurer.measure("${texts.percent} · ${texts.degrees}", style, maxLines = 1)

    /** The known ones of height difference, percent and degrees, for the plain line. */
    val summary =
        measurer.measure(
            listOf(texts.difference, texts.percent, texts.degrees).filter { it != MEASURE_UNKNOWN }.joinToString(" · "),
            style,
            maxLines = 1,
        )

    /** The room kept for the labels the triangle is placed around: it does not move when a value loses a digit. */
    private val room = widest.widen(listOf(first, second, difference, degrees).map { it.size.width })
    val firstRoom get() = room[0]
    val secondRoom get() = room[1]
    val differenceRoom get() = room[2]
    val degreesRoom get() = room[3]
}

/** A slope of 0%: a plain line between A and B. Dashed when a height is not known, so it does not look flat. */
private fun DrawScope.drawLevel(
    labels: MeasureDrawingLabels,
    colors: MeasureDrawingColors,
    known: Boolean,
) {
    val inset = END_RADIUS.toPx()
    val y = size.height / 2
    val gap = LABEL_GAP.toPx() + inset
    val dash = DASH.toPx() * 2
    val effect = if (known) null else PathEffect.dashPathEffect(floatArrayOf(dash, dash))
    drawLine(colors.line, Offset(inset, y), Offset(size.width - inset, y), LINE_WIDTH.toPx(), pathEffect = effect)
    drawCircle(colors.line, inset, Offset(inset, y))
    drawCircle(colors.line, inset, Offset(size.width - inset, y))
    val top = y - gap - labels.first.size.height
    drawText(labels.first, colors.text, Offset(0f, top))
    drawText(labels.second, colors.text, Offset(size.width - labels.second.size.width, top))
    drawText(labels.summary, colors.line, Offset((size.width - labels.summary.size.width) / 2, top))
    drawText(labels.distance, colors.text, Offset((size.width - labels.distance.size.width) / 2, y + gap))
}

private fun DrawScope.drawSlope(
    labels: MeasureDrawingLabels,
    colors: MeasureDrawingColors,
    shape: PhoneMapMeasureShape.Slope,
) {
    val inset = END_RADIUS.toPx()
    val gap = LABEL_GAP.toPx()
    val textHeight = labels.first.size.height
    // The low point's label is beside it and the height difference beside the upright side; the triangle has the rest.
    val lowSpace = (if (shape.climbs) labels.firstRoom else labels.secondRoom) + gap + inset
    val space = size.width - lowSpace - labels.differenceRoom - gap * 2
    val width = space * shape.step.widthPart
    val left = lowSpace + (space - width) / 2
    val fullHeight = size.height - (textHeight + gap) * 2 - inset
    val height = fullHeight * shape.step.heightPart
    // A gentle slope sits in the middle of the drawing instead of leaving all the room above it.
    val bottom = size.height - textHeight - gap - (fullHeight - height) / 2
    val triangle = MeasureTriangle(left, left + width, bottom - height, bottom)
    // Everything is laid out as a climb; for a descent only the x positions turn around.
    val x: (Float) -> Float = { if (shape.climbs) it else size.width - it }
    val arcRadius = triangle.arcRadiusFor(labels.degreesRoom, labels.degrees.size.height, gap)
    drawTriangle(triangle, colors, x)
    arcRadius?.let { drawAngle(triangle, it, colors, x) }
    drawEndLabels(triangle, labels, colors, shape.climbs)
    drawSlopeLabels(triangle, labels, colors, shape.climbs, arcRadius)
}

private data class MeasureTriangle(
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
) {
    val width get() = right - left
    val height get() = bottom - top

    /** How steep the triangle is drawn, in degrees. */
    val angle get() = Math.toDegrees(atan2(height, width).toDouble()).toFloat()

    fun lineY(x: Float) = bottom - height * ((x - left) / width)

    /** Where the angle's arc goes so the degrees fit between it and the upright side, or null when they do not. */
    fun arcRadiusFor(
        labelWidth: Int,
        labelHeight: Int,
        gap: Float,
    ): Float? {
        val start = (width * ARC_POSITION + gap).coerceAtMost(width - labelWidth - gap)
        val fits = start > gap * 2 && height * start / width >= labelHeight * LABEL_FIT
        return (start - gap).takeIf { fits }
    }
}

private fun DrawScope.drawTriangle(
    triangle: MeasureTriangle,
    colors: MeasureDrawingColors,
    x: (Float) -> Float,
) {
    val low = Offset(x(triangle.left), triangle.bottom)
    val high = Offset(x(triangle.right), triangle.top)
    val corner = Offset(x(triangle.right), triangle.bottom)
    val shape =
        Path().apply {
            moveTo(low.x, low.y)
            lineTo(high.x, high.y)
            lineTo(corner.x, corner.y)
            close()
        }
    drawPath(shape, colors.fill)
    val dashes = PathEffect.dashPathEffect(floatArrayOf(DASH.toPx(), DASH.toPx()))
    drawLine(colors.guide, low, corner, GUIDE_WIDTH.toPx(), pathEffect = dashes)
    drawLine(colors.guide, corner, high, GUIDE_WIDTH.toPx(), pathEffect = dashes)
    drawLine(colors.line, low, high, LINE_WIDTH.toPx())
    drawCircle(colors.line, END_RADIUS.toPx(), low)
    drawCircle(colors.line, END_RADIUS.toPx(), high)
}

private fun DrawScope.drawAngle(
    triangle: MeasureTriangle,
    radius: Float,
    colors: MeasureDrawingColors,
    x: (Float) -> Float,
) {
    val low = Offset(x(triangle.left), triangle.bottom)
    drawArc(
        color = colors.line,
        startAngle = if (low.x < x(triangle.right)) -triangle.angle else HALF_TURN,
        sweepAngle = triangle.angle,
        useCenter = false,
        topLeft = Offset(low.x - radius, low.y - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(GUIDE_WIDTH.toPx()),
    )
}

/** Draws [label] around the middle of its text, turned around with the triangle for a descent. */
private fun DrawScope.drawLabel(
    label: TextLayoutResult,
    color: Color,
    middle: Float,
    top: Float,
    climbs: Boolean,
) {
    val x = if (climbs) middle else size.width - middle
    drawText(label, color, Offset(x - label.size.width / 2f, top))
}

/** The heights of A and B, the height difference and the distance. */
private fun DrawScope.drawEndLabels(
    triangle: MeasureTriangle,
    labels: MeasureDrawingLabels,
    colors: MeasureDrawingColors,
    climbs: Boolean,
) {
    val gap = LABEL_GAP.toPx()
    val inset = END_RADIUS.toPx()
    val low = if (climbs) labels.first else labels.second
    val high = if (climbs) labels.second else labels.first
    val lowMiddle = triangle.left - inset - gap - low.size.width / 2f
    drawLabel(low, colors.text, lowMiddle, triangle.bottom - low.size.height / 2f, climbs)
    // Starts just before the high point, so it stays clear of the percent on the line.
    val highRoom = if (climbs) labels.secondRoom else labels.firstRoom
    val highMiddle = (triangle.right - inset * 2).coerceAtMost(size.width - highRoom) + high.size.width / 2f
    drawLabel(high, colors.text, highMiddle, triangle.top - inset - gap - high.size.height, climbs)
    val difference = labels.difference
    val differenceTop = (triangle.top + triangle.bottom - difference.size.height) / 2 + gap
    drawLabel(difference, colors.line, triangle.right + gap + difference.size.width / 2f, differenceTop, climbs)
    drawLabel(labels.distance, colors.text, (triangle.left + triangle.right) / 2, triangle.bottom + gap, climbs)
}

/** Percent along the line and degrees in the angle, or both along the line when the angle is too small for them. */
private fun DrawScope.drawSlopeLabels(
    triangle: MeasureTriangle,
    labels: MeasureDrawingLabels,
    colors: MeasureDrawingColors,
    climbs: Boolean,
    arcRadius: Float?,
) {
    val gap = LABEL_GAP.toPx()
    val onLine = if (arcRadius == null) labels.slope else labels.percent
    val middle = triangle.left + triangle.width * LINE_LABEL_POSITION
    val lineY = triangle.lineY(middle)
    val pivot = Offset(if (climbs) middle else size.width - middle, lineY)
    rotate(if (climbs) -triangle.angle else triangle.angle, pivot) {
        drawLabel(onLine, colors.line, middle, lineY - gap / 2 - onLine.size.height, climbs)
    }
    if (arcRadius != null) {
        val degrees = labels.degrees
        val degreesMiddle = triangle.left + arcRadius + gap + degrees.size.width / 2f
        drawLabel(degrees, colors.line, degreesMiddle, triangle.bottom - degrees.size.height, climbs)
    }
}

private const val MAX_FONT_SCALE = 1.3f
private const val HALF_TURN = 180f
private const val ARC_POSITION = 0.58f
private const val LINE_LABEL_POSITION = 0.48f

/** The digits are a little lower than their text box. */
private const val LABEL_FIT = 0.95f
private val LABEL_GAP = 5.dp
private val END_RADIUS = 4.dp
private val LINE_WIDTH = 2.5.dp
private val GUIDE_WIDTH = 1.5.dp
private val DASH = 3.dp
