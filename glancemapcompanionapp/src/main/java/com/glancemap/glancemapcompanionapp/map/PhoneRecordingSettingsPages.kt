package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** General settings > REC settings, in the watch's order: switches, then Dashboard, Source and Advanced. */
@Composable
internal fun phoneRecordingGeneralSettings(
    general: MapToolsGeneralState,
    onOpenSection: (MapToolFeatureSettingsSection) -> Unit,
) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    mapToolPanelColumn(verticalSpacing = 8.dp) {
        phoneRecordingAutoPauseSetting(controls, context)
        mapToolsMapsToggle(
            label = stringResource(R.string.phone_rec_with_guidance),
            checked = controls.settings.startWithGuidance,
            onCheckedChange = { enabled ->
                controls.preferences.save(controls.settings.copy(startWithGuidance = enabled))
            },
        )
        phoneRecordingSavedActivitiesSwitch(controls)
        mapToolsSettingsSection(
            title = stringResource(R.string.phone_rec_dashboard),
            summary = stringResource(R.string.phone_rec_dashboard_summary),
            onClick = { onOpenSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD) },
        )
        mapToolsSettingsSection(
            title = stringResource(R.string.phone_rec_source),
            summary = stringResource(R.string.phone_rec_source_summary),
            onClick = { onOpenSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE) },
        )
        mapToolsSettingsSection(
            title = stringResource(R.string.phone_settings_advanced),
            summary = stringResource(R.string.phone_rec_advanced_summary),
            onClick = { onOpenSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED) },
        )
    }
}

/** REC settings > Source: where recorded elevation comes from, and the phone's sensors. */
@Composable
internal fun phoneRecordingSourceSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    mapToolPanelColumn(verticalSpacing = 8.dp) {
        phoneRecordingElevationSettings(controls, general.sensorCapabilities, context)
        mapToolsSensorCapabilities(general.sensorCapabilities)
    }
}

/** REC settings > Advanced: track smoothing and progress vibration. */
@Composable
internal fun phoneRecordingAdvancedSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    mapToolPanelColumn(verticalSpacing = 8.dp) {
        phoneRecordingSmoothingSetting(controls, context)
        phoneRecordingProgressSettings(controls, context)
    }
}

/** General settings > GPS settings: the GPS profile and the fix intervals it sets. */
@Composable
internal fun phoneRecordingGpsGeneralSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    mapToolPanelColumn(verticalSpacing = 8.dp) {
        phoneRecordingGpsTimingSettings(controls, context)
        phoneGuidanceGpsTimingSettings()
    }
}
