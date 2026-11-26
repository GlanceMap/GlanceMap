package com.glancemap.glancemapcompanionapp.map

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** General settings > REC settings, in the watch's order, with the phone's sensor capabilities last. */
@Composable
internal fun phoneRecordingGeneralSettings(
    general: MapToolsGeneralState,
    onOpenDashboard: () -> Unit,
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
            onClick = onOpenDashboard,
        )
        Text(stringResource(R.string.phone_rec_settings_elevation_sensors))
        phoneRecordingElevationSettings(controls, general.sensorCapabilities, context)
        Text(stringResource(R.string.phone_settings_advanced))
        phoneRecordingSmoothingSetting(controls, context)
        phoneRecordingProgressSettings(controls, context)
        mapToolsSensorCapabilities(general.sensorCapabilities)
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
