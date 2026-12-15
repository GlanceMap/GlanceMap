package com.glancemap.glancemapcompanionapp.map.measure

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.DisplayMetrics
import androidx.compose.ui.graphics.toArgb
import com.glancemap.glancemapcompanionapp.ui.theme.CompanionDarkBackground
import com.glancemap.glancemapcompanionapp.ui.theme.CompanionDarkOnSurface
import com.glancemap.glancemapcompanionapp.ui.theme.CompanionDarkSurface
import com.glancemap.glancemapcompanionapp.ui.theme.CompanionLightBackground
import com.glancemap.glancemapcompanionapp.ui.theme.CompanionLightOnSurface
import com.glancemap.glancemapcompanionapp.ui.theme.CompanionLightSurface
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreen40
import com.glancemap.glancemapcompanionapp.ui.theme.TrailGreen80
import kotlin.math.roundToInt

internal enum class PhoneMapMeasurementPalette(
    val accent: Int,
    val casing: Int,
    val surface: Int,
    val text: Int,
) {
    LIGHT(
        TrailGreen40.toArgb(),
        CompanionLightBackground.toArgb(),
        CompanionLightSurface.toArgb(),
        CompanionLightOnSurface.toArgb(),
    ),
    DARK(
        TrailGreen80.toArgb(),
        CompanionDarkBackground.toArgb(),
        CompanionDarkSurface.toArgb(),
        CompanionDarkOnSurface.toArgb(),
    ),
}

internal fun Resources.phoneMapMeasurementPalette(): PhoneMapMeasurementPalette =
    if (configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES) {
        PhoneMapMeasurementPalette.DARK
    } else {
        PhoneMapMeasurementPalette.LIGHT
    }

internal fun createPhoneMapMeasurementMarkerBitmap(
    label: String,
    palette: PhoneMapMeasurementPalette,
    isDragged: Boolean,
    density: Float = Resources.getSystem().displayMetrics.density,
): Bitmap {
    val halfWidth = (18f * density).roundToInt()
    val halfHeight = (31f * density).roundToInt()
    val bitmap = Bitmap.createBitmap(halfWidth * 2, halfHeight * 2, Bitmap.Config.ARGB_8888)
    bitmap.density = (density * DisplayMetrics.DENSITY_DEFAULT).roundToInt()
    val canvas = Canvas(bitmap)
    // Both renderers anchor the bitmap at its center. Only the tag sits above the coordinate.
    canvas.translate(halfWidth.toFloat(), halfHeight.toFloat())
    canvas.scale(density, density)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.style = Paint.Style.STROKE
    if (isDragged) {
        paint.color = palette.accent
        paint.alpha = 70
        paint.strokeWidth = 7f
        canvas.drawCircle(0f, 0f, 12.5f, paint)
    }
    // Contrasting edges keep the ring legible while leaving the map visible around the anchor.
    paint.color = palette.casing
    paint.strokeWidth = 3f
    canvas.drawCircle(0f, 0f, 7.5f, paint)
    paint.color = palette.accent
    paint.strokeWidth = 1.6f
    canvas.drawCircle(0f, 0f, 7.5f, paint)
    paint.style = Paint.Style.FILL
    paint.color = palette.surface
    canvas.drawRoundRect(-9f, -29f, 9f, -12f, 5f, 5f, paint)
    paint.color = palette.casing
    canvas.drawCircle(0f, 0f, 2.8f, paint)
    paint.color = palette.accent
    canvas.drawCircle(0f, 0f, 2f, paint)
    paint.color = palette.text
    paint.textAlign = Paint.Align.CENTER
    paint.textSize = 11f
    paint.typeface = Typeface.DEFAULT_BOLD
    val labelBaseline = -20.5f - (paint.ascent() + paint.descent()) / 2f
    canvas.drawText(label, 0f, labelBaseline, paint)
    return bitmap
}

internal const val PHONE_MAP_MEASUREMENT_LINE_WIDTH = 2f
internal const val PHONE_MAP_MEASUREMENT_CASING_WIDTH = 4f
