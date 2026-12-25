package com.glancemap.glancemapwearos.presentation.features.settings

import android.content.res.Resources
import com.glancemap.glancemapwearos.R
import java.util.Locale
import kotlin.math.roundToInt

internal object GpxElevationFilterUi {
    val SMOOTHING_LABEL = R.string.settings_smoothing_distance
    val NOISE_THRESHOLD_LABEL = R.string.settings_noise_threshold
    val TREND_THRESHOLD_LABEL = R.string.settings_trend_threshold

    fun formatSmoothingDistance(
        valueMeters: Float,
        isMetric: Boolean,
        resources: Resources,
    ): String =
        if (isMetric) {
            String.format(Locale.getDefault(), resources.getString(R.string.settings_0f_m), valueMeters)
        } else {
            shortDistanceLabel(valueMeters.toInt(), isMetric = false, resources = resources)
        }

    fun formatThreshold(
        valueMeters: Float,
        isMetric: Boolean,
        resources: Resources,
    ): String =
        String.format(
            Locale.getDefault(),
            resources.getString(if (isMetric) R.string.settings_1f_m else R.string.settings_1f_ft),
            if (isMetric) valueMeters else valueMeters * FEET_PER_METER,
        )
}

/** "50 m" or "164 ft". */
internal fun shortDistanceLabel(
    meters: Int,
    isMetric: Boolean,
    resources: Resources,
): String =
    if (isMetric) {
        resources.getString(R.string.settings_m, meters)
    } else {
        resources.getString(R.string.settings_ft, (meters * FEET_PER_METER).roundToInt())
    }

private const val FEET_PER_METER = 3.28084f
