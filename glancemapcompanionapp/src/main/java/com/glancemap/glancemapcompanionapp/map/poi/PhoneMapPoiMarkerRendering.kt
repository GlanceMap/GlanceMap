package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.caverock.androidsvg.PreserveAspectRatio
import com.caverock.androidsvg.SVG
import com.glancemap.glancemapcompanionapp.map.tools.icon

/** A stack's marker, with its count drawn on it, gets its own image id per count. */
internal fun PhoneMapPoiIcon.phoneMapPoiMarkerImageId(
    settings: PhoneMapPoiSettings,
    stackBadgeText: String? = null,
): String =
    "companion-poi-${settings.markerStyle.storageValue.lowercase()}-" +
        "${settings.iconSize.storageValue.lowercase()}-$name" +
        stackBadgeText?.let { "-stack-$it" }.orEmpty()

/**
 * The map marker for [icon]. With [stackBadgeText] the marker gets a small count in its top right corner, drawn into
 * the bitmap rather than as map text, since some offline themes have no font. The bitmap grows by the same margin
 * on every side so its centre, where the POI is, stays the same.
 */
internal fun Context.phoneMapPoiMarkerBitmap(
    icon: PhoneMapPoiIcon,
    settings: PhoneMapPoiSettings,
    stackBadgeText: String? = null,
): Bitmap {
    val marker = phoneMapPoiPlainMarkerBitmap(icon, settings)
    return stackBadgeText?.let { text -> marker.withPhoneMapPoiStackBadge(text) } ?: marker
}

private fun Context.phoneMapPoiPlainMarkerBitmap(
    icon: PhoneMapPoiIcon,
    settings: PhoneMapPoiSettings,
): Bitmap =
    loadPhoneMapPoiIconBitmapOrNull(icon, settings.iconSize.pixels)?.let { iconBitmap ->
        if (settings.markerStyle == PhoneMapPoiMarkerStyle.THEME_ICON) {
            createPhoneMapPoiThemeIconBitmap(iconBitmap, settings.iconSize.pixels, icon)
        } else {
            createPhoneMapPoiBadgeBitmap(icon, iconBitmap, settings.iconSize.pixels)
        }
    } ?: createPhoneMapPoiBadgeBitmap(icon, null, settings.iconSize.pixels)

/** The map's badge for an icon at any size, for lists that show POIs next to their names. */
internal fun Context.phoneMapPoiBadgeBitmap(
    icon: PhoneMapPoiIcon,
    sizePx: Int,
): Bitmap = createPhoneMapPoiBadgeBitmap(icon, loadPhoneMapPoiIconBitmapOrNull(icon, sizePx), sizePx)

private fun Context.loadPhoneMapPoiIconBitmapOrNull(
    icon: PhoneMapPoiIcon,
    sizePx: Int,
): Bitmap? =
    runCatching {
        assets.open("osm/${icon.assetName}").use { input ->
            val svg = SVG.getFromInputStream(input)
            svg.setDocumentPreserveAspectRatio(PreserveAspectRatio.LETTERBOX)
            svg.setDocumentWidth("${sizePx}px")
            svg.setDocumentHeight("${sizePx}px")
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also { bitmap ->
                svg.renderToCanvas(Canvas(bitmap), RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()))
            }
        }
    }.getOrNull()

private fun createPhoneMapPoiBadgeBitmap(
    icon: PhoneMapPoiIcon,
    iconBitmap: Bitmap?,
    sizePx: Int,
): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val center = sizePx / 2f
    val canvas = Canvas(bitmap)
    val radius = center - 1f
    canvas.drawCircle(
        center,
        center,
        radius,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = icon.color
            style = Paint.Style.FILL
        },
    )
    canvas.drawCircle(
        center,
        center,
        radius - 0.8f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        },
    )
    if (iconBitmap != null) {
        val iconRect = RectF(sizePx * 0.17f, sizePx * 0.17f, sizePx * 0.83f, sizePx * 0.83f)
        canvas.drawBitmap(
            iconBitmap,
            null,
            RectF(sizePx * 0.14f, sizePx * 0.14f, sizePx * 0.86f, sizePx * 0.86f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = 210
                colorFilter =
                    android.graphics.PorterDuffColorFilter(Color.BLACK, android.graphics.PorterDuff.Mode.SRC_IN)
            },
        )
        canvas.drawBitmap(
            iconBitmap,
            null,
            iconRect,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter =
                    android.graphics.PorterDuffColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
            },
        )
    } else {
        drawPhoneMapPoiLabel(canvas, icon, center, sizePx * 0.45f, Color.WHITE)
    }
    return bitmap
}

