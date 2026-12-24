package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val PhoneHikeRainColor = Color(0xFF378ADD)
internal val PhoneHikeWarmColor = Color(0xFFD85A30)
private val SunColor = Color(0xFFEF9F27)
private val MoonColor = Color(0xFFFAC775)
private val CloudColor = Color(0xFF9AA4AE)

/** Darker than [CloudColor], and still clear of the surface in both themes. */
private val StormCloudColor = Color(0xFF7A7975)
private val SnowColor = Color(0xFF85B7EB)
private val BoltColor = Color(0xFFFAC775)

/** Hourly rain at or above this amount fills the whole rain-bar height. */
private const val RAIN_FULL_SCALE_MM = 4.0

/**
 * Shared horizontal/vertical mapping of the planned-timeline chart: [xAt] places a distance along the route, [x] a
 * planned time (at the distance reached then).
 */
internal class PhoneHikeChartFrame(
    horizontal: ClosedFloatingPointRange<Float>,
    val top: Float,
    val bottom: Float,
    val xAt: (Double) -> Float,
    val elevationY: (Double) -> Float,
    val elevationRange: ClosedFloatingPointRange<Double>?,
) {
    /** Where a planned time falls; the graph sets it to the distance reached then. */
    var x: (Double) -> Float = xAt

    val left: Float = horizontal.start
    val right: Float = horizontal.endInclusive

    /** Where a label around [center] starts to stay inside. One wider than the chart starts at its left edge. */
    fun labelStart(
        center: Float,
        width: Float,
    ): Float = (center - width / 2f).coerceIn(left, (right - width).coerceAtLeast(left))
}

/** Soft sky tint behind each forecast condition, light enough to keep the profile in front. */
internal fun phoneHikeSkyTint(condition: PhoneHikeCondition?): Color? =
    when (condition) {
        PhoneHikeCondition.CLEAR -> SunColor.copy(alpha = .16f)
        PhoneHikeCondition.CLOUDY -> Color(0xFF888780).copy(alpha = .14f)
        PhoneHikeCondition.RAIN -> PhoneHikeRainColor.copy(alpha = .18f)
        PhoneHikeCondition.SNOW -> SnowColor.copy(alpha = .24f)
        PhoneHikeCondition.STORM -> Color(0xFF534AB7).copy(alpha = .20f)
        null -> null
    }

/** Sky tints, night shading and rain bars: everything drawn behind the elevation profile. */
internal fun DrawScope.drawPhoneHikeSky(
    bands: List<PhoneHikeWeatherBand>,
    chart: PhoneHikeWeatherChart?,
    frame: PhoneHikeChartFrame,
    nightColor: Color,
) {
    bands.forEach { band ->
        phoneHikeSkyTint(band.condition)?.let { tint ->
            drawRect(
                tint,
                Offset(frame.x(band.startSeconds), 0f),
                Size(frame.x(band.endSeconds) - frame.x(band.startSeconds), frame.bottom),
            )
        }
    }
    chart ?: return
    chart.darkness.forEach { range ->
        drawRect(
            nightColor,
            Offset(frame.x(range.start), 0f),
            Size(frame.x(range.endInclusive) - frame.x(range.start), frame.bottom),
        )
    }
    val barHeight = 36.dp.toPx()
    chart.points.zipWithNext().forEach { (point, next) ->
        val millimeters = point.precipitationMillimeters?.takeIf { it > 0.0 } ?: return@forEach
        val height = (barHeight * (millimeters / RAIN_FULL_SCALE_MM).coerceAtMost(1.0)).toFloat()
        val gap = 1.dp.toPx()
        drawRect(
            PhoneHikeRainColor.copy(alpha = .5f),
            Offset(frame.x(point.seconds) + gap / 2f, frame.bottom - height),
            Size((frame.x(next.seconds) - frame.x(point.seconds) - gap).coerceAtLeast(1f), height),
        )
    }
}

/** Where the freezing line starts and its level there, for the label; and where it leaves the route's heights. */
internal class PhoneHikeFreezingLines(
    val start: Pair<Offset, Double>?,
    /** The x where each stretch above (true) or below (false) the route's elevations starts. */
    val outside: List<Pair<Float, Boolean>>,
)

/**
 * Freezing level as one dashed line across the profile, where it lies within the route's elevations, over a faint
 * band [PHONE_HIKE_SNOW_BAND_METERS] deep below it where snow is possible. Where the line is above or below the
 * route's elevations, the stretch's start is returned instead, so a marker can say so rather than leave a gap that
 * looks like missing data.
 */
