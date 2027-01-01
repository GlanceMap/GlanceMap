package com.glancemap.glancemapwearos.presentation.features.recording

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.glancemap.trailcore.recording.shouldMonitorRecordingAutoResume
import kotlinx.coroutines.flow.StateFlow

/** Whether and how a recording runs, without its track, so a new position composes nothing that only needs this. */
internal data class RecordingRunState(
    val active: Boolean,
    val paused: Boolean,
    val autoPaused: Boolean,
    val recordingAutoPauseEnabled: Boolean,
    val saving: Boolean,
    val activityProfile: String,
) {
    fun isPausedForAutoResumeMonitoring(autoPauseEnabled: Boolean): Boolean =
        shouldMonitorRecordingAutoResume(
            active = active,
            paused = paused,
            autoPaused = autoPaused,
            autoPauseEnabled = autoPauseEnabled,
        )
}

internal fun TraceRecordingUiState.runState() =
    RecordingRunState(
        active = active,
        paused = paused,
        autoPaused = autoPaused,
        recordingAutoPauseEnabled = recordingAutoPauseEnabled,
        saving = saving,
        activityProfile = activityProfile,
    )

@Composable
internal fun rememberRecordingRunState(recording: StateFlow<TraceRecordingUiState>): RecordingRunState {
    val full = recording.collectAsState()
    val runState by remember(full) { derivedStateOf { full.value.runState() } }
    return runState
}
