package com.glancemap.glancemapcompanionapp.livetracking

import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LiveTrackingRecordingFollowerTest {
    private val memory = Memory()
    private val follower = LiveTrackingRecordingFollower(memory)

    @Test
    fun startsWithANewRecordingAndStopsWhenItEnds() {
        assertEquals(LiveTrackingRecordingCommand.START, follower.onRecording(recording()) { true })
        follower.onLiveTracking(true)
        assertNull(follower.onRecording(recording(RecordingSessionPhase.PAUSED)) { true })
        assertNull(follower.onRecording(recording()) { true })
        assertNull(follower.onRecording(recording(RecordingSessionPhase.SAVING)) { true })
        assertEquals(LiveTrackingRecordingCommand.STOP, follower.onRecording(IDLE) { true })
        assertNull(follower.onRecording(IDLE) { true })
    }

    @Test
    fun aSessionTheRecordingDidNotStartIsLeftRunning() {
        follower.onLiveTracking(true)
        assertNull(follower.onRecording(recording()) { false })
        assertNull(follower.onRecording(IDLE) { false })
    }

    @Test
    fun turningTheSettingOnLaterWaitsForTheNextRecording() {
        assertNull(follower.onRecording(recording()) { false })
        assertNull(follower.onRecording(recording(RecordingSessionPhase.PAUSED)) { true })
        assertNull(follower.onRecording(IDLE) { true })
        assertEquals(LiveTrackingRecordingCommand.START, follower.onRecording(recording(startedAt = 2_000L)) { true })
    }

    @Test
    fun stoppingByHandEndsTheLinkAlsoWhenTrackingIsStartedAgain() {
        follower.onRecording(recording()) { true }
        follower.onLiveTracking(true)
        follower.onLiveTracking(false)
        assertFalse(memory.recordingStartedLiveTracking)
        follower.onLiveTracking(true)
        assertNull(follower.onRecording(IDLE) { true })
    }

    @Test
    fun aRestoredRecordingDoesNotStartAgainButStillStops() {
        follower.onRecording(recording()) { true }
        val afterRestart = LiveTrackingRecordingFollower(memory)
        afterRestart.onLiveTracking(false)
        assertNull(afterRestart.onRecording(IDLE) { true })
        assertNull(afterRestart.onRecording(recording()) { true })
        assertEquals(LiveTrackingRecordingCommand.STOP, afterRestart.onRecording(IDLE) { true })
    }

    @Test
    fun theHeaderIconShowsWhatHappensAndATapFollowsIt() {
        val states =
            listOf(
                liveTrackingRecordingState(tracking = false, recording = false, enabled = true),
                liveTrackingRecordingState(tracking = false, recording = true, enabled = true),
                liveTrackingRecordingState(tracking = true, recording = true, enabled = false),
            )
        val expected =
            listOf(LiveTrackingRecordingState.READY, LiveTrackingRecordingState.OFF, LiveTrackingRecordingState.LIVE)
        assertEquals(expected, states)

        val taps =
            listOf(
                liveTrackingRecordingTap(tracking = false, recording = false, setUp = true),
                liveTrackingRecordingTap(tracking = false, recording = true, setUp = true),
                liveTrackingRecordingTap(tracking = true, recording = true, setUp = true),
                liveTrackingRecordingTap(tracking = false, recording = false, setUp = false),
            )
        val open = LiveTrackingRecordingTap.OPEN
        assertEquals(listOf(LiveTrackingRecordingTap.TOGGLE, LiveTrackingRecordingTap.START_NOW, open, open), taps)
    }

    @Test
    fun onlyACompleteSetupCanStart() {
        val saved = SavedLiveTrackingSettings("group", "join", "view", "Alex", alertRecipients = RECIPIENTS)
        val settings = liveTrackingSettingsFor(saved, SavedLiveTrackingDraft(comments = "Hi"), "https://example.test")
        assertNotNull(settings)
        assertEquals("a@b.c,d@e.f", settings?.alertEmails)
        assertEquals("Hi", settings?.comments)
        listOf(saved.copy(group = ""), saved.copy(followerPassword = " "), saved.copy(userName = "")).forEach {
            assertNull(liveTrackingSettingsFor(it, SavedLiveTrackingDraft(), "https://example.test"))
        }
    }

    private fun recording(
        phase: RecordingSessionPhase = RecordingSessionPhase.RECORDING,
        startedAt: Long = 1_000L,
    ) = RecordingSessionLifecycleState(phase = phase, startedAtMillis = startedAt)

    private class Memory : LiveTrackingRecordingMemory {
        override var lastRecordingStartedAtMillis = 0L
        override var recordingStartedLiveTracking = false
    }

    private companion object {
        val RECIPIENTS = listOf("a@b.c", "d@e.f")
        val IDLE = RecordingSessionLifecycleState()
    }
}
