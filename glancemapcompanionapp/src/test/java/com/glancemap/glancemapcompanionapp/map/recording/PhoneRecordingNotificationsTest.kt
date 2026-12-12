package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.trailcore.guidance.TrailGuidanceSession
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneRecordingNotificationsTest {
    private val session =
        TrailGuidanceSession(
            trackId = "route",
            trackTitle = "Route",
            trackPoints = emptyList(),
            cumulativeDistancesMeters = emptyList(),
            totalDistanceMeters = 0.0,
            instructions = emptyList(),
        )

    @Test
    fun recordingGetsItsOwnNotificationOnlyWhileGuidanceHoldsTheForegroundOne() {
        val guiding = PhoneGuidanceUiState(session = session)
        val loading = PhoneGuidanceUiState(message = PhoneGuidanceMessage.LOADING)
        val idle = PhoneGuidanceUiState()

        assertEquals(true, showsSeparateRecordingNotification(guiding, recordingActive = true))
        assertEquals(true, showsSeparateRecordingNotification(loading, recordingActive = true))
        assertEquals(false, showsSeparateRecordingNotification(idle, recordingActive = true))
        assertEquals(false, showsSeparateRecordingNotification(guiding, recordingActive = false))
    }

    @Test
    fun pausedGuidanceKeepsTheForegroundNotification() {
        assertEquals(true, PhoneGuidanceUiState(session = session, paused = true).holdsForegroundNotification())
        assertEquals(
            false,
            PhoneGuidanceUiState(message = PhoneGuidanceMessage.GPS_UNAVAILABLE).holdsForegroundNotification(),
        )
    }
}
