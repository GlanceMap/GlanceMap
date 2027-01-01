package com.glancemap.glancemapcompanionapp.map.gpx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.DisplayMetrics
import kotlin.math.roundToInt

/**
 * Draws GPX direction chevrons: a black open "V" pointing along the track with a thin light outline,
 * so it reads on every track colour, dark ones included. Offline arrows are drawn straight onto the map
 * frame; online ones use [createPhoneGpxArrowIconBitmap]. Reuses one path and two paints.
 */
internal class PhoneGpxArrowPainter(
    private val density: Float,
) {
    private val path = Path()
    private val outlinePaint = strokePaint(OUTLINE_COLOR)
    private val fillPaint = strokePaint(Color.BLACK)
    private var halfDepth = 0f
    private var halfSpan = 0f
    private var stroke = 0f
    private var outlineStroke = 0f

    /** Starts a batch of chevrons of [style], drawn at [scale] times their size. */
    fun begin(
        style: PhoneGpxArrowStyle,
        scale: Float,
    ) {
        path.rewind()
        halfDepth = style.depthDp * density * scale / 2f
        halfSpan = style.armHalfSpanDp * density * scale
        stroke = style.strokeDp * density * scale
        outlineStroke = stroke + 2f * OUTLINE_DP * density * scale
    }

    /** Adds a chevron centred on ([x], [y]) pointing along the unit vector ([unitX], [unitY]). */
    fun add(
        x: Float,
        y: Float,
        unitX: Float,
        unitY: Float,
    ) {
        val baseX = x - unitX * halfDepth
        val baseY = y - unitY * halfDepth
        // The normal (-unitY, unitX) points across the line.
        path.moveTo(baseX - unitY * halfSpan, baseY + unitX * halfSpan)
        path.lineTo(x + unitX * halfDepth, y + unitY * halfDepth)
        path.lineTo(baseX + unitY * halfSpan, baseY - unitX * halfSpan)
    }

    /** Draws the chevrons added since [begin], at [alpha] (0-255). */
    fun draw(
        canvas: Canvas,
        alpha: Int,
    ) {
        if (path.isEmpty) return
        outlinePaint.strokeWidth = outlineStroke
        outlinePaint.alpha = Color.alpha(OUTLINE_COLOR) * alpha / FULL_ALPHA
        fillPaint.strokeWidth = stroke
        fillPaint.alpha = alpha
        canvas.drawPath(path, outlinePaint)
        canvas.drawPath(path, fillPaint)
    }

    private fun strokePaint(color: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
}

/**
 * The online map's chevron icon, pointing right (the map turns it along the line), at the largest
 * arrow size; each track scales it down to its own [PhoneGpxArrowStyle]. The map reads the bitmap's
 * density as its pixel ratio, so 1 dp here is 1 dp on screen.
 */
internal fun createPhoneGpxArrowIconBitmap(density: Float): Bitmap {
    val style = phoneGpxArrowStyle(PHONE_GPX_ARROW_MAX_WIDTH_DP)
    val padding = (style.strokeDp / 2f + OUTLINE_DP + 1f) * density
    val width = (style.depthDp * density + 2f * padding).toInt()
    val height = (style.widthDp * density + 2f * padding).toInt()
    // Centred, so the chevron's centre sits on the line where the map anchors the icon.
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        bitmap.density = (density * DisplayMetrics.DENSITY_DEFAULT).roundToInt()
        PhoneGpxArrowPainter(density).apply {
            begin(style, 1f)
            add(width / 2f, height / 2f, 1f, 0f)
            draw(Canvas(bitmap), FULL_ALPHA)
        }
    }
}

/** The arrow alpha (0-255) for a track drawn at [opacityPercent]. */
internal fun phoneGpxArrowAlpha(opacityPercent: Int): Int = FULL_ALPHA * opacityPercent.coerceIn(0, 100) / 100

private const val OUTLINE_DP = 0.75f
private const val OUTLINE_COLOR = 0xCCFFFFFF.toInt()
private const val FULL_ALPHA = 255
