package com.glancemap.glancemapwearos.presentation.features.gpx

import com.glancemap.glancemapwearos.presentation.features.navigate.guidance.haversineMeters
import com.glancemap.glancemapwearos.presentation.features.recording.FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V1
import com.glancemap.glancemapwearos.presentation.features.recording.FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V2
import kotlinx.coroutines.flow.first
import kotlin.math.roundToInt

// Activity figures read straight from GPX track points (timestamps, sensors and elevation).

internal fun List<TrackPoint>.durationFromTimestampsSeconds(): Double? {
    val first = firstNotNullOfOrNull { it.timeMillis } ?: return null
    val last = lastMappedNotNull { it.timeMillis } ?: return null
    return ((last - first).coerceAtLeast(0L) / 1000.0).takeIf { it > 0.0 }
}

internal fun List<TrackPoint>.lastSegmentSpeedMps(): Float? {
    val last = lastOrNull() ?: return null
    val previous = dropLast(1).lastOrNull() ?: return null
    val lastTime = last.timeMillis ?: return null
    val previousTime = previous.timeMillis ?: return null
    val elapsedSeconds = ((lastTime - previousTime).coerceAtLeast(0L) / 1000.0).takeIf { it > 0.0 } ?: return null
    val distanceMeters = haversineMeters(previous.latLong, last.latLong)
    return (distanceMeters / elapsedSeconds).toFloat().takeIf { it.isFinite() && it >= 0f }
}

private val TRUSTED_PERSISTED_FASTEST_SPEED_METHODS =
    setOf(
        FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V1,
        FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V2,
    )

internal fun resolveImportedFastestSpeedMps(
    recomputedSpeedMps: Double?,
    persistedSpeedMps: Double?,
    persistedMethod: String?,
): Double? =
    recomputedSpeedMps
        ?: persistedSpeedMps?.takeIf {
            persistedMethod in TRUSTED_PERSISTED_FASTEST_SPEED_METHODS &&
                it.isFinite() &&
                it > 0.0
        }

internal fun List<TrackPoint>.averageHeartRateBpm(): Int? {
    val values = mapNotNull { point -> point.heartRateBpm?.takeIf { it > 0 } }
    if (values.isEmpty()) return null
    return values.average().roundToInt()
}

internal fun List<TrackPoint>.maxHeartRateBpm(): Int? =
    mapNotNull { point -> point.heartRateBpm?.takeIf { it > 0 } }
        .maxOrNull()

internal fun List<TrackPoint>.hasElevationData(): Boolean = any { point -> point.elevation?.isFinite() == true }

internal fun List<TrackPoint>.averageCadenceSpm(): Int? {
    val values = mapNotNull { point -> point.cadenceSpm?.takeIf { it > 0 } }
    if (values.isEmpty()) return null
    return values.average().roundToInt()
}

internal fun List<TrackPoint>.maxCadenceSpm(): Int? =
    mapNotNull { point -> point.cadenceSpm?.takeIf { it > 0 } }
        .maxOrNull()

internal fun List<TrackPoint>.averagePowerWatts(): Int? {
    val values = mapNotNull { point -> point.powerWatts?.takeIf { it >= 0 } }
    if (values.isEmpty()) return null
    return values.average().roundToInt()
}

internal fun List<TrackPoint>.maxPowerWatts(): Int? =
    mapNotNull { point -> point.powerWatts?.takeIf { it >= 0 } }
        .maxOrNull()
