package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceGpsTimingSettings
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfileSwitch
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelColumn
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsToggle
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingsSection

/** General settings > REC settings, in the watch's order: switches, then Dashboard, Source and Advanced. */
@Composable
internal fun PhoneRecordingGeneralSettings(
    general: MapToolsGeneralState,
    onOpenSection: (MapToolFeatureSettingsSection) -> Unit,
) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    MapToolPanelColumn(verticalSpacing = 8.dp) {
        PhoneRecordingPerActivity(controls) { PhoneRecordingAutoPauseSetting(it, context) }
        MapToolsMapsToggle(
            label = stringResource(R.string.phone_rec_with_guidance),
            checked = controls.settings.startWithGuidance,
            onCheckedChange = { enabled ->
                controls.preferences.save(controls.settings.copy(startWithGuidance = enabled))
            },
        )
        PhoneRecordingSavedActivitiesSwitch(controls)
        MapToolsSettingsSection(
            title = stringResource(R.string.phone_rec_dashboard),
            summary = stringResource(R.string.phone_rec_dashboard_summary),
            onClick = { onOpenSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD) },
        )
        MapToolsSettingsSection(
            title = stringResource(R.string.phone_rec_source),
            summary = stringResource(R.string.phone_rec_source_summary),
            onClick = { onOpenSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE) },
        )
        MapToolsSettingsSection(
            title = stringResource(R.string.phone_settings_advanced),
            summary = stringResource(R.string.phone_rec_advanced_summary),
            onClick = { onOpenSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED) },
        )
    }
}

/**
 * Hike | Bike over a [setting] each activity keeps for itself. It only picks which one is edited, starting on the
 * activity Record uses; Record's own switch is in the Record panel and card.
 */
@Composable
private fun PhoneRecordingPerActivity(
    controls: PhoneRecordingSettingsControls,
    setting: @Composable (PhoneRecordingSettingsControls) -> Unit,
) {
    var profile by rememberSaveable(controls.profile) { mutableStateOf(controls.profile) }
    PhoneActivityProfileSwitch(profile, tagPrefix = "rec-settings", onSelect = { profile = it })
    setting(controls.copy(profile = profile))
}

/** REC settings > Source: where elevation comes from, a Bluetooth heart-rate strap, and the phone's sensors. */
@Composable
internal fun PhoneRecordingSourceSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    MapToolPanelColumn(verticalSpacing = 8.dp) {
        PhoneRecordingElevationSettings(controls, general.sensorCapabilities, context)
        PhoneRecordingExternalSensors()
        MapToolsSensorCapabilities(general.sensorCapabilities)
    }
}

/** REC settings > Advanced: track smoothing and progress vibration. */
@Composable
internal fun PhoneRecordingAdvancedSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    MapToolPanelColumn(verticalSpacing = 8.dp) {
        PhoneRecordingPerActivity(controls) { PhoneRecordingSmoothingSetting(it, context) }
        PhoneRecordingProgressSettings(controls, context)
    }
}

/** General settings > GPS settings: the GPS profile and the fix intervals it sets. */
@Composable
internal fun PhoneRecordingGpsGeneralSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    MapToolPanelColumn(verticalSpacing = 8.dp) {
        PhoneRecordingGpsTimingSettings(controls, context)
        PhoneGuidanceGpsTimingSettings()
    }
}
