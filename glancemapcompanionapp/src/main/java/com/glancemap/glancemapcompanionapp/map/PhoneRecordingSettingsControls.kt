package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.recording.RecordingSettings

/** Shared recording-settings inputs so the live REC panel and General settings pages edit one state. */
internal data class PhoneRecordingSettingsControls(
    val settings: PhoneRecordingSettings,
    val preferences: PhoneRecordingSettingsPreferences,
    val active: Boolean,
    val profile: PhoneActivityProfile,
    val isMetric: Boolean,
)

@Composable
internal fun rememberPhoneRecordingSettingsControls(general: MapToolsGeneralState): PhoneRecordingSettingsControls {
    val context = LocalContext.current
    val recording by PhoneRecordingSessionStore.state.collectAsState()
    val settings by PhoneRecordingSettingsState.state.collectAsState()
    val preferences = remember(context) { PhoneRecordingSettingsPreferences(context) }

    LaunchedEffect(context) {
        val loaded = preferences.load()
        PhoneRecordingSettingsState.publish(
            loaded.withGpsPreset(general.settings.activityProfile, loaded.gpsUsageProfile),
        )
        // Existing active service/draft is restored; opening this panel never starts a new recording.
        context.startService(
            Intent(context, PhoneRecordingService::class.java).setAction(PhoneRecordingService.ACTION_RESTORE),
        )
    }

    val active = recording.session.isActive
    return PhoneRecordingSettingsControls(
        settings = settings,
        preferences = preferences,
        active = active,
        profile = if (active) recording.activityProfile else general.settings.activityProfile,
        isMetric = general.settings.isMetric,
    )
}

/** General settings > Recording: the REC panel's recording options plus the phone's sensor capabilities. */
@Composable
internal fun phoneRecordingGeneralSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    mapToolPanelColumn(verticalSpacing = 8.dp) {
        phoneRecordingFeedbackSettings(controls, context)
        phoneRecordingSavedActivitiesSwitch(controls)
        Text(stringResource(R.string.phone_rec_settings_elevation_sensors))
        phoneRecordingElevationSettings(controls, general.sensorCapabilities, context)
        mapToolsSensorCapabilities(general.sensorCapabilities)
    }
}

/** General settings > GPS: the recording GPS preset, fix intervals and track smoothing. */
@Composable
internal fun phoneRecordingGpsGeneralSettings(general: MapToolsGeneralState) {
    val context = LocalContext.current
    val controls = rememberPhoneRecordingSettingsControls(general)
    mapToolPanelColumn(verticalSpacing = 8.dp) {
        phoneRecordingGpsTrackSettings(controls, context)
    }
}

@Composable
internal fun phoneRecordingSavedActivitiesSwitch(controls: PhoneRecordingSettingsControls) {
    val settings = controls.settings
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.phone_rec_show_saved_activities))
        Switch(
            checked = settings.showSavedActivities,
            onCheckedChange = { enabled ->
                PhoneRecordingSettingsState.publish(
                    controls.preferences.save(settings.copy(showSavedActivities = enabled)),
                )
            },
        )
    }
}

@Composable
internal fun phoneRecordingFeedbackSettings(
    controls: PhoneRecordingSettingsControls,
    context: Context,
) {
    val settings = controls.settings
    val profile = controls.profile
    val active = controls.active
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.phone_rec_auto_pause, profileLabel(context, profile)))
        Switch(
            enabled = !active,
            checked = settings.autoPauseMode(profile) != RecordingSettings.RECORDING_AUTO_PAUSE_OFF,
            onCheckedChange = { enabled ->
                val value =
                    if (enabled) {
                        RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS
                    } else {
                        RecordingSettings.RECORDING_AUTO_PAUSE_OFF
                    }
                PhoneRecordingSettingsState.publish(
                    controls.preferences.save(
                        if (profile == PhoneActivityProfile.BIKE) {
                            settings.copy(bikeAutoPauseMode = value)
                        } else {
                            settings.copy(hikeAutoPauseMode = value)
                        },
                    ),
                )
            },
        )
    }
    OutlinedButton(enabled = !active, onClick = {
        val modes =
            listOf(
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_OFF,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_DISTANCE_500_METERS,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_DISTANCE_1_KILOMETER,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_DISTANCE_2_KILOMETERS,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_DISTANCE_5_KILOMETERS,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_TIME_15_MINUTES,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_TIME_30_MINUTES,
                RecordingSettings.RECORDING_PROGRESS_VIBRATION_TIME_60_MINUTES,
            )
        val index = modes.indexOf(settings.progressVibrationMode).coerceAtLeast(0)
        PhoneRecordingSettingsState.publish(
            controls.preferences.save(settings.withProgressVibrationMode(modes[(index + 1) % modes.size])),
        )
    }) {
        Text(
            stringResource(
                R.string.phone_rec_progress_vibration,
                vibrationLabel(context, settings, controls.isMetric),
            ),
        )
    }
}

