package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.recording.RecordingCaptureMetadata
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class PhoneRecordingUiState(
    val session: RecordingSessionLifecycleState = RecordingSessionLifecycleState(),
    val activityProfile: PhoneActivityProfile = PhoneActivityProfile.HIKE,
    val points: List<RecordingPoint> = emptyList(),
    val pointsRevision: Long = 0L,
    val pointsBaseRevision: Long = 0L,
    val pointsChangedFromIndex: Int = 0,
    val segmentStartIndices: List<Int> = emptyList(),
    val distanceMeters: Double = 0.0,
    val latestLocation: PhoneMapLocation? = null,
    val locationUpdatesActive: Boolean = false,
    val locationIntervalMillis: Long? = null,
    val settings: PhoneRecordingSettings = PhoneRecordingSettings(),
    val message: PhoneRecordingMessage = PhoneRecordingMessage.IDLE,
    val rejectedFixCount: Int = 0,
) {
    val isActive: Boolean get() = session.isActive
}

internal data class PhoneRecordingLiveSteps(
    val generation: Long = 0L,
    val count: Int? = null,
)

internal enum class PhoneRecordingMessage {
    IDLE,
    RECORDING,
    PAUSED,
    SAVING,
    SAVE_FAILED,
    DRAFT_UNREADABLE,
    SAVED,
    PERMISSION_REQUIRED,
    LOCATION_UNAVAILABLE,
}

/** The service owns recording state; the UI only observes it. */
internal object PhoneRecordingSessionStore {
    private val mutableState = MutableStateFlow(PhoneRecordingUiState())
    val state: StateFlow<PhoneRecordingUiState> = mutableState.asStateFlow()
    private val mutableSteps = MutableStateFlow(PhoneRecordingLiveSteps())
    val steps: StateFlow<PhoneRecordingLiveSteps> = mutableSteps.asStateFlow()

    fun publish(value: PhoneRecordingUiState) {
        mutableState.value = value
    }

    fun publishSteps(
        generation: Long,
        count: Int?,
    ) {
        mutableSteps.value = PhoneRecordingLiveSteps(generation, count)
    }
}

internal data class PhoneRecordingDraft(
    val startedAtMillis: Long,
    val pausedAtMillis: Long?,
    val accumulatedPausedMillis: Long,
    val paused: Boolean,
    val autoPaused: Boolean,
    val points: List<RecordingPoint>,
    val lastAcceptedElapsedRealtimeMillis: Long?,
    val distanceMeters: Double,
    val settings: PhoneRecordingSettings,
    val activityProfile: String? = null,
    val recordingId: String? = null,
    val autoPauseStartedAtElapsedRealtimeMillis: Long? = null,
    val gpsActiveDurationMillis: Long = 0L,
    val sessionStepCount: Int? = null,
    val captureMetadata: RecordingCaptureMetadata? = null,
)
