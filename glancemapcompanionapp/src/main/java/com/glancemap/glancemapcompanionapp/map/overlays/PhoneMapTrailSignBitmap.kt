package com.glancemap.glancemapcompanionapp.map.overlays

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.glancemap.glancemapcompanionapp.discovery.TrailSign
import com.glancemap.glancemapcompanionapp.discovery.labelColor
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasurementPalette
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.createPhoneMapPointSelectionMarkerBitmap

/** The marker's picture, the same on the online and the offline map. */
internal fun PhoneMapPointSelectionMarker.createBitmap(measurementPalette: PhoneMapMeasurementPalette): Bitmap =
    if (kind == PhoneMapPointSelectionMarkerKind.TRAIL_SIGN) {
        createPhoneMapTrailSignBitmap(trailSign, label)
    } else {
        createPhoneMapPointSelectionMarkerBitmap(
            kind,
            label,
            measurementPalette,
            isDraggedMeasurementEndpoint,
            colorArgb ?: kind.colorArgb,
        )
    }

/**
 * The sign of the list's row, small, for the place where the trail starts. [count] is drawn on its corner when several
 * trails start there. The bitmap's centre is the sign's, so it sits on the start.
 */
internal fun createPhoneMapTrailSignBitmap(
    sign: TrailSign?,
    count: String?,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap {
    val label = sign?.label.orEmpty()
    val text = labelPaint(LABEL_DP * density, (sign?.labelColor?.argb ?: PLAIN_LABEL_COLOR).toInt())
    val height = SIGN_DP * density
    val width = maxOf(height, text.measureText(label) + LABEL_PADDING_DP * 2 * density)
    val margin = (if (count == null) HALO_DP else COUNT_RADIUS_DP + HALO_DP) * density
    val bitmap =
        Bitmap.createBitmap(
            (width + margin * 2).toInt(),
            (height + margin * 2).toInt(),
            Bitmap.Config.ARGB_8888,
        )
    val canvas = Canvas(bitmap)
    val box = RectF(0f, 0f, width, height).apply { offset((bitmap.width - width) / 2f, (bitmap.height - height) / 2f) }
    drawSignBoard(canvas, box, (sign?.background?.argb ?: PLAIN_BACKGROUND).toInt(), density)
    if (label.isNotBlank()) {
        canvas.drawCenteredText(label, box.centerX(), box.centerY(), text)
    } else {
        drawSignPicture(canvas, box, sign, density)
    }
    count?.let { drawCount(canvas, box, it, density) }
    return bitmap
}

private fun drawSignBoard(
    canvas: Canvas,
    box: RectF,
    background: Int,
    density: Float,
) {
    val corner = CORNER_DP * density
    val halo = RectF(box).apply { inset(-HALO_DP * density, -HALO_DP * density) }
    canvas.drawRoundRect(halo, corner + HALO_DP * density, corner + HALO_DP * density, fillPaint(Color.WHITE))
    canvas.drawRoundRect(box, corner, corner, fillPaint(background))
    val border =
        fillPaint(BORDER_COLOR).apply {
            style = Paint.Style.STROKE
            strokeWidth = density
        }
    canvas.drawRoundRect(box, corner, corner, border)
}

/** The painted stripes, or a dot when nothing is known to paint. */
private fun drawSignPicture(
    canvas: Canvas,
    box: RectF,
    sign: TrailSign?,
    density: Float,
) {
    val stripes = sign?.stripes.orEmpty()
    if (stripes.isEmpty() && sign?.background == null) {
        canvas.drawCircle(box.centerX(), box.centerY(), DOT_RADIUS_DP * density, fillPaint(DOT_COLOR))
    }
    val half = STRIPE_WIDTH_DP * density / 2f
    val height = STRIPE_HEIGHT_DP * density
    var top = box.centerY() - height * stripes.size / 2f
    stripes.forEach { stripe ->
        canvas.drawRect(box.centerX() - half, top, box.centerX() + half, top + height, fillPaint(stripe.argb.toInt()))
        top += height
    }
}

private fun drawCount(
    canvas: Canvas,
    box: RectF,
    count: String,
    density: Float,
) {
    val radius = COUNT_RADIUS_DP * density
    canvas.drawCircle(box.right, box.top, radius + density, fillPaint(Color.WHITE))
    canvas.drawCircle(box.right, box.top, radius, fillPaint(COUNT_COLOR))
    canvas.drawCenteredText(count, box.right, box.top, labelPaint(COUNT_TEXT_DP * density, Color.WHITE))
}

private fun Canvas.drawCenteredText(
    text: String,
    x: Float,
    y: Float,
    paint: Paint,
) = drawText(text, x, y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f, paint)

private fun fillPaint(argb: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = argb }

private fun labelPaint(
    size: Float,
    argb: Int,
) = fillPaint(argb).apply {
    textAlign = Paint.Align.CENTER
    textSize = size
    typeface = Typeface.DEFAULT_BOLD
}

private const val SIGN_DP = 19f
private const val HALO_DP = 1.5f
private const val CORNER_DP = 4f
private const val LABEL_DP = 11f
private const val LABEL_PADDING_DP = 3.5f
private const val STRIPE_WIDTH_DP = 12f
private const val STRIPE_HEIGHT_DP = 5f
private const val DOT_RADIUS_DP = 3.5f
private const val COUNT_RADIUS_DP = 6.5f
private const val COUNT_TEXT_DP = 9f
private const val PLAIN_BACKGROUND = 0xFFFFFFFF
private const val PLAIN_LABEL_COLOR = 0xFF1B1B1B
private val BORDER_COLOR = 0xFF707972.toInt()
private val DOT_COLOR = 0xFF6A1B9A.toInt()
private val COUNT_COLOR = 0xFF2D6A4F.toInt()
