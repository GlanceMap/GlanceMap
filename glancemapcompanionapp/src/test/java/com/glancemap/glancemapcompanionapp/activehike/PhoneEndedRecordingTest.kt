package com.glancemap.glancemapcompanionapp.activehike

import com.glancemap.shared.transfer.ActiveHikeDashboard
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeRecordingState
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneEndedRecordingTest {
    @Test
    fun `a recording the watch stops is kept with the time it ended`() {
        val recording = update("a", ActiveHikePhase.RECORDING, 1_000L)

        val ended = endedRecordingAfter(recording, update("a", ActiveHikePhase.IDLE, 2_000L), null)

        assertEquals(PhoneEndedRecording(recording, 2_000L), ended)
    }

    @Test
    fun `a recording that stops during navigation is kept too`() {
        val both = update("a", ActiveHikePhase.FOLLOWING_ROUTE, 1_000L, ActiveHikeRecordingState.RUNNING)
        val navigationOnly = update("a", ActiveHikePhase.FOLLOWING_ROUTE, 2_000L, recording = null)

        assertEquals(both, endedRecordingAfter(both, navigationOnly, null)?.last)
    }

    @Test
    fun `an older watch app navigating while recording does not end the recording`() {
        val recording = update("a", ActiveHikePhase.RECORDING, 1_000L)
        val oldAppNavigation = update("a", ActiveHikePhase.FOLLOWING_ROUTE, 2_000L, withDashboard = false)

        assertNull(endedRecordingAfter(recording, oldAppNavigation, null))
    }

    @Test
    fun `another watch going idle does not end this watch's recording`() {
        val recording = update("a", ActiveHikePhase.RECORDING, 1_000L)

        assertNull(endedRecordingAfter(recording, update("b", ActiveHikePhase.IDLE, 2_000L), null))
    }

    @Test
    fun `an ended recording stays until cleared and a new recording replaces it`() {
        val ended = PhoneEndedRecording(update("a", ActiveHikePhase.RECORDING, 1_000L), 2_000L)
        val idle = update("a", ActiveHikePhase.IDLE, 2_000L)

        assertSame(ended, endedRecordingAfter(idle, update("a", ActiveHikePhase.IDLE, 3_000L), ended))
        assertNull(endedRecordingAfter(idle, update("a", ActiveHikePhase.RECORDING, 4_000L), ended))
    }

    private fun update(
        node: String,
        phase: ActiveHikePhase,
        at: Long,
        recording: ActiveHikeRecordingState? = null,
        withDashboard: Boolean = true,
    ) = PhoneActiveHikeSnapshot(
        sourceNodeId = node,
        snapshot =
            ActiveHikeSnapshot(
                phase = phase,
                routeId = null,
                routeTitle = null,
                distanceFromStartMeters = null,
                distanceRemainingMeters = null,
                progressFraction = null,
                estimatedRemainingSeconds = null,
                remainingAscentMeters = null,
                remainingDescentMeters = null,
                offRoute = false,
                recordedAtEpochMillis = at,
                dashboard =
                    if (withDashboard) {
                        ActiveHikeDashboard(
                            activityProfile = null,
                            recording =
                                recording
                                    ?: ActiveHikeRecordingState.RUNNING.takeIf { phase == ActiveHikePhase.RECORDING },
                            recordingPages = emptyList(),
                            guidancePages = emptyList(),
                        )
                    } else {
                        null
                    },
            ),
        receivedAtEpochMillis = at,
    )
}
