package com.glancemap.glancemapcompanionapp.map.measure

import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

internal data class PhoneMapCoordinate(
    val latitude: Double,
    val longitude: Double,
)

internal data class PhoneMapDistanceMeasurement(
    val first: PhoneMapCoordinate,
    val second: PhoneMapCoordinate,
) {
    val distanceMeters: Double
        get() = phoneMapDistanceMeters(first, second)
}

internal data class PhoneMapScreenPoint(
    val x: Float,
    val y: Float,
)

/** Finds the nearest visible measurement endpoint within the touch target. */
internal fun phoneMapMeasurementHandleIndex(
    first: PhoneMapScreenPoint?,
    second: PhoneMapScreenPoint?,
    x: Float,
    y: Float,
    maxDistancePx: Float,
): Int? =
    listOfNotNull(
        first?.let { point -> 0 to point },
        second?.let { point -> 1 to point },
    ).minByOrNull { (_, point) -> hypot(x - point.x, y - point.y) }
        ?.takeIf { (_, point) -> hypot(x - point.x, y - point.y) <= maxDistancePx }
        ?.first

internal fun PhoneMapDistanceMeasurement.moveEndpoint(
    index: Int,
    point: PhoneMapCoordinate,
): PhoneMapDistanceMeasurement =
    when (index) {
        0 -> copy(first = point)
        1 -> copy(second = point)
        else -> this
    }

internal data class PhoneMapLiveMetricsPosition(
    val target: PhoneMapCoordinate,
    val userScreenPoint: PhoneMapScreenPoint?,
    /** Geographic origin represented by the rendered location marker. */
    val origin: PhoneMapCoordinate? = null,
    /** Ground distance of one screen pixel at the target, when the renderer knows it. */
    val metersPerScreenPixel: Double? = null,
    /** The 3D view draws the guide line on the relief itself, so no flat screen line is drawn over it. */
    val drawnOnTerrain: Boolean = false,
)

/** Keeps live-distance calculations anchored to the location marker, like the watch renderer. */
internal fun resolvePhoneMapLiveMetricsOrigin(
    markerPosition: PhoneMapCoordinate?,
    locationFallback: PhoneMapCoordinate?,
): PhoneMapCoordinate? = markerPosition ?: locationFallback

internal fun phoneMapLiveDistanceMeters(
    position: PhoneMapLiveMetricsPosition,
    fallbackOrigin: PhoneMapCoordinate?,
): Double? =
    resolvePhoneMapLiveMetricsOrigin(
        markerPosition = position.origin,
        locationFallback = fallbackOrigin,
    )?.let { origin ->
        phoneMapDistanceMeters(origin, position.target)
    }

internal fun phoneMapDistanceMeters(
    first: PhoneMapCoordinate,
    second: PhoneMapCoordinate,
): Double {
    val latitudeDelta = Math.toRadians(second.latitude - first.latitude)
    val longitudeDelta = Math.toRadians(second.longitude - first.longitude)
    val firstLatitude = Math.toRadians(first.latitude)
    val secondLatitude = Math.toRadians(second.latitude)
    val a =
        sin(latitudeDelta / 2.0).pow(2) +
            cos(firstLatitude) * cos(secondLatitude) * sin(longitudeDelta / 2.0).pow(2)
    return EARTH_RADIUS_METERS * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
}

internal fun formatPhoneMapMeasuredDistance(
    meters: Double,
    isMetric: Boolean,
): String {
    if (!meters.isFinite() || meters < 0.0) return "—"
    return if (isMetric) {
        if (meters >= 1_000.0) {
            "${formatGroupedDecimal(meters / 1_000.0, 1)} km"
        } else {
            "${meters.roundToInt()} m"
        }
    } else {
        val feet = meters * METERS_TO_FEET
        if (feet >= FEET_PER_MILE) {
            "${formatGroupedDecimal(feet / FEET_PER_MILE, 1)} mi"
        } else {
            "${feet.roundToInt()} ft"
        }
    }
}

internal fun formatPhoneMapDistanceMeters(
    meters: Double,
    isMetric: Boolean = true,
): String {
    if (!meters.isFinite() || meters < 0.0) return "—"
    return if (isMetric) {
        if (meters.roundToLong() > 9_999L) {
            "${formatGroupedDecimal(meters / 1_000.0, 2)} km"
        } else {
            "${formatThousands(meters.roundToLong())} m"
        }
    } else {
        val feet = meters * METERS_TO_FEET
        if (feet.roundToLong() > 9_999L) {
            "${formatGroupedDecimal(feet / FEET_PER_MILE, 2)} mi"
        } else {
            "${formatThousands(feet.roundToLong())} ft"
        }
    }
}

internal fun formatPhoneMapElevation(
    meters: Double,
    isMetric: Boolean,
): String {
    if (!meters.isFinite()) return "—"
    return if (isMetric) {
        "${formatThousands(meters.roundToLong())} m"
    } else {
        "${formatThousands((meters * METERS_TO_FEET).roundToLong())} ft"
    }
}

/**
 * A non-negative value with [decimals] places, its whole part grouped by thousands like the metre
 * values ("2 424.50"), and the device locale's decimal separator.
 */
private fun formatGroupedDecimal(
    value: Double,
    decimals: Int,
): String {
    val scale = 10.0.pow(decimals)
    val scaled = (value * scale).roundToLong()
    val whole = scaled / scale.toLong()
    val fraction = (scaled % scale.toLong()).toString().padStart(decimals, '0')
    val separator = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
    return "${formatThousands(whole)}$separator$fraction"
}

private fun formatThousands(value: Long): String {
    val isNegative = value < 0
    val absValue = kotlin.math.abs(value).toString()
    val length = absValue.length
    if (length <= 3) {
        return if (isNegative) "-$absValue" else absValue
    }
    val builder = StringBuilder()
    if (isNegative) builder.append('-')
    val remainder = length % 3
    val firstGroupLength = if (remainder == 0) 3 else remainder
    builder.append(absValue.substring(0, firstGroupLength))
    for (i in firstGroupLength until length step 3) {
        builder.append(' ')
        builder.append(absValue.substring(i, i + 3))
    }
    return builder.toString()
}

private const val EARTH_RADIUS_METERS = 6_371_008.8
internal const val METERS_TO_FEET = 3.28084
private const val FEET_PER_MILE = 5_280.0
