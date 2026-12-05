package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.trailcore.recording.RecordingSettings

internal const val PHONE_GUIDANCE_GPS_AUTOMATIC = 0

internal val phoneGuidanceScreenOnGpsOptions: List<Int>
    get() = listOf(PHONE_GUIDANCE_GPS_AUTOMATIC) + RecordingSettings.recordingGpsFixedIntervalSecondsOptions

internal val phoneGuidanceScreenOffGpsOptions: List<Int>
    get() =
        listOf(
            RecordingSettings.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS,
            RecordingSettings.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS,
        ) + RecordingSettings.recordingGpsFixedIntervalSecondsOptions

/** Guidance GPS interval after the user's timing choices; [automaticMs] is the shared activity policy. */
internal fun phoneGuidanceGpsIntervalMs(
    settings: PhoneGuidanceFeedbackSettings,
    screenOn: Boolean,
    automaticMs: (screenOn: Boolean) -> Long,
): Long {
    val seconds = if (screenOn) settings.screenOnGpsSeconds else settings.screenOffGpsSeconds
    return when {
        seconds > 0 -> seconds * 1_000L
        !screenOn && seconds == RecordingSettings.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS ->
            phoneGuidanceGpsIntervalMs(settings, screenOn = true, automaticMs = automaticMs)
        else -> automaticMs(screenOn)
    }
}

/** Extra batching delay for guidance alone with the screen off. A recording is never batched by this setting. */
internal fun phoneGuidanceBatchDelayMs(
    settings: PhoneGuidanceFeedbackSettings,
    screenOn: Boolean,
    recordingNeedsLocation: Boolean,
    intervalMs: Long,
): Long = if (settings.screenOffSaverEnabled && !screenOn && !recordingNeedsLocation) intervalMs * 2L else 0L

/** GPS settings > turn-by-turn: guidance fix intervals, separate from the recording intervals. */
@Composable
internal fun PhoneGuidanceGpsTimingSettings() {
    val context = LocalContext.current
    val preferences = remember(context) { PhoneGuidanceFeedbackPreferences(context) }
    var settings by remember(context) { mutableStateOf(preferences.load()) }
    val onChange: (PhoneGuidanceFeedbackSettings) -> Unit = {
        settings = it
        preferences.save(it)
    }
    Text(stringResource(R.string.phone_settings_turn_by_turn))
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_gps_screen_on),
        selectedLabel = screenOnLabel(settings.screenOnGpsSeconds),
        options = phoneGuidanceScreenOnGpsOptions.map { it to screenOnLabel(it) },
        onSelect = { onChange(settings.copy(screenOnGpsSeconds = it)) },
    )
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_gps_screen_off),
        selectedLabel = screenOffLabel(settings.screenOffGpsSeconds),
        options = phoneGuidanceScreenOffGpsOptions.map { it to screenOffLabel(it) },
        onSelect = { onChange(settings.copy(screenOffGpsSeconds = it)) },
    )
}

@Composable
private fun screenOnLabel(seconds: Int): String =
    if (seconds == PHONE_GUIDANCE_GPS_AUTOMATIC) {
        stringResource(R.string.phone_gps_automatic)
    } else {
        stringResource(R.string.phone_guidance_interval_seconds, seconds)
    }

@Composable
private fun screenOffLabel(seconds: Int): String =
    when (seconds) {
        RecordingSettings.GPS_INTERVAL_ADAPTIVE_SCREEN_OFF_SECONDS -> stringResource(R.string.phone_gps_adaptive)
        RecordingSettings.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS ->
            stringResource(R.string.phone_gps_same_as_screen_on)
        else -> stringResource(R.string.phone_guidance_interval_seconds, seconds)
    }
