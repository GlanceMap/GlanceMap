package com.glancemap.glancemapcompanionapp.map.overlays

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface

/** A small unlabelled route point; both renderers keep it at this size on screen. */
internal fun createPhoneMapDotBitmap(
    fillArgb: Int,
    strokeArgb: Int,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap = createPhoneMapDiscBitmap(fillArgb, strokeArgb, DOT_DIAMETER_DP, density)

/** A labelled point, such as A, B, or a route's last point number. */
internal fun createPhoneMapCircleMarkerBitmap(
    colorArgb: Int,
    label: String,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap =
    createPhoneMapDiscBitmap(colorArgb, Color.WHITE, LABELLED_DISC_DIAMETER_DP, density).also { bitmap ->
        drawDiscLabel(bitmap, label, density)
    }

/** Start and end in one point: the left half in the start's colour, the right half in the end's. */
internal fun createPhoneMapSplitMarkerBitmap(
    startArgb: Int,
    endArgb: Int,
    label: String,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap =
    createPhoneMapDiscBitmap(startArgb, Color.WHITE, LABELLED_DISC_DIAMETER_DP, density).also { bitmap ->
        val inset = DISC_STROKE_DP * density
        val disc = RectF(inset, inset, bitmap.width - inset, bitmap.height - inset)
        val end = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = endArgb }
        Canvas(bitmap).drawArc(disc, -90f, 180f, true, end)
        drawDiscLabel(bitmap, label, density)
    }

private fun drawDiscLabel(
    bitmap: Bitmap,
    label: String,
    density: Float,
) {
    val center = bitmap.width / 2f
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize =
                density *
                when (label.length) {
                    1 -> DISC_TEXT_DP
                    2 -> DISC_TEXT_TWO_CHARS_DP
                    else -> DISC_TEXT_LONG_DP
                }
            typeface = Typeface.DEFAULT_BOLD
        }
    val baseline = center - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
    Canvas(bitmap).drawText(label, center, baseline, textPaint)
}

private fun createPhoneMapDiscBitmap(
    fillArgb: Int,
    strokeArgb: Int,
    diameterDp: Float,
    density: Float,
): Bitmap {
    val stroke = DISC_STROKE_DP * density
    val size = (diameterDp * density).toInt()
    val center = size / 2f
    val radius = center - stroke / 2f
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply {
            drawCircle(center, center, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillArgb })
            drawCircle(
                center,
                center,
                radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = strokeArgb
                    style = Paint.Style.STROKE
                    strokeWidth = stroke
                },
            )
        }
    }
}

// Route point geometry in dp, white or green border included.
private const val DOT_DIAMETER_DP = 13f
private const val LABELLED_DISC_DIAMETER_DP = 20f
private const val DISC_STROKE_DP = 2f
private const val DISC_TEXT_DP = 11f
private const val DISC_TEXT_TWO_CHARS_DP = 9.5f
private const val DISC_TEXT_LONG_DP = 7.5f
