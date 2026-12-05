package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassHeadingSourceMode
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassPipeline
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassProviderMode
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSettingsMode
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapNorthReferenceMode
import com.glancemap.glancemapcompanionapp.map.storage.labelResource

@Composable
@Suppress("LongMethod") // Compass controls intentionally mirror the watch settings in one panel.
internal fun MapToolsCompassSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    val compass = state.compassSettings
    val compassState = state.compassState
    Text(stringResource(R.string.map_tools_maps_compass_heading))
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_compass_provider),
        selectedLabel = stringResource(compass.providerMode.localizedLabelResource()),
        options =
            PhoneCompassProviderMode.entries.map { mode ->
                mode to stringResource(mode.localizedLabelResource())
            },
        onSelect = { mode -> actions.onCompassSettingsChanged(compass.copy(providerMode = mode)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_north_reference),
        selectedLabel = stringResource(state.settings.northReferenceMode.labelResource()),
        options =
            PhoneMapNorthReferenceMode.entries.map { mode ->
                mode to stringResource(mode.labelResource())
            },
        onSelect = { mode -> actions.onSettingsChanged(state.settings.copy(northReferenceMode = mode)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_maps_compass_settings_mode),
        selectedLabel = stringResource(compass.settingsMode.localizedLabelResource()),
        options =
            PhoneCompassSettingsMode.entries.map { mode ->
                mode to stringResource(mode.localizedLabelResource())
            },
        onSelect = { mode -> actions.onCompassSettingsChanged(compass.copy(settingsMode = mode)) },
    )
    if (compass.settingsMode == PhoneCompassSettingsMode.ADVANCED) {
        MapToolsMapSettingPicker(
            label = stringResource(R.string.map_tools_maps_compass_heading_source),
            selectedLabel = stringResource(compass.headingSourceMode.localizedLabelResource()),
            options =
                PhoneCompassHeadingSourceMode.entries.map { mode ->
                    mode to
                        stringResource(mode.localizedLabelResource())
                },
            onSelect = { mode -> actions.onCompassSettingsChanged(compass.copy(headingSourceMode = mode)) },
        )
    }
    Text(
        stringResource(
            R.string.map_tools_maps_compass_accuracy,
            stringResource(phoneCompassAccuracyLabelResource(compassState.accuracy)),
        ),
    )
    Text(
        stringResource(
            R.string.map_tools_maps_compass_source,
            stringResource(compassState.pipeline.localizedLabelResource()),
        ),
    )
    if (compass.calibrationAlertsEnabled && compassState.calibrationRecommended) {
        Text(stringResource(R.string.map_tools_maps_compass_calibration_needed))
    }
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_compass_calibration_alerts),
        checked = compass.calibrationAlertsEnabled,
        onCheckedChange = { enabled ->
            actions.onCompassSettingsChanged(compass.copy(calibrationAlertsEnabled = enabled))
        },
    )
    MapToolsMapsToggle(
        label = stringResource(R.string.map_tools_maps_compass_accuracy_display),
        checked = compass.accuracyDisplayEnabled,
        onCheckedChange = { enabled ->
            actions.onCompassSettingsChanged(compass.copy(accuracyDisplayEnabled = enabled))
        },
    )
    OutlinedButton(onClick = actions.onCalibrateCompass, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.map_tools_maps_compass_recalibrate))
    }
    Text(stringResource(R.string.phone_compass_help_title))
    Text(stringResource(R.string.phone_compass_help))
}

private fun PhoneMapNorthReferenceMode.labelResource(): Int =
    when (this) {
        PhoneMapNorthReferenceMode.TRUE -> R.string.map_tools_maps_north_reference_true
        PhoneMapNorthReferenceMode.MAGNETIC -> R.string.map_tools_maps_north_reference_magnetic
    }

private fun PhoneCompassProviderMode.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassProviderMode.GOOGLE_FUSED -> R.string.compass_label_google_fused_default
        PhoneCompassProviderMode.SENSOR_MANAGER -> R.string.compass_label_android_sensors
    }

private fun PhoneCompassSettingsMode.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassSettingsMode.AUTOMATIC -> R.string.compass_label_automatic_recommended
        PhoneCompassSettingsMode.ADVANCED -> R.string.compass_label_advanced
    }

private fun PhoneCompassHeadingSourceMode.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassHeadingSourceMode.AUTO -> R.string.compass_label_auto_recommended
        PhoneCompassHeadingSourceMode.TYPE_HEADING -> R.string.compass_label_heading_sensor
        PhoneCompassHeadingSourceMode.ROTATION_VECTOR -> R.string.compass_label_rotation_vector
        PhoneCompassHeadingSourceMode.MAGNETOMETER -> R.string.compass_label_magnetometer_accelerometer
    }

private fun PhoneCompassPipeline.localizedLabelResource(): Int =
    when (this) {
        PhoneCompassPipeline.NONE -> R.string.map_tools_settings_sensor_unavailable
        PhoneCompassPipeline.GOOGLE_FUSED -> R.string.compass_label_google_fused
        PhoneCompassPipeline.ROTATION_VECTOR -> R.string.compass_label_rotation_vector
        PhoneCompassPipeline.HEADING_SENSOR -> R.string.compass_label_heading_sensor
        PhoneCompassPipeline.MAG_ACCEL_FALLBACK -> R.string.compass_label_magnetometer_accelerometer
    }

private fun phoneCompassAccuracyLabelResource(accuracy: Int): Int =
    when (accuracy) {
        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.compass_accuracy_high
        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.map_tools_poi_icon_size_medium
        android.hardware.SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.compass_accuracy_low
        else -> R.string.map_tools_settings_sensor_unavailable
    }