private fun createPhoneMapPoiThemeIconBitmap(
    iconBitmap: Bitmap,
    sizePx: Int,
    icon: PhoneMapPoiIcon,
): Bitmap {
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val iconRect = RectF(sizePx * 0.12f, sizePx * 0.12f, sizePx * 0.88f, sizePx * 0.88f)
    if (icon == PhoneMapPoiIcon.CUSTOM) {
        canvas.drawBitmap(
            iconBitmap,
            null,
            RectF(sizePx * 0.02f, sizePx * 0.02f, sizePx * 0.98f, sizePx * 0.98f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                alpha = 230
                colorFilter =
                    android.graphics.PorterDuffColorFilter(Color.BLACK, android.graphics.PorterDuff.Mode.SRC_IN)
            },
        )
    }
    canvas.drawBitmap(
        iconBitmap,
        null,
        RectF(sizePx * 0.08f, sizePx * 0.08f, sizePx * 0.92f, sizePx * 0.92f),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = 235
            colorFilter =
                android.graphics.PorterDuffColorFilter(Color.WHITE, android.graphics.PorterDuff.Mode.SRC_IN)
        },
    )
    canvas.drawBitmap(
        iconBitmap,
        null,
        iconRect,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter =
                android.graphics.PorterDuffColorFilter(
                    icon.color,
                    android.graphics.PorterDuff.Mode.SRC_IN,
                )
        },
    )
    return bitmap
}

private fun drawPhoneMapPoiLabel(
    canvas: Canvas,
    icon: PhoneMapPoiIcon,
    center: Float,
    textSize: Float,
    color: Int,
) {
    val label = icon.label
    if (label.isEmpty()) return
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textAlign = Paint.Align.CENTER
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    val metrics = paint.fontMetrics
    canvas.drawText(label, center, center - (metrics.ascent + metrics.descent) / 2f, paint)
}

private fun Bitmap.withPhoneMapPoiStackBadge(text: String): Bitmap {
    val markerSize = width
    val margin = (markerSize * STACK_BADGE_MARGIN_RATIO).toInt().coerceAtLeast(1)
    val size = markerSize + 2 * margin
    val badged = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(badged)
    canvas.drawBitmap(this, margin.toFloat(), margin.toFloat(), null)
    recycle()
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = markerSize * STACK_BADGE_TEXT_RATIO
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
    val height = textPaint.textSize * STACK_BADGE_HEIGHT_RATIO
    val width = maxOf(height, textPaint.measureText(text) + height * STACK_BADGE_SIDE_PADDING_RATIO)
    val outline = maxOf(1f, height * STACK_BADGE_OUTLINE_RATIO)
    val bubble = RectF(size - width - outline, outline, size - outline, outline + height)
    canvas.drawRoundRect(
        bubble,
        height / 2f,
        height / 2f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = STACK_BADGE_FILL },
    )
    canvas.drawRoundRect(
        bubble,
        height / 2f,
        height / 2f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = outline
        },
    )
    val metrics = textPaint.fontMetrics
    canvas.drawText(text, bubble.centerX(), bubble.centerY() - (metrics.ascent + metrics.descent) / 2f, textPaint)
    return badged
}

private const val STACK_BADGE_MARGIN_RATIO = 0.3f
private const val STACK_BADGE_TEXT_RATIO = 0.42f
private const val STACK_BADGE_HEIGHT_RATIO = 1.35f
private const val STACK_BADGE_SIDE_PADDING_RATIO = 0.6f
private const val STACK_BADGE_OUTLINE_RATIO = 0.1f

// Dark slate, as Color.rgb(31, 41, 55); a constant so this file loads in unit tests without Android.
private const val STACK_BADGE_FILL = 0xFF1F2937.toInt()
