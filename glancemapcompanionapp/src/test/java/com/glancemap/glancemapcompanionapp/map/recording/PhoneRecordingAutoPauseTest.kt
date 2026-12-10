package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingCallbackGapTracker
import com.glancemap.trailcore.recording.RecordingFixQualityGate
import com.glancemap.trailcore.recording.RecordingMovementConfidenceGate
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.RecordingSessionLifecycle
import com.glancemap.trailcore.recording.RecordingSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingAutoPauseTest {
    private val lifecycle = RecordingSessionLifecycle()
    private var settings =
        PhoneRecordingSettings(hikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_ALWAYS)
    private var autoPauseStartedAt: Long? = null
    private var lastSensorStepCount: Int? = 12
    private var lastAcceptedElapsed: Long? = 5_000L
    private val published = mutableListOf<PhoneRecordingUiState>()
    private val events = mutableListOf<String>()
    private val logs = mutableListOf<String>()

    private val autoPause =
        PhoneRecordingAutoPause(
            PhoneRecordingAutoPauseHost(
                scope = CoroutineScope(Job()),
                lock = Mutex(),
                sessionLifecycle = lifecycle,
                fixQualityGate = RecordingFixQualityGate(),
                movementGate = RecordingMovementConfidenceGate(),
                callbackGapTracker = RecordingCallbackGapTracker(initialEffectiveIntervalMillis = 0L),
                settings = { settings },
                profile = { PhoneActivityProfile.HIKE },
                effectiveIntervalMillis = { INTERVAL },
                activeGeneration = { 1L },
                autoPauseStartedAtElapsedRealtimeMillis = this::autoPauseStartedAt,
                lastSensorStepCount = this::lastSensorStepCount,
                lastAcceptedElapsedRealtimeMillis = this::lastAcceptedElapsed,
                canMonitorAutoResume = { true },
                flushTrackTail = { it },
                publish = { published += it },
                updateNotification = { events += "notification" },
                startLocationUpdates = { events += "location_updates" },
                scheduleAutoPauseCadenceChange = { events += "cadence" },
                clearAutoPauseCadence = { events += "clear_cadence" },
                persistDraftNow = { events += "draft_now" },
                persistDraftSoon = { events += "draft_soon" },
                replayLocation = { _, _, _, _ -> events += "replay" },
                log = { logs += it },
            ),
        )

    @Test
    fun aHikeStopPausesOnlyOnceTheStopWindowIsLongEnough() =
        runBlocking {
            val current = recording()
            // The service passes the fresh state with each fix, so stop at the first pause as it would.
            var pausedAt: Long? = null
            for (elapsed in 0L..60_000L step INTERVAL) {
                if (autoPause.shouldAutoPause(current, still(), elapsed)) {
                    pausedAt = elapsed
                    break
                }
            }

            checkNotNull(pausedAt)
            assertTrue(pausedAt >= RecordingSettings.AUTO_PAUSE_HIKE_STOP_DURATION_MS)
            assertTrue(lifecycle.state.autoPaused)
            assertEquals(pausedAt, autoPauseStartedAt)
            assertEquals(listOf("notification", "location_updates", "cadence", "draft_now"), events)
        }

    @Test
    fun recentStepsKeepAHikeRecording() =
        runBlocking {
            val current = recording()
            autoPause.lastStepMotionElapsedMillis = 50_000L

            val paused = (0L..60_000L step INTERVAL).any { autoPause.shouldAutoPause(current, still(), it) }

            assertFalse(paused)
            assertFalse(lifecycle.state.autoPaused)
        }

    @Test
    fun turningAutoPauseOffResumesAnAutoPausedRecordingAndResetsTheGates() {
        val current = recording()
        lifecycle.pause(System.currentTimeMillis(), automatic = true)
        settings = settings.copy(hikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_OFF)

        val resumed = autoPause.tryAutoResume(current.copy(session = lifecycle.state), still(), 70_000L)

        assertTrue(resumed)
        assertFalse(lifecycle.state.autoPaused)
        assertEquals(null, lastSensorStepCount)
        assertEquals(null, lastAcceptedElapsed)
        assertEquals(listOf("clear_cadence", "location_updates", "notification", "draft_soon"), events)
    }

    @Test
    fun aStopAwayFromTheLastSavedPointKeepsRecordingAndLogsWhy() =
        runBlocking {
            // The 20:26 field case: the last saved point is about 22 m behind the place the hiker stopped.
            val current = recording()
            val stop = still().copy(location = GeoPoint(45.0002, 6.0))

            val paused = (0L..60_000L step INTERVAL).any { autoPause.shouldAutoPause(current, stop, it) }

            assertFalse(paused)
            val evidence = logs.filter { it.startsWith("auto_pause_evidence") }
            assertTrue(evidence.isNotEmpty())
            assertTrue(evidence.all { "reasons=OUTSIDE_RADIUS:" in it && "window_s=0" in it })
        }

    @Test
    fun aConfirmedStopLogsItsEvidence() =
        runBlocking {
            val current = recording()

            val pausedAt = (0L..60_000L step INTERVAL).first { autoPause.shouldAutoPause(current, still(), it) }

            assertTrue(pausedAt >= RecordingSettings.AUTO_PAUSE_HIKE_STOP_DURATION_MS)
            assertTrue(logs.any { it.startsWith("auto_pause_evidence") && "confirming=true" in it })
        }

    @Test
    fun turningAutoPauseOffDuringAnAutoPauseResumesAtOnce() {
        val current = recording()
        lifecycle.pause(System.currentTimeMillis(), automatic = true)
        settings = settings.copy(hikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_OFF)

        autoPause.onModeChanged(current.copy(session = lifecycle.state))

        assertFalse(lifecycle.state.autoPaused)
        assertTrue(lifecycle.state.acceptsFixes)
        assertEquals(listOf("clear_cadence", "location_updates", "notification", "draft_soon"), events)
    }

    @Test
    fun turningAutoPauseOnDuringAManualPauseStartsWatchingForMovement() {
        val current = recording()
        lifecycle.pause(System.currentTimeMillis())
        (0L..5_000L step INTERVAL).forEach { autoPause.movingWindow.observe(it, true, INTERVAL) }

        autoPause.onModeChanged(current.copy(session = lifecycle.state))

        assertFalse(lifecycle.state.acceptsFixes)
        assertEquals(listOf("clear_cadence", "location_updates", "cadence"), events)
        assertEquals(0L, autoPause.movingWindow.observe(10_000L, true, INTERVAL))
    }

    @Test
    fun turningAutoPauseOffDuringAManualPauseReconfiguresGpsAndStaysPaused() {
        val current = recording()
        lifecycle.pause(System.currentTimeMillis())
        settings = settings.copy(hikeAutoPauseMode = RecordingSettings.RECORDING_AUTO_PAUSE_OFF)

        autoPause.onModeChanged(current.copy(session = lifecycle.state))

        assertFalse(lifecycle.state.acceptsFixes)
        assertEquals(listOf("clear_cadence", "location_updates"), events)
    }

    @Test
    fun turningAutoPauseOnStartsANewStopWindow() =
        runBlocking {
            val current = recording()
            (0L..30_000L step INTERVAL).forEach { autoPause.shouldAutoPause(current, still(), it) }

            autoPause.onModeChanged(current)
            val pausedBefore45s =
                (35_000L..75_000L step INTERVAL).any { autoPause.shouldAutoPause(current, still(), it) }

            assertFalse(pausedBefore45s)
            assertFalse(lifecycle.state.autoPaused)
            assertEquals(emptyList<String>(), events)
        }

    private fun recording(): PhoneRecordingUiState {
        val state = lifecycle.start(System.currentTimeMillis() - 10 * 60_000L)
        return PhoneRecordingUiState(session = state, points = listOf(still(), still()))
    }

    private fun still() =
        RecordingPoint(
            location = GeoPoint(45.0, 6.0),
            elevationMeters = null,
            timeMillis = 0L,
            accuracyMeters = 5f,
            speedMps = 0f,
        )

    private companion object {
        const val INTERVAL = 5_000L
    }
}
