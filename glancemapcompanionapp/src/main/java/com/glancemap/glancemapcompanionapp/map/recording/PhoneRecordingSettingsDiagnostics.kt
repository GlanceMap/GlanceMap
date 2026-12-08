package com.glancemap.glancemapcompanionapp.map.recording

import android.content.Context
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

private const val RECORDING_SETTINGS_SECTION_KEY = "recording_settings"
private const val RECORDING_SETTINGS_SECTION_TITLE = "Recording settings"
private const val RECORDING_SETTINGS_LOG_TAG = "PhoneRecording"

/** One log line with the settings a recording runs with, for the profile it records. */
internal fun PhoneRecordingSettings.diagnosticSummary(profile: PhoneActivityProfile): String =
    "profile=${profile.storageValue} auto_pause=${autoPauseMode(profile)} gps_preset=$gpsUsageProfile " +
        "screen_on_s=$screenOnIntervalSeconds screen_off_s=$screenOffIntervalSeconds " +
        "smoothing=${smoothingMode(profile)} elevation=$elevationSource progress=$progressVibrationMode " +
        "progress_distance_m=$progressDistanceMeters progress_time_min=$progressTimeMinutes"

internal fun PhoneRecordingSettings.reportSection(
    source: String,
    profile: PhoneActivityProfile?,
): String =
    buildString {
        appendLine(RECORDING_SETTINGS_SECTION_TITLE)
        appendLine("Source: $source")
        profile?.let { appendLine("Profile: ${it.storageValue}") }
        appendLine("Hike auto-pause: $hikeAutoPauseMode")
        appendLine("Bike auto-pause: $bikeAutoPauseMode")
        appendLine("GPS preset: $gpsUsageProfile")
        appendLine("GPS interval screen on: $screenOnIntervalSeconds s")
        appendLine("GPS interval screen off: $screenOffIntervalSeconds s")
        appendLine("Hike smoothing: $hikeSmoothingMode")
        appendLine("Bike smoothing: $bikeSmoothingMode")
        appendLine("Elevation source: $elevationSource")
        appendLine("Progress vibration: $progressVibrationMode")
        appendLine("Progress distance: $progressDistanceMeters m")
        append("Progress time: $progressTimeMinutes min")
    }

/**
 * Records the settings a recording runs with in the debug capture: a log line for when they took effect and the
 * capture's section, so a report shows them even when it is exported after the recording ended.
 */
internal fun recordPhoneRecordingSettings(
    settings: PhoneRecordingSettings,
    profile: PhoneActivityProfile,
    reason: String,
) {
    PhoneDebugCapture.log(
        RECORDING_SETTINGS_LOG_TAG,
        "recording_settings reason=$reason ${settings.diagnosticSummary(profile)}",
    )
    PhoneDebugCapture.updateSection(
        RECORDING_SETTINGS_SECTION_KEY,
        settings.reportSection(source = "recording ($reason)", profile = profile),
    )
}

/** The section a report shows when its capture recorded none: the active recording's settings, else the saved ones. */
internal fun phoneRecordingSettingsExportSection(context: Context): String {
    val recording = PhoneRecordingSessionStore.state.value
    return if (recording.session.isActive) {
        recording.settings.reportSection(source = "active recording at export", profile = recording.activityProfile)
    } else {
        PhoneRecordingSettingsPreferences(context).load().reportSection(source = "saved at export", profile = null)
    }
}
