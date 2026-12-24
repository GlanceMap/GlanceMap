package com.glancemap.glancemapcompanionapp.map.gpx

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsToggle
import com.glancemap.glancemapcompanionapp.weather.WeatherUnits
import com.glancemap.trailcore.recording.RecordingElevationProfileConfig
import kotlin.math.round

/** The user's GPX elevation filter for guidance and hike plans, kept current by the GPX settings. */
internal object PhoneGpxElevationFilter {
    @Volatile
    var config = RecordingElevationProfileConfig()
        private set

    fun apply(settings: PhoneMapGpxSettings) {
        config = settings.elevationFilter
    }
}

/** Ranges and steps match the watch's elevation filter. */
internal fun RecordingElevationProfileConfig.sanitized(): RecordingElevationProfileConfig =
    copy(
        smoothingDistanceMeters = snap(smoothingDistanceMeters, 1f).coerceIn(phoneGpxSmoothingRange),
        neutralDiffThresholdMeters = snap(neutralDiffThresholdMeters, 0.1f).coerceIn(phoneGpxNoiseRange),
        trendActivationThresholdMeters = snap(trendActivationThresholdMeters, 0.5f).coerceIn(phoneGpxTrendRange),
    )

private fun snap(
    value: Float,
    step: Float,
): Float = round(value / step) * step

internal val phoneGpxSmoothingRange = 5f..100f
internal val phoneGpxNoiseRange = 0f..2f
internal val phoneGpxTrendRange = 0.5f..10f

@Composable
internal fun PhoneGpxElevationFilterSettings(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    val filter = settings.elevationFilter
    val onFilter: (RecordingElevationProfileConfig) -> Unit = {
        onSettingsChanged(settings.copy(elevationFilter = it))
    }
    Text(stringResource(R.string.phone_gpx_advanced_filter_summary))
    MapToolsMapsToggle(
        label = stringResource(R.string.phone_gpx_filter_auto_adjust),
        checked = filter.autoAdjustPerGpx,
        onCheckedChange = { onFilter(filter.copy(autoAdjustPerGpx = it)) },
    )
    PhoneGpxFilterSlider(
        text = stringResource(R.string.phone_gpx_filter_smoothing, filterLength(filter.smoothingDistanceMeters, 0)),
        value = filter.smoothingDistanceMeters,
        range = phoneGpxSmoothingRange,
        onChange = { onFilter(filter.copy(smoothingDistanceMeters = it)) },
    )
    PhoneGpxFilterSlider(
        text = stringResource(R.string.phone_gpx_filter_noise, filterLength(filter.neutralDiffThresholdMeters, 1)),
        value = filter.neutralDiffThresholdMeters,
        range = phoneGpxNoiseRange,
        onChange = { onFilter(filter.copy(neutralDiffThresholdMeters = it)) },
    )
    PhoneGpxFilterSlider(
        text = stringResource(R.string.phone_gpx_filter_trend, filterLength(filter.trendActivationThresholdMeters, 1)),
        value = filter.trendActivationThresholdMeters,
        range = phoneGpxTrendRange,
        onChange = { onFilter(filter.copy(trendActivationThresholdMeters = it)) },
    )
}

/** A filter length in metres or feet; the sliders move in metric steps either way. */
internal fun filterLength(
    meters: Float,
    decimals: Int,
    metric: Boolean = WeatherUnits.isMetric,
): String {
    val value = if (metric) meters else meters * FEET_PER_METER
    return "%.${decimals}f %s".format(value, if (metric) "m" else "ft")
}

private const val FEET_PER_METER = 3.28084f

@Composable
private fun PhoneGpxFilterSlider(
    text: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Text(text)
    Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.fillMaxWidth())
}
