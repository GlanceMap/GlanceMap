package com.glancemap.glancemapcompanionapp.activehike

import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchRecStatusTest {
    @Test
    fun nothingRunningShowsNoStatus() {
        assertEquals(WatchRecStatus.NONE, null.watchRecStatus(NOW))
        assertEquals(WatchRecStatus.NONE, snapshot(ActiveHikePhase.IDLE).watchRecStatus(NOW))
        assertEquals(WatchRecStatus.NONE, snapshot(ActiveHikePhase.FINISHED).watchRecStatus(NOW))
    }

    @Test
    fun onlyAFreshUnpausedRecordingShowsAsRecording() {
        assertEquals(WatchRecStatus.RECORDING, snapshot(ActiveHikePhase.RECORDING).watchRecStatus(NOW))
        assertEquals(WatchRecStatus.ACTIVE, snapshot(ActiveHikePhase.RECORDING_PAUSED).watchRecStatus(NOW))
        assertEquals(WatchRecStatus.ACTIVE, snapshot(ActiveHikePhase.FOLLOWING_ROUTE).watchRecStatus(NOW))
    }

    @Test
    fun recordingBecomesStaleAfterAMinuteWithoutUpdates() {
        val recording = snapshot(ActiveHikePhase.RECORDING)
        assertEquals(WatchRecStatus.RECORDING, recording.watchRecStatus(NOW + 60_000L))
        assertEquals(WatchRecStatus.STALE, recording.watchRecStatus(NOW + 60_001L))
    }

    @Test
    fun watchClockAheadOfPhoneIsNotStale() {
        assertEquals(
            WatchRecStatus.RECORDING,
            snapshot(ActiveHikePhase.RECORDING).watchRecStatus(NOW - 5_000L),
        )
    }

    private fun snapshot(phase: ActiveHikePhase) =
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
            recordedAtEpochMillis = NOW,
        )

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
