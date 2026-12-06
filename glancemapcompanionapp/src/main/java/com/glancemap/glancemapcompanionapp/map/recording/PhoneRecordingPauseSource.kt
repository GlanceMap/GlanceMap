package com.glancemap.glancemapcompanionapp.map.recording

import android.content.Context
import android.content.Intent

/**
 * What asked for a manual pause, logged with `session_paused`. Auto-pause logs `session_auto_paused` instead, so
 * a pause the hiker did not expect can be traced to its control: the Pause buttons, the notification, or Stop,
 * whose prompt pauses the recording while it is open.
 */
internal enum class PhoneRecordingPauseSource(
    val value: String,
) {
    BUTTON("button"),
    NOTIFICATION("notification"),
    STOP_PROMPT("stop_prompt"),
    UNKNOWN("unknown"),
    ;

    companion object {
        fun of(value: String?): PhoneRecordingPauseSource = entries.firstOrNull { it.value == value } ?: UNKNOWN
    }
}

internal const val EXTRA_PHONE_RECORDING_PAUSE_SOURCE = "com.glancemap.glancemapcompanionapp.map.rec.PAUSE_SOURCE"

internal fun Intent.phoneRecordingPauseSource(): PhoneRecordingPauseSource {
    val value = getStringExtra(EXTRA_PHONE_RECORDING_PAUSE_SOURCE)
    return PhoneRecordingPauseSource.of(value)
}

/** Pauses or resumes the phone recording from a control in the app. */
internal fun requestPhoneRecordingPauseOrResume(
    context: Context,
    paused: Boolean,
    source: PhoneRecordingPauseSource,
) {
    if (paused) {
        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_RESUME)
    } else {
        context.startService(
            Intent(context, PhoneRecordingService::class.java)
                .setAction(PhoneRecordingService.ACTION_PAUSE)
                .putExtra(EXTRA_PHONE_RECORDING_PAUSE_SOURCE, source.value),
        )
    }
}
