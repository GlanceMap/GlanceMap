package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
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
internal fun phoneGpxElevationFilterSettings(
    settings: PhoneMapGpxSettings,
    onSettingsChanged: (PhoneMapGpxSettings) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val filter = settings.elevationFilter
    val onFilter: (RecordingElevationProfileConfig) -> Unit = {
        onSettingsChanged(settings.copy(elevationFilter = it))
    }
    mapToolsMapsToggle(
        label = stringResource(R.string.phone_gpx_advanced_filter),
        checked = expanded,
        onCheckedChange = { expanded = it },
    )
    if (!expanded) return
    Text(stringResource(R.string.phone_gpx_advanced_filter_summary))
    mapToolsMapsToggle(
        label = stringResource(R.string.phone_gpx_filter_auto_adjust),
        checked = filter.autoAdjustPerGpx,
        onCheckedChange = { onFilter(filter.copy(autoAdjustPerGpx = it)) },
    )
    phoneGpxFilterSlider(
        text = stringResource(R.string.phone_gpx_filter_smoothing, filter.smoothingDistanceMeters),
        value = filter.smoothingDistanceMeters,
        range = phoneGpxSmoothingRange,
        onChange = { onFilter(filter.copy(smoothingDistanceMeters = it)) },
    )
    phoneGpxFilterSlider(
        text = stringResource(R.string.phone_gpx_filter_noise, filter.neutralDiffThresholdMeters),
        value = filter.neutralDiffThresholdMeters,
        range = phoneGpxNoiseRange,
        onChange = { onFilter(filter.copy(neutralDiffThresholdMeters = it)) },
    )
    phoneGpxFilterSlider(
        text = stringResource(R.string.phone_gpx_filter_trend, filter.trendActivationThresholdMeters),
        value = filter.trendActivationThresholdMeters,
        range = phoneGpxTrendRange,
        onChange = { onFilter(filter.copy(trendActivationThresholdMeters = it)) },
    )
}

@Composable
private fun phoneGpxFilterSlider(
    text: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Text(text)
    Slider(value = value, onValueChange = onChange, valueRange = range, modifier = Modifier.fillMaxWidth())
}
