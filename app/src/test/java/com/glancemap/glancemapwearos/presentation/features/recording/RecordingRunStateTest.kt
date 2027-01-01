package com.glancemap.glancemapwearos.presentation.features.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class RecordingRunStateTest {
    private val recording = TraceRecordingUiState(active = true)

    @Test
    fun aNewPositionLeavesTheRunStateAsItIs() {
        assertEquals(recording.runState(), recording.copy(distanceMeters = 12.0, pointsRevision = 3L).runState())
        assertNotEquals(recording.runState(), recording.copy(paused = true).runState())
        assertNotEquals(recording.runState(), recording.copy(saving = true).runState())
    }

    @Test
    fun monitorsAnAutoPauseAsTheFullStateDoes() {
        listOf(recording, recording.copy(paused = true), recording.copy(paused = true, autoPaused = true)).forEach {
            listOf(true, false).forEach { enabled ->
                assertEquals(
                    it.isPausedForAutoResumeMonitoring(enabled),
                    it.runState().isPausedForAutoResumeMonitoring(enabled),
                )
            }
        }
    }
}
