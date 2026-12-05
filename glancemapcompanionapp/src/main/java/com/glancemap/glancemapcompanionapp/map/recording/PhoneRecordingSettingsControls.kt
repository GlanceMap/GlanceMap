package com.glancemap.glancemapcompanionapp.map.recording

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.PhoneRecordingService
import com.glancemap.glancemapcompanionapp.map.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.compass.PhoneSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.glancemapcompanionapp.map.tools.mapToolsSettingDropdown
import com.glancemap.trailcore.recording.RecordingSettings
import kotlin.math.roundToInt

/** GPS presets in the watch's order. */
internal val phoneRecordingGpsPresetOptions =
    listOf(
        RecordingSettings.GPS_USAGE_PROFILE_BALANCED,
        RecordingSettings.GPS_USAGE_PROFILE_BEST_TRACE,
        RecordingSettings.GPS_USAGE_PROFILE_LONG_BATTERY,
        RecordingSettings.GPS_USAGE_PROFILE_CUSTOM,
    )

/** Track smoothing modes in the watch's order. */
internal val phoneRecordingSmoothingOptions =
    listOf(
        RecordingSettings.RECORDING_TRACK_SMOOTHING_OFF,
        RecordingSettings.RECORDING_TRACK_SMOOTHING_ADAPTIVE,
        RecordingSettings.RECORDING_TRACK_SMOOTHING_STRONG,
    )

/** Elevation sources in the watch's order, then Off, which the watch offers as a separate switch. */
internal val phoneRecordingElevationOptions =
    listOf(
        RecordingSettings.RECORDING_ELEVATION_SOURCE_AUTO,
        RecordingSettings.RECORDING_ELEVATION_SOURCE_DEM,
        RecordingSettings.RECORDING_ELEVATION_SOURCE_GPS,
        RecordingSettings.RECORDING_SOURCE_DISABLED,
    )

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
    phoneRecordingAutoPauseSetting(controls, context)
    phoneRecordingProgressSettings(controls, context)
}

@Composable
internal fun phoneRecordingAutoPauseSetting(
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
}

@Composable
internal fun phoneRecordingProgressSettings(
    controls: PhoneRecordingSettingsControls,
    context: Context,
) {
    val settings = controls.settings
    val active = controls.active
    val progress = settings.progressVibrationSettings()
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.phone_rec_distance_vibration))
        Switch(
            enabled = !active,
            checked = progress.distanceEnabled,
            onCheckedChange = { enabled ->
                controls.preferences.save(settings.withProgressVibrationEnabled(enabled, progress.timeEnabled))
            },
        )
    }
    if (progress.distanceEnabled) {
        phoneRecordingProgressInterval(
            value = progress.distanceMeters,
            options = RecordingSettings.recordingProgressVibrationDistanceMetersOptions,
            enabled = !active,
            label = { value ->
                context.getString(
                    R.string.phone_rec_vibration_every_distance,
                    formatRecordingDistance(context, value.toDouble(), controls.isMetric),
                )
            },
            onChange = { controls.preferences.save(settings.copy(progressDistanceMeters = it)) },
        )
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.phone_rec_time_vibration))
        Switch(
            enabled = !active,
            checked = progress.timeEnabled,
            onCheckedChange = { enabled ->
                controls.preferences.save(settings.withProgressVibrationEnabled(progress.distanceEnabled, enabled))
            },
        )
    }
    if (progress.timeEnabled) {
        phoneRecordingProgressInterval(
            value = progress.timeMinutes,
            options = RecordingSettings.recordingProgressVibrationTimeMinutesOptions,
            enabled = !active,
            label = { value -> context.getString(R.string.phone_rec_vibration_every_minutes, value) },
            onChange = { controls.preferences.save(settings.copy(progressTimeMinutes = it)) },
        )
    }
}

@Composable
private fun phoneRecordingProgressInterval(
    value: Int,
    options: List<Int>,
    enabled: Boolean,
    label: (Int) -> String,
    onChange: (Int) -> Unit,
) {
    var index by remember(value, options) { mutableIntStateOf(options.indexOf(value).coerceAtLeast(0)) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label(options[index]))
        Slider(
            value = index.toFloat(),
            onValueChange = { index = it.roundToInt().coerceIn(options.indices) },
            onValueChangeFinished = { if (options[index] != value) onChange(options[index]) },
            valueRange = 0f..options.lastIndex.toFloat(),
            steps = (options.size - 2).coerceAtLeast(0),
            enabled = enabled,
        )
    }
}

@Composable
internal fun phoneRecordingGpsTrackSettings(
    controls: PhoneRecordingSettingsControls,
    context: Context,
) {
    phoneRecordingGpsTimingSettings(controls, context)
    phoneRecordingSmoothingSetting(controls, context)
}

@Composable
internal fun phoneRecordingGpsTimingSettings(
    controls: PhoneRecordingSettingsControls,
    context: Context,
) {
    val settings = controls.settings
    val profile = controls.profile
    val active = controls.active
    val preferences = controls.preferences
    mapToolsSettingDropdown(
        text = stringResource(R.string.phone_rec_gps_preset, gpsPresetLabel(context, settings.gpsUsageProfile)),
        options = phoneRecordingGpsPresetOptions.map { it to gpsPresetLabel(context, it) },
        enabled = !active,
        onSelect = { preset ->
            PhoneRecordingSettingsState.publish(preferences.applyGpsPreset(settings, profile, preset))
        },
    )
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
}

@Composable
internal fun phoneRecordingSmoothingSetting(
    controls: PhoneRecordingSettingsControls,
    context: Context,
) {
    val settings = controls.settings
    val profile = controls.profile
    val active = controls.active
    val preferences = controls.preferences
    mapToolsSettingDropdown(
        text =
            stringResource(
                R.string.phone_rec_smoothing,
                profileLabel(context, profile),
                smoothingLabel(context, settings.smoothingMode(profile)),
            ),
        options = phoneRecordingSmoothingOptions.map { it to smoothingLabel(context, it) },
        enabled = !active,
        onSelect = { mode ->
            PhoneRecordingSettingsState.publish(
                preferences.save(
                    if (profile == PhoneActivityProfile.BIKE) {
                        settings.copy(bikeSmoothingMode = mode)
                    } else {
                        settings.copy(hikeSmoothingMode = mode)
                    },
                ),
            )
        },
    )
}

@Composable
internal fun phoneRecordingElevationSettings(
    controls: PhoneRecordingSettingsControls,
    capabilities: PhoneSensorCapabilities,
    context: Context,
) {
    val settings = controls.settings
    mapToolsSettingDropdown(
        text =
            stringResource(
                R.string.phone_rec_elevation_source,
                elevationLabel(context, settings.elevationSource),
            ),
        options = phoneRecordingElevationOptions.map { it to elevationLabel(context, it) },
        enabled = !controls.active,
        onSelect = { source ->
            PhoneRecordingSettingsState.publish(controls.preferences.save(settings.copy(elevationSource = source)))
        },
    )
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
