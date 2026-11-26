package com.glancemap.glancemapwearos.presentation.features.navigate.activehike

import com.glancemap.glancemapwearos.presentation.features.recording.TraceRecordingUiState
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchActiveHikeSnapshotResolverTest {
    @Test
    fun `a watch that started nothing answers idle`() {
        assertEquals(ActiveHikePhase.IDLE, resolve()?.phase)
        assertEquals(ActiveHikePhase.IDLE, resolve(recording = TraceRecordingUiState())?.phase)
    }

    @Test
    fun `a recording is answered with current values`() {
        val snapshot = resolve(recording = recording)

        assertEquals(ActiveHikePhase.RECORDING, snapshot?.phase)
        assertEquals(1_200.0, snapshot?.distanceFromStartMeters)
        assertEquals(NOW, snapshot?.recordedAtEpochMillis)
    }

    @Test
    fun `fresh guidance is preferred over a recording`() {
        val latest = guidance(NOW - 60_000L)

        assertEquals(latest, resolve(session, latest, recording))
    }

    @Test
    fun `old guidance keeps its own time and yields to a recording`() {
        val latest = guidance(NOW - 60_001L)

        assertEquals(latest, resolve(session, latest))
        assertEquals(ActiveHikePhase.RECORDING, resolve(session, latest, recording)?.phase)
    }

    @Test
    fun `paused guidance is current even without calculated progress`() {
        val paused = session.copy(paused = true)
        val withProgress = resolve(paused, guidance(NOW - 600_000L))
        val withoutProgress = resolve(paused)

        assertEquals(ActiveHikePhase.PAUSED, withProgress?.phase)
        assertEquals(500.0, withProgress?.distanceFromStartMeters)
        assertEquals(NOW, withProgress?.recordedAtEpochMillis)
        assertEquals(ActiveHikePhase.PAUSED, withoutProgress?.phase)
        assertEquals("Ridge", withoutProgress?.routeTitle)
    }

    @Test
    fun `progress of an ended or different route is not reported`() {
        val latest = guidance(NOW)

        assertEquals(ActiveHikePhase.IDLE, resolve(latest = latest)?.phase)
        assertNull(resolve(session.copy(routeId = "other"), latest))
    }

    private fun resolve(
        guidance: WatchGuidanceSessionState? = null,
        latest: ActiveHikeSnapshot? = null,
        recording: TraceRecordingUiState? = null,
    ) = resolveActiveHikeSnapshot(guidance, latest, recording, NOW)

    private fun guidance(recordedAt: Long) =
        ActiveHikeSnapshot(
            phase = ActiveHikePhase.FOLLOWING_ROUTE,
            routeId = "ridge.gpx",
            routeTitle = "Ridge",
            distanceFromStartMeters = 500.0,
            distanceRemainingMeters = 1_500.0,
            progressFraction = 0.25,
            estimatedRemainingSeconds = 1_800L,
            remainingAscentMeters = 100.0,
            remainingDescentMeters = 50.0,
            offRoute = false,
            recordedAtEpochMillis = recordedAt,
        )

    private companion object {
        const val NOW = 10_000_000L
        val session = WatchGuidanceSessionState("ridge.gpx", "Ridge", paused = false)
        val recording =
            TraceRecordingUiState(active = true, distanceMeters = 1_200.0, startedAtMillis = NOW - 900_000L)
    }
}
