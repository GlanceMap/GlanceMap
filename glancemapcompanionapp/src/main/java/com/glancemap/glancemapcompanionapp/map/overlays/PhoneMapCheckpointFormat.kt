package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import kotlin.math.roundToInt

// Number and unit formatting for the checkpoint callout.

@Composable
internal fun checkpointDistance(
    meters: Double,
    isMetric: Boolean,
): String =
    stringResource(
        if (isMetric) R.string.hike_distance_km else R.string.hike_distance_mi,
        meters / if (isMetric) METERS_PER_KILOMETER else METERS_PER_MILE,
    )

internal fun elevationNumber(
    meters: Double,
    isMetric: Boolean,
): Int = (meters * if (isMetric) 1.0 else FEET_PER_METER).roundToInt()

@Composable
internal fun checkpointElevation(
    meters: Double,
    isMetric: Boolean,
): String =
    stringResource(
        if (isMetric) R.string.hike_elevation_m else R.string.hike_elevation_ft,
        elevationNumber(meters, isMetric),
    )

@Composable
internal fun checkpointDuration(seconds: Double): String {
    val minutes = (seconds.coerceAtLeast(0.0) / 60.0).roundToInt()
    return if (minutes < 60) {
        stringResource(R.string.hike_duration_min, minutes)
    } else {
        stringResource(R.string.hike_duration_hours, minutes / 60, minutes % 60)
    }
}

internal fun Double.roundToLong(): Long = kotlin.math.round(this).toLong()

private const val METERS_PER_KILOMETER = 1_000.0
private const val METERS_PER_MILE = 1_609.344
private const val FEET_PER_METER = 3.28084