internal fun DrawScope.drawPhoneHikeFreezingLevel(
    chart: PhoneHikeWeatherChart,
    frame: PhoneHikeChartFrame,
    color: Color,
): PhoneHikeFreezingLines? {
    val range = frame.elevationRange ?: return null
    drawPhoneHikeSnowBand(chart, frame, range, color)
    val dashed = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    var first: Pair<Offset, Double>? = null
    val outside = mutableListOf<Pair<Float, Boolean>>()
    var lastSide: Boolean? = null
    chart.points.zipWithNext().forEach { (point, next) ->
        val raw = point.freezingLevelMeters
        val side =
            raw?.let {
                if (it > range.endInclusive) {
                    true
                } else if (it < range.start) {
                    false
                } else {
                    null
                }
            }
        if (side != null && side != lastSide) outside += frame.x(point.seconds) to side
        lastSide = side
        val level = raw?.takeIf { it in range } ?: return@forEach
        val end = next.freezingLevelMeters?.takeIf { it in range } ?: level
        val start = Offset(frame.x(point.seconds), frame.elevationY(level))
        drawLine(
            color,
            start,
            Offset(frame.x(next.seconds), frame.elevationY(end)),
            1.2.dp.toPx(),
            pathEffect = dashed,
        )
        if (first == null) first = start to level
    }
    return PhoneHikeFreezingLines(first, outside)
}

/** Small weather icon centred on [center]; [size] is the icon's full width. */
internal fun DrawScope.drawPhoneHikeSymbol(
    symbol: PhoneHikeSymbol,
    night: Boolean,
    center: Offset,
    size: Float,
) {
    when (symbol) {
        PhoneHikeSymbol.CLEAR -> drawSunOrMoon(night, center, size * .5f)
        PhoneHikeSymbol.PARTLY_CLOUDY -> {
            drawSunOrMoon(night, center + Offset(-size * .16f, -size * .14f), size * .38f)
            drawCloud(center + Offset(size * .08f, size * .12f), size * .78f, CloudColor)
        }
        PhoneHikeSymbol.CLOUDY -> drawCloud(center, size, CloudColor)
        PhoneHikeSymbol.FOG -> drawFog(center, size)
        PhoneHikeSymbol.RAIN -> {
            drawCloud(center + Offset(0f, -size * .14f), size, CloudColor)
            drawDrops(center + Offset(0f, size * .3f), size)
        }
        PhoneHikeSymbol.SNOW -> {
            drawCloud(center + Offset(0f, -size * .14f), size, CloudColor)
            drawFlakes(center + Offset(0f, size * .32f), size)
        }
        PhoneHikeSymbol.STORM -> {
            drawCloud(center + Offset(0f, -size * .14f), size, StormCloudColor)
            drawBolt(center + Offset(0f, size * .26f), size)
        }
    }
}

private fun DrawScope.drawSunOrMoon(
    night: Boolean,
    center: Offset,
    size: Float,
) {
    val radius = size * .42f
    if (night) {
        val moon = Path().apply { addOval(Rect(center, radius)) }
        val bite = Path().apply { addOval(Rect(center + Offset(radius * .55f, -radius * .35f), radius * .85f)) }
        drawPath(Path.combine(PathOperation.Difference, moon, bite), MoonColor)
        return
    }
    drawCircle(SunColor, radius * .62f, center)
    repeat(8) { index ->
        val angle = index * PI / 4.0
        val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        drawLine(
            SunColor,
            center + direction * (radius * .85f),
            center + direction * (radius * 1.2f),
            size * .08f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawCloud(
    center: Offset,
    size: Float,
    color: Color,
) {
    val unit = size / 2f
    val base = center + Offset(0f, unit * .25f)
    drawCircle(color, unit * .38f, base + Offset(-unit * .42f, 0f))
    drawCircle(color, unit * .52f, base + Offset(unit * .02f, -unit * .28f))
    drawCircle(color, unit * .4f, base + Offset(unit * .48f, -unit * .02f))
    drawRect(color, Offset(base.x - unit * .42f, base.y - unit * .05f), Size(unit * .9f, unit * .43f))
}

private fun DrawScope.drawFog(
    center: Offset,
    size: Float,
) {
    listOf(-.24f, 0f, .24f).forEachIndexed { index, offset ->
        val inset = if (index == 1) 0f else size * .12f
        drawLine(
            CloudColor,
            Offset(center.x - size * .45f + inset, center.y + size * offset),
            Offset(center.x + size * .45f - inset, center.y + size * offset),
            size * .1f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawDrops(
    center: Offset,
    size: Float,
) {
    listOf(-.28f, 0f, .28f).forEach { offset ->
        val top = center + Offset(size * offset + size * .05f, -size * .1f)
        drawLine(PhoneHikeRainColor, top, top + Offset(-size * .1f, size * .2f), size * .09f, cap = StrokeCap.Round)
    }
}

private fun DrawScope.drawFlakes(
    center: Offset,
    size: Float,
) {
    listOf(-.28f, 0f, .28f).forEach { offset ->
        drawCircle(SnowColor, size * .07f, center + Offset(size * offset, 0f))
    }
}

private fun DrawScope.drawBolt(
    center: Offset,
    size: Float,
) {
    val unit = size / 2f
    val bolt =
        Path().apply {
            moveTo(center.x + unit * .12f, center.y - unit * .32f)
            lineTo(center.x - unit * .2f, center.y + unit * .06f)
            lineTo(center.x + unit * .02f, center.y + unit * .06f)
            lineTo(center.x - unit * .12f, center.y + unit * .4f)
            lineTo(center.x + unit * .24f, center.y - unit * .04f)
            lineTo(center.x + unit * .02f, center.y - unit * .04f)
            close()
        }
    drawPath(bolt, BoltColor)
}
