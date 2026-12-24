package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.trailcore.guidance.TrailGuidanceSession
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test
    fun aNewPositionAloneDoesNotChangeTheNotificationContent() {
        val guiding = PhoneGuidanceUiState(session = session)
        val content = phoneRecordingNotificationContent(guiding, RecordingSessionPhase.RECORDING, true)

        assertEquals(
            content,
            phoneRecordingNotificationContent(
                guiding.copy(pendingDecision = null),
                RecordingSessionPhase.RECORDING,
                notificationsEnabled = true,
            ),
        )
        listOf(
            phoneRecordingNotificationContent(guiding.copy(paused = true), RecordingSessionPhase.RECORDING, true),
            phoneRecordingNotificationContent(guiding, RecordingSessionPhase.PAUSED, true),
            phoneRecordingNotificationContent(PhoneGuidanceUiState(), RecordingSessionPhase.RECORDING, true),
            phoneRecordingNotificationContent(guiding, RecordingSessionPhase.RECORDING, false),
        ).forEach { changed -> assertNotEquals(content, changed) }
    }
}
