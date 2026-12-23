package com.glancemap.glancemapcompanionapp.livetracking

import com.glancemap.trailcore.recording.RecordingSessionLifecycleState

/** What must outlive the process: a recording and a live-tracking session are both restored after it was killed. */
internal interface LiveTrackingRecordingMemory {
    var lastRecordingStartedAtMillis: Long
    var recordingStartedLiveTracking: Boolean
}

internal enum class LiveTrackingRecordingCommand { START, STOP }

/**
 * Decides when a recording starts and stops live tracking. Only a new recording starts it: a restored one has the
 * start time already seen. Only a session the recording started is stopped with it, and stopping live tracking by
 * hand during the recording ends that link.
 */
internal class LiveTrackingRecordingFollower(
    private val memory: LiveTrackingRecordingMemory,
) {
    private var recordingActive = false
    private var tracking = false

    /** [canStart]: the setting is on, live tracking is set up and no session runs. */
    fun onRecording(
        session: RecordingSessionLifecycleState,
        canStart: () -> Boolean,
    ): LiveTrackingRecordingCommand? {
        val wasActive = recordingActive
        recordingActive = session.isActive
        val startedAt = session.startedAtMillis
        return when {
            session.isActive && startedAt != null && startedAt != memory.lastRecordingStartedAtMillis -> {
                memory.lastRecordingStartedAtMillis = startedAt
                memory.recordingStartedLiveTracking = canStart()
                LiveTrackingRecordingCommand.START.takeIf { memory.recordingStartedLiveTracking }
            }
            wasActive && !session.isActive && memory.recordingStartedLiveTracking -> {
                memory.recordingStartedLiveTracking = false
                LiveTrackingRecordingCommand.STOP
            }
            else -> null
        }
    }

    fun onLiveTracking(isTracking: Boolean) {
        if (tracking && !isTracking) memory.recordingStartedLiveTracking = false
        tracking = isTracking
    }
}

/** The live-tracking icon in the REC header. */
internal enum class LiveTrackingRecordingState { OFF, READY, LIVE }

internal fun liveTrackingRecordingState(
    tracking: Boolean,
    recording: Boolean,
    enabled: Boolean,
): LiveTrackingRecordingState =
    when {
        tracking -> LiveTrackingRecordingState.LIVE
        enabled && !recording -> LiveTrackingRecordingState.READY
        else -> LiveTrackingRecordingState.OFF
    }

internal enum class LiveTrackingRecordingTap { OPEN, START_NOW, TOGGLE }

internal fun liveTrackingRecordingTap(
    tracking: Boolean,
    recording: Boolean,
    setUp: Boolean,
): LiveTrackingRecordingTap =
    when {
        tracking || !setUp -> LiveTrackingRecordingTap.OPEN
        recording -> LiveTrackingRecordingTap.START_NOW
        else -> LiveTrackingRecordingTap.TOGGLE
    }
