package com.glancemap.glancemapcompanionapp.activehike

import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRecRequestsTest {
    @Test
    fun asksAtOnceThenEveryTenSecondsWhileNothingIsKnown() {
        assertTrue(shouldRequestWatchSnapshot(null, null, NOW))
        assertFalse(shouldRequestWatchSnapshot(null, 9_999L, NOW))
        assertTrue(shouldRequestWatchSnapshot(null, 10_000L, NOW))
    }

    @Test
    fun aWatchThatAlreadyReportsIsNotAsked() {
        assertFalse(shouldRequestWatchSnapshot(update(ActiveHikePhase.RECORDING, NOW - 7_999L), null, NOW))
        assertTrue(shouldRequestWatchSnapshot(update(ActiveHikePhase.RECORDING, NOW - 8_000L), null, NOW))
        // An update received in the future (a phone clock change) must not stop requests.
        assertTrue(shouldRequestWatchSnapshot(update(ActiveHikePhase.RECORDING, NOW + 1L), null, NOW))
    }

    @Test
    fun withLiveWatchOpenASilentWatchIsAskedAboutEverySixSeconds() {
        val pushedAt = update(ActiveHikePhase.RECORDING, NOW - 5_999L)
        val silent = update(ActiveHikePhase.RECORDING, NOW - 6_000L)

        assertFalse(shouldRequestWatchSnapshot(pushedAt, null, NOW, screenOpen = true))
        assertTrue(shouldRequestWatchSnapshot(silent, null, NOW, screenOpen = true))
        assertFalse(shouldRequestWatchSnapshot(silent, 4_999L, NOW, screenOpen = true))
        assertTrue(shouldRequestWatchSnapshot(silent, 5_000L, NOW, screenOpen = true))
        // A paused watch is not asked faster.
        val paused = update(ActiveHikePhase.RECORDING_PAUSED, NOW - 9_000L)
        assertFalse(shouldRequestWatchSnapshot(paused, 9_000L, NOW, screenOpen = true))
    }

    @Test
    fun turnByTurnValuesCalculatedLongAgoDoNotTriggerRequestsOnArrival() {
        val oldValues = PhoneActiveHikeSnapshot("a", snapshot(ActiveHikePhase.FOLLOWING_ROUTE, NOW - 300_000L), NOW)

        assertFalse(shouldRequestWatchSnapshot(oldValues, null, NOW))
    }

    @Test
    fun quietWatchesAreAskedLessOften() {
        listOf(
            ActiveHikePhase.IDLE,
            ActiveHikePhase.PAUSED,
            ActiveHikePhase.FINISHED,
            ActiveHikePhase.RECORDING_PAUSED,
        ).forEach { phase ->
            val quiet = update(phase, NOW - 30_000L)
            assertFalse(shouldRequestWatchSnapshot(quiet, 29_999L, NOW))
            assertTrue(shouldRequestWatchSnapshot(quiet, 30_000L, NOW))
        }
        assertTrue(shouldRequestWatchSnapshot(update(ActiveHikePhase.RECORDING, NOW - 10_000L), 10_000L, NOW))
    }

    @Test
    fun anIdleWatchDoesNotHideAnotherWatchThatIsRecording() {
        val recording = update("a", ActiveHikePhase.RECORDING, NOW)

        assertFalse(update("b", ActiveHikePhase.IDLE, NOW + 60_000L).replaces(recording))
        assertTrue(update("b", ActiveHikePhase.IDLE, NOW + 60_001L).replaces(recording))
        assertTrue(update("a", ActiveHikePhase.IDLE, NOW + 1L).replaces(recording))
        assertTrue(update("b", ActiveHikePhase.RECORDING, NOW + 1L).replaces(recording))
    }

    @Test
    fun olderUpdatesAreIgnored() {
        assertTrue(update("a", ActiveHikePhase.IDLE, NOW).replaces(null))
        assertFalse(
            update("a", ActiveHikePhase.IDLE, NOW - 1L).replaces(update("a", ActiveHikePhase.RECORDING, NOW)),
        )
    }

    private fun update(
        phase: ActiveHikePhase,
        receivedAt: Long,
    ) = PhoneActiveHikeSnapshot("a", snapshot(phase, receivedAt), receivedAt)

    private fun update(
        node: String,
        phase: ActiveHikePhase,
        recordedAt: Long,
    ) = PhoneActiveHikeSnapshot(node, snapshot(phase, recordedAt))

    private fun snapshot(
        phase: ActiveHikePhase,
        recordedAt: Long,
    ) = ActiveHikeSnapshot(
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
        recordedAtEpochMillis = recordedAt,
    )

    private companion object {
        const val NOW = 10_000_000L
    }
}
