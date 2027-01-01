package com.glancemap.glancemapcompanionapp.map.measure

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * The height difference and average slope of a measurement, in a straight line from A to B. Null values are
 * unknown: a point has no height yet, or the points are too close together for the slope to mean anything.
 */
internal data class PhoneMapMeasureSlope(
    val distanceMeters: Double,
    val firstMeters: Double?,
    val secondMeters: Double?,
) {
    val differenceMeters: Double?
        get() = firstMeters?.let { first -> secondMeters?.let { second -> second - first } }

    /** Height per distance, always positive: the sign of the height difference tells up from down. */
    val ratio: Double?
        get() =
            differenceMeters
                ?.takeIf { distanceMeters >= MIN_SLOPE_DISTANCE_METERS }
                ?.let { abs(it) / distanceMeters }
}

/** The values of the measure card, ready to show. */
internal data class PhoneMapMeasureTexts(
    val distance: String,
    val first: String,
    val second: String,
    val difference: String,
    val percent: String,
    val degrees: String,
    val shape: PhoneMapMeasureShape,
)

/** How the drawing shows the slope: the steeper the slope, the steeper the triangle, in a few clear steps. */
internal sealed interface PhoneMapMeasureShape {
    /** A height is unknown, or the points are too close together. */
    data object Unknown : PhoneMapMeasureShape

    /** The card shows 0%, even when the heights differ by a few metres. */
    data object Level : PhoneMapMeasureShape

    data class Slope(
        val step: PhoneMapMeasureStep,
        val climbs: Boolean,
    ) : PhoneMapMeasureShape
}

/**
 * Steps from [fromPercent] up. The triangle first grows to its full height, then gets narrower, so the card keeps
 * its height at any slope.
 */
internal enum class PhoneMapMeasureStep(
    val fromPercent: Int,
    val heightPart: Float,
    val widthPart: Float = 1f,
) {
    BARELY(1, 0.2f),
    GENTLE(3, 0.34f),
    EASY(6, 0.48f),
    MODERATE(10, 0.64f),
    MARKED(15, 0.82f),
    STEEP(20, 1f),
    VERY_STEEP(30, 1f, widthPart = 0.75f),
    EXTREME(45, 1f, widthPart = 0.58f),
    WALL(70, 1f, widthPart = 0.45f),
}

internal fun PhoneMapMeasureSlope.shape(): PhoneMapMeasureShape {
    val percent = ratio?.let { (it * PERCENT).roundToInt() } ?: return PhoneMapMeasureShape.Unknown
    val step = PhoneMapMeasureStep.entries.lastOrNull { percent >= it.fromPercent }
    return step?.let { PhoneMapMeasureShape.Slope(it, climbs = (differenceMeters ?: 0.0) > 0.0) }
        ?: PhoneMapMeasureShape.Level
}

internal fun PhoneMapMeasureSlope.texts(isMetric: Boolean): PhoneMapMeasureTexts {
    val first = firstMeters ?: Double.NaN
    val second = secondMeters ?: Double.NaN
    val difference = shownDifference(isMetric)
    return PhoneMapMeasureTexts(
        distance = formatPhoneMapDistanceMeters(distanceMeters, isMetric),
        first = formatPhoneMapElevation(first, isMetric),
        second = formatPhoneMapElevation(second, isMetric),
        difference = formatDifference(difference, isMetric),
        percent = ratio?.let { "${(it * PERCENT).roundToInt()}%" } ?: MEASURE_UNKNOWN,
        degrees = ratio?.let(::formatDegrees) ?: MEASURE_UNKNOWN,
        shape = shape(),
    )
}

private fun formatDegrees(ratio: Double): String {
    val degrees = Math.toDegrees(atan(ratio))
    return String.format(Locale.getDefault(), "%.1f°", degrees)
}

/** B minus A from the rounded heights on the card, so the three numbers always add up. */
private fun PhoneMapMeasureSlope.shownDifference(isMetric: Boolean): Long? {
    val unit = if (isMetric) 1.0 else METERS_TO_FEET
    val first = firstMeters?.takeIf(Double::isFinite) ?: return null
    return secondMeters?.takeIf(Double::isFinite)?.let { (it * unit).roundToLong() - (first * unit).roundToLong() }
}

private fun formatDifference(
    difference: Long?,
    isMetric: Boolean,
): String {
    if (difference == null) return MEASURE_UNKNOWN
    val sign =
        when {
            difference > 0L -> "+"
            difference < 0L -> "−"
            else -> ""
        }
    val meters = abs(difference) / if (isMetric) 1.0 else METERS_TO_FEET
    return sign + formatPhoneMapElevation(meters, isMetric)
}

/** Below this distance, the error of the height data is larger than the slope itself. */
internal const val MIN_SLOPE_DISTANCE_METERS = 30.0
private const val PERCENT = 100.0
internal const val MEASURE_UNKNOWN = "—"
