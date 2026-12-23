package com.glancemap.glancemapcompanionapp.livetracking

import android.app.Service
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveTrackingForegroundTest {
    @After
    fun resetSession() = LiveTrackingSessionStore.setStopped()

    @Test
    fun `a refused session is not started again by Android`() {
        assertEquals(Service.START_NOT_STICKY, LiveTrackingRestore.REFUSED.startResult)
        assertFalse(LiveTrackingRestore.REFUSED.isRunning)
    }

    @Test
    fun `a running session is still redelivered after the process dies`() {
        assertEquals(Service.START_REDELIVER_INTENT, LiveTrackingRestore.RUNNING.startResult)
        assertTrue(LiveTrackingRestore.RUNNING.isRunning)
    }

    @Test
    fun `an interrupted session offers Resume with a translated message`() {
        LiveTrackingSessionStore.setPaused(status = LIVE_TRACKING_INTERRUPTED)

        val state = LiveTrackingSessionStore.state.value
        assertTrue(state.isTracking)
        assertTrue(state.isPaused)
        assertNotNull(liveTrackingMessageResource(state.status))
    }

    @Test
    fun `each recovery mode keeps its notification text`() {
        assertEquals(
            listOf("Waiting to confirm stop", "Live tracking paused", "Restoring live tracking"),
            listOf(
                LiveTrackingRecoveryMode.STOPPING,
                LiveTrackingRecoveryMode.PAUSED,
                LiveTrackingRecoveryMode.ACTIVE,
            ).map { it.restoringMessage },
        )
    }
}
