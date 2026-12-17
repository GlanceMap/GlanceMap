package com.glancemap.glancemapcompanionapp.map.overlays

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface

/**
 * The checkpoint badge (design option B): a white rounded badge with a green flag and the
 * checkpoint's number, centred on the GPX. Drawn in dp at the device density.
 */
internal fun createPhoneMapCheckpointBadgeBitmap(
    number: String,
    flagColorArgb: Int,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap {
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = flagColorArgb
            textSize = BADGE_TEXT_DP * density
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.LEFT
        }
    val stroke = BADGE_STROKE_DP * density
    val padding = BADGE_PADDING_DP * density
    val flagWidth = BADGE_FLAG_WIDTH_DP * density
    val gap = BADGE_GAP_DP * density
    val textWidth = textPaint.measureText(number)
    val contentWidth = flagWidth + if (number.isEmpty()) 0f else gap + textWidth
    val width = (contentWidth + padding * 2 + stroke * 2).toInt().coerceAtLeast((BADGE_HEIGHT_DP * density).toInt())
    val height = (BADGE_HEIGHT_DP * density).toInt()
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply {
            val box = RectF(stroke / 2f, stroke / 2f, width - stroke / 2f, height - stroke / 2f)
            val radius = BADGE_RADIUS_DP * density
            drawRoundRect(box, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            drawRoundRect(
                box,
                radius,
                radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = flagColorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = stroke
                },
            )
            val left = (width - contentWidth) / 2f
            drawCheckpointFlag(left, height / 2f, flagWidth, density, flagColorArgb)
            if (number.isNotEmpty()) {
                val baseline = height / 2f - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
                drawText(number, left + flagWidth + gap, baseline, textPaint)
            }
        }
    }
}

/**
 * The profile cursor (design option A): a small white ring with a violet outline and centre dot,
 * so it reads as "this point of the profile" rather than a place.
 */
internal fun createPhoneMapProfileCursorBitmap(
    colorArgb: Int,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap {
    val size = (CURSOR_SIZE_DP * density).toInt()
    val center = size / 2f
    val stroke = CURSOR_STROKE_DP * density
    val radius = center - stroke / 2f - density
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply {
            drawCircle(center, center, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            drawCircle(
                center,
                center,
                radius,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = stroke
                },
            )
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorArgb }
            drawCircle(center, center, CURSOR_DOT_DP * density, dot)
        }
    }
}

/**
 * A trip night stop, matching the moon on the trip profile: a white pill ringed in the day's colour with a
 * crescent moon and [number], the day or days whose night it is. Without a number it is a round disc. Centred on
 * the stage's finish.
 */
internal fun createPhoneMapNightMoonBitmap(
    colorArgb: Int,
    number: String = "",
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap {
    val height = (NIGHT_SIZE_DP * density).toInt()
    val center = height / 2f
    val stroke = NIGHT_STROKE_DP * density
    val radius = center - stroke / 2f - density
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = NIGHT_TEXT_ARGB
            textSize = NIGHT_TEXT_DP * density
            typeface = Typeface.DEFAULT_BOLD
        }
    val numberWidth = if (number.isEmpty()) 0f else textPaint.measureText(number) + NIGHT_TEXT_END_DP * density
    val width = height + numberWidth.toInt()
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply {
            val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val day = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorArgb }
            val ring =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colorArgb
                    style = Paint.Style.STROKE
                    strokeWidth = stroke
                }
            val box = RectF(center - radius, center - radius, width - center + radius, center + radius)
            drawRoundRect(box, radius, radius, white)
            drawRoundRect(box, radius, radius, ring)
            val moon = radius * NIGHT_MOON_SIZE
            val shift = moon * NIGHT_MOON_SHADOW_SHIFT
            drawCircle(center, center, moon, day)
            drawCircle(center + shift, center - shift, moon * NIGHT_MOON_SHADOW_SIZE, white)
            if (number.isNotEmpty()) {
                val baseline = center - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f
                drawText(number, center + moon + NIGHT_TEXT_GAP_DP * density, baseline, textPaint)
            }
        }
    }
}

private fun Canvas.drawCheckpointFlag(
    left: Float,
    centerY: Float,
    width: Float,
    density: Float,
    colorArgb: Int,
) {
    val poleTop = centerY - FLAG_HALF_HEIGHT_DP * density
    val poleBottom = centerY + FLAG_HALF_HEIGHT_DP * density
    val clothBottom = poleTop + FLAG_CLOTH_HEIGHT_DP * density
    val notch = width * FLAG_NOTCH_FRACTION
    val flag =
        Path().apply {
            moveTo(left, poleBottom)
            lineTo(left, poleTop)
            lineTo(left + width, poleTop)
            lineTo(left + width - notch, (poleTop + clothBottom) / 2f)
            lineTo(left + width, clothBottom)
            lineTo(left, clothBottom)
        }
    drawPath(
        flag,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            style = Paint.Style.STROKE
            strokeWidth = FLAG_STROKE_DP * density
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        },
    )
}

// Badge geometry in dp: 22 dp tall, about 32 dp wide for one digit.
private const val BADGE_HEIGHT_DP = 22f
private const val BADGE_RADIUS_DP = 7f
private const val BADGE_STROKE_DP = 2f
private const val BADGE_PADDING_DP = 5f
private const val BADGE_FLAG_WIDTH_DP = 8f
private const val BADGE_GAP_DP = 3f
private const val BADGE_TEXT_DP = 12f
private const val FLAG_HALF_HEIGHT_DP = 6f
private const val FLAG_CLOTH_HEIGHT_DP = 6.5f
private const val FLAG_STROKE_DP = 1.6f
private const val FLAG_NOTCH_FRACTION = 0.3f

// Cursor geometry in dp: a 22 dp ring.
private const val CURSOR_SIZE_DP = 22f
private const val CURSOR_STROKE_DP = 3f
private const val CURSOR_DOT_DP = 3.5f

// Night geometry in dp: a 26 dp ring; crescent proportions match the trip profile's moon.
private const val NIGHT_SIZE_DP = 26f
private const val NIGHT_STROKE_DP = 2.5f
private const val NIGHT_TEXT_DP = 12f
private const val NIGHT_TEXT_GAP_DP = 2f
private const val NIGHT_TEXT_END_DP = 1f
private const val NIGHT_TEXT_ARGB = 0xFF17201B.toInt()
private const val NIGHT_MOON_SIZE = 0.62f
private const val NIGHT_MOON_SHADOW_SIZE = 0.85f
private const val NIGHT_MOON_SHADOW_SHIFT = 0.45f