@Composable
@Suppress("LongMethod") // Four sibling GPS controls stay together so their custom-preset handling stays aligned.
internal fun phoneRecordingGpsTrackSettings(
    controls: PhoneRecordingSettingsControls,
    context: Context,
) {
    val settings = controls.settings
    val profile = controls.profile
    val active = controls.active
    val preferences = controls.preferences
    OutlinedButton(enabled = !active, onClick = {
        val profiles =
            listOf(
                RecordingSettings.GPS_USAGE_PROFILE_BEST_TRACE,
                RecordingSettings.GPS_USAGE_PROFILE_BALANCED,
                RecordingSettings.GPS_USAGE_PROFILE_LONG_BATTERY,
            )
        val next = profiles[(profiles.indexOf(settings.gpsUsageProfile).coerceAtLeast(0) + 1) % profiles.size]
        PhoneRecordingSettingsState.publish(preferences.applyGpsPreset(settings, profile, next))
    }) {
        Text(stringResource(R.string.phone_rec_gps_preset, gpsPresetLabel(context, settings.gpsUsageProfile)))
    }
    phoneRecordingIntervalSlider(
        spec =
            PhoneRecordingIntervalSliderSpec(
                title = stringResource(R.string.phone_rec_screen_on_interval),
                seconds = settings.screenOnIntervalSeconds,
                options = phoneRecordingScreenOnIntervalOptions,
                testTag = "rec-screen-on-interval",
            ),
        enabled = !active,
    ) { seconds ->
        PhoneRecordingSettingsState.publish(
            preferences.save(
                settings.copy(
                    gpsUsageProfile = RecordingSettings.GPS_USAGE_PROFILE_CUSTOM,
                    screenOnIntervalSeconds = seconds,
                ),
            ),
        )
    }
    phoneRecordingIntervalSlider(
        spec =
            PhoneRecordingIntervalSliderSpec(
                title = stringResource(R.string.phone_rec_screen_off_interval),
                seconds = settings.screenOffIntervalSeconds,
                options = phoneRecordingScreenOffIntervalOptions,
                testTag = "rec-screen-off-interval",
            ),
        enabled = !active,
    ) { seconds ->
        PhoneRecordingSettingsState.publish(
            preferences.save(
                settings.copy(
                    gpsUsageProfile = RecordingSettings.GPS_USAGE_PROFILE_CUSTOM,
                    screenOffIntervalSeconds = seconds,
                ),
            ),
        )
    }
    OutlinedButton(enabled = !active, onClick = {
        val choices =
            listOf(
                RecordingSettings.RECORDING_TRACK_SMOOTHING_OFF,
                RecordingSettings.RECORDING_TRACK_SMOOTHING_ADAPTIVE,
                RecordingSettings.RECORDING_TRACK_SMOOTHING_STRONG,
            )
        val current = settings.smoothingMode(profile)
        val next = choices[(choices.indexOf(current).coerceAtLeast(0) + 1) % choices.size]
        PhoneRecordingSettingsState.publish(
            preferences.save(
                if (profile == PhoneActivityProfile.BIKE) {
                    settings.copy(bikeSmoothingMode = next)
                } else {
                    settings.copy(hikeSmoothingMode = next)
                },
            ),
        )
    }) {
        Text(
            stringResource(
                R.string.phone_rec_smoothing,
                profileLabel(context, profile),
                smoothingLabel(context, settings.smoothingMode(profile)),
            ),
        )
    }
}

@Composable
internal fun phoneRecordingElevationSettings(
    controls: PhoneRecordingSettingsControls,
    capabilities: PhoneSensorCapabilities,
    context: Context,
) {
    val settings = controls.settings
    OutlinedButton(enabled = !controls.active, onClick = {
        val sources =
            listOf(
                RecordingSettings.RECORDING_ELEVATION_SOURCE_AUTO,
                RecordingSettings.RECORDING_ELEVATION_SOURCE_DEM,
                RecordingSettings.RECORDING_ELEVATION_SOURCE_GPS,
                RecordingSettings.RECORDING_SOURCE_DISABLED,
            )
        val index = sources.indexOf(settings.elevationSource).coerceAtLeast(0)
        PhoneRecordingSettingsState.publish(
            controls.preferences.save(settings.copy(elevationSource = sources[(index + 1) % sources.size])),
        )
    }) {
        Text(
            stringResource(
                R.string.phone_rec_elevation_source,
                elevationLabel(context, settings.elevationSource),
            ),
        )
    }
    val sensors =
        buildList {
            if (capabilities.barometerAvailable) {
                add(stringResource(R.string.phone_rec_sensor_barometer))
            }
            if (capabilities.stepCounterAvailable) {
                add(stringResource(R.string.phone_rec_sensor_step_counter))
            }
            if (capabilities.gpsAvailable) add(stringResource(R.string.phone_rec_sensor_gps))
        }.ifEmpty { listOf(stringResource(R.string.phone_rec_sensor_gps_fallback)) }.joinToString()
    Text(stringResource(R.string.phone_rec_sensor_status, sensors))
    if (!capabilities.barometerAvailable) {
        Text(stringResource(R.string.phone_rec_no_elevation_sensor))
    }
}
