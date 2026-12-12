package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Runs [TraceRecordingViewModel] through whole recordings on the JVM: real draft store, GPX repository
 * and elevation provider on a temp directory, an injected clock, and GPS fixes fed through `onLocation`.
 * These pin current behaviour as a safety net for moving responsibilities out of the ViewModel.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TraceRecordingViewModelFlowTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val harnesses = mutableListOf<TraceRecordingHarness>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun recordingTest(body: suspend TestScope.() -> Unit) =
        runTest {
            try {
                body()
            } finally {
                harnesses.forEach { it.shutdown() }
            }
        }

    @Test
    fun startFixesAndSaveWritesGpxAndClearsDraft() =
        recordingTest {
            val clock = TestRecordingClock()
            val harness = harness(tempFolder.root, clock)
            val viewModel = harness.createViewModel()
            val startedAt = clock.wallMillis

            startWithFreshFix(harness, viewModel)
            assertTrue(viewModel.uiState.value.active)
            assertEquals(startedAt, viewModel.uiState.value.startedAtMillis)
            awaitUntil("start draft") { harness.loadDraft()?.active == true }

            walk(harness, viewModel, fixes = WALK_FIXES, fromNorthMeters = 0.0)
            val livePoints = viewModel.uiState.value.points
            assertTrue("fixes become points: ${livePoints.size}", livePoints.size >= 2)

            viewModel.finishAndSaveRecording()
            awaitUntil("save") { harness.savedFileNames.isNotEmpty() && !viewModel.uiState.value.saving }

            val state = viewModel.uiState.value
            assertFalse(state.active)
            assertEquals(stringRes(R.string.recording_rec_saved), state.message)
            awaitUntil("draft cleared") { harness.loadDraft() == null }

            val saved = readSavedGpxPoints(File(harness.gpxDir, harness.savedFileNames.single()))
            assertEquals(EXPECTED_WALK_POINTS, saved.size)
            assertEquals(setOf(0), saved.map(SavedGpxPoint::segment).toSet())
            assertPointsInWalkOrder(saved)
        }

    @Test
    fun pauseAndResumeAccumulatePausedTimeAndBridgeAShortMove() =
        recordingTest {
            val clock = TestRecordingClock()
            val harness = harness(tempFolder.root, clock)
            val viewModel = harness.createViewModel()
            startWithFreshFix(harness, viewModel)
            walk(harness, viewModel, fixes = WALK_FIXES, fromNorthMeters = 0.0)

            val pausedAt = clock.wallMillis
            viewModel.pauseRecording()
            val paused = viewModel.uiState.value
            assertTrue(paused.active)
            assertTrue(paused.paused)
            assertFalse(paused.autoPaused)
            assertEquals(pausedAt, paused.pausedAtMillis)
            awaitUntil("paused draft") { harness.loadDraft()?.paused == true }

            clock.advance(PAUSE_MILLIS)
            viewModel.resumeRecording()
            val resumed = viewModel.uiState.value
            assertFalse(resumed.paused)
            assertNull(resumed.pausedAtMillis)
            assertEquals(PAUSE_MILLIS, resumed.accumulatedPausedMillis)

            val pointsBeforePause = resumed.points.size
            walk(harness, viewModel, fixes = WALK_FIXES, fromNorthMeters = WALK_FIXES * STEP_METERS)
            val firstResumedPoint = viewModel.uiState.value.points[pointsBeforePause]
            assertEquals(RecordingSegmentStartReason.MANUAL_PAUSE, firstResumedPoint.segmentStartReason)
            viewModel.finishAndSaveRecording()
            awaitUntil("save") { harness.savedFileNames.isNotEmpty() && !viewModel.uiState.value.saving }

            // Resuming within 30 m of the pause point is bridged into one GPX segment on purpose.
            val saved = readSavedGpxPoints(File(harness.gpxDir, harness.savedFileNames.single()))
            assertEquals(2 * WALK_FIXES, saved.size)
            assertEquals(setOf(0), saved.map(SavedGpxPoint::segment).toSet())
            assertPointsInWalkOrder(saved)
            awaitUntil("draft cleared") { harness.loadDraft() == null }
        }

    @Test
    fun secondViewModelRestoresDraftContinuesAndSaves() =
        recordingTest {
            val clock = TestRecordingClock()
            val first = harness(tempFolder.root, clock)
            val firstViewModel = first.createViewModel()
            val startedAt = clock.wallMillis
            startWithFreshFix(first, firstViewModel)
            walk(first, firstViewModel, fixes = WALK_FIXES, fromNorthMeters = 0.0)
            firstViewModel.pauseRecording()
            val pointsBeforeRestart = firstViewModel.uiState.value.points
            awaitUntil("paused draft") { first.loadDraft()?.paused == true }

            // A new process: same files, new ViewModel.
            clock.advance(PAUSE_MILLIS)
            val second = harness(tempFolder.root, clock)
            val restoredViewModel = second.createViewModel()
            awaitUntil("restore") { restoredViewModel.uiState.value.active }

            val restored = restoredViewModel.uiState.value
            assertEquals(stringRes(R.string.recording_rec_recovered), restored.message)
            assertTrue(restored.paused)
            assertEquals(startedAt, restored.startedAtMillis)
            assertEquals(pointsBeforeRestart.map { it.latLong }, restored.points.map { it.latLong })
            assertEquals(pointsBeforeRestart.map { it.timeMillis }, restored.points.map { it.timeMillis })

            restoredViewModel.onGpsSignalSnapshot(second.freshSignal())
            restoredViewModel.resumeRecording()
            assertEquals(PAUSE_MILLIS, restoredViewModel.uiState.value.accumulatedPausedMillis)
            // The user walked on during the pause, beyond the 60 m pause bridge: a new GPX segment.
            val resumeNorthMeters = WALK_FIXES * STEP_METERS + MOVED_DURING_PAUSE_METERS
            walk(second, restoredViewModel, fixes = WALK_FIXES, fromNorthMeters = resumeNorthMeters)
            restoredViewModel.finishAndSaveRecording()
            awaitUntil("save") {
                second.savedFileNames.isNotEmpty() && !restoredViewModel.uiState.value.saving
            }

            val saved = readSavedGpxPoints(File(second.gpxDir, second.savedFileNames.single()))
            assertTrue("restored points kept: ${saved.size}", saved.size > pointsBeforeRestart.size)
            assertEquals(listOf(0, 1), saved.map(SavedGpxPoint::segment).distinct())
            assertPointsInWalkOrder(saved)
            awaitUntil("draft cleared") { second.loadDraft() == null }
        }

    @Test
    fun saveFailureKeepsRecordingAndDraftThenRetrySucceeds() =
        recordingTest {
            val clock = TestRecordingClock()
            val harness = harness(tempFolder.root, clock)
            val viewModel = harness.createViewModel()
            startWithFreshFix(harness, viewModel)
            walk(harness, viewModel, fixes = WALK_FIXES, fromNorthMeters = 0.0)

            harness.breakGpxWrites = true
            viewModel.finishAndSaveRecording()
            awaitUntil("save failure") {
                val state = viewModel.uiState.value
                !state.saving && state.message != stringRes(R.string.recording_saving_rec)
            }

            val failed = viewModel.uiState.value
            assertTrue(failed.active)
            assertFalse(failed.paused)
            assertNotEquals(stringRes(R.string.recording_rec_saved), failed.message)
            assertNotNull(failed.message)
            assertTrue(harness.savedFileNames.isEmpty())
            awaitUntil("draft keeps points") { harness.loadDraft()?.points?.size == failed.points.size }

            harness.breakGpxWrites = false
            viewModel.finishAndSaveRecording()
            awaitUntil("retry save") { harness.savedFileNames.isNotEmpty() && !viewModel.uiState.value.saving }
            assertEquals(stringRes(R.string.recording_rec_saved), viewModel.uiState.value.message)
            val saved = readSavedGpxPoints(File(harness.gpxDir, harness.savedFileNames.single()))
            assertEquals(failed.points.size, saved.size)
            awaitUntil("draft cleared") { harness.loadDraft() == null }
        }

    @Test
    fun standingStillAutoPausesAfterGraceAndStopDuration() =
        recordingTest {
            val clock = TestRecordingClock()
            val harness = harness(tempFolder.root, clock, SettingsRepository.RECORDING_AUTO_PAUSE_ALWAYS)
            val viewModel = harness.createViewModel()
            startWithFreshFix(harness, viewModel)
            assertTrue(viewModel.uiState.value.recordingAutoPauseEnabled)
            // Walk past the 60 s start grace, then stand still.
            walk(harness, viewModel, fixes = AUTO_PAUSE_WALK_FIXES, fromNorthMeters = 0.0)
            assertFalse(viewModel.uiState.value.paused)
            val stopNorthMeters = AUTO_PAUSE_WALK_FIXES * STEP_METERS
            val stoppedAt = clock.wallMillis

            var stillFixes = 0
            while (!viewModel.uiState.value.autoPaused && stillFixes < MAX_STILL_FIXES) {
                clock.advance(FIX_INTERVAL_MILLIS)
                viewModel.onLocation(harness.fixAt(stopNorthMeters, speedMps = 0f))?.join()
                stillFixes += 1
            }

            val state = viewModel.uiState.value
            assertTrue("auto-paused after $stillFixes still fixes", state.autoPaused)
            assertTrue(state.paused)
            assertTrue(state.active)
            assertEquals(stringRes(R.string.recording_rec_auto_paused), state.message)
            assertEquals(EXPECTED_STILL_FIXES_TO_AUTO_PAUSE, stillFixes)
            val pausedAt = checkNotNull(state.pausedAtMillis)
            assertTrue("pause backdated into the stop: $pausedAt", pausedAt in stoppedAt..clock.wallMillis)
            assertEquals(EXPECTED_AUTO_PAUSE_BACKDATE_MILLIS, clock.wallMillis - pausedAt)
            awaitUntil("auto-paused draft") { harness.loadDraft()?.autoPaused == true }
        }

    private fun harness(
        root: File,
        clock: TestRecordingClock,
        autoPauseMode: String = SettingsRepository.RECORDING_AUTO_PAUSE_OFF,
    ): TraceRecordingHarness = TraceRecordingHarness(root, clock, autoPauseMode).also(harnesses::add)

    private suspend fun TestScope.startWithFreshFix(
        harness: TraceRecordingHarness,
        viewModel: TraceRecordingViewModel,
    ) {
        awaitUntil("draft restore check") { true }
        viewModel.onGpsSignalSnapshot(harness.freshSignal())
        viewModel.onLocation(harness.fixAt(0.0))?.join()
        viewModel.startRecording()
    }

    /** Walks north at [STEP_METERS] per sample interval, one fix per interval. */
    private suspend fun walk(
        harness: TraceRecordingHarness,
        viewModel: TraceRecordingViewModel,
        fixes: Int,
        fromNorthMeters: Double,
    ) {
        repeat(fixes) { index ->
            harness.clock.advance(FIX_INTERVAL_MILLIS)
            viewModel.onLocation(harness.fixAt(fromNorthMeters + (index + 1) * STEP_METERS))?.join()
        }
    }

    private fun assertPointsInWalkOrder(points: List<SavedGpxPoint>) {
        points.zipWithNext().forEach { (previous, next) ->
            assertTrue("latitude moves north: $previous -> $next", next.lat > previous.lat)
            val increases = checkNotNull(next.timeIso) > checkNotNull(previous.timeIso)
            assertTrue("time increases: $previous -> $next", increases)
        }
    }

    /**
     * Waits for work the ViewModel hands to real `Dispatchers.IO` (draft, GPX, elevation): each loop hops to
     * a real thread, then runs the continuations it queued on the test Main dispatcher. No fixed sleeps.
     */
    private suspend fun TestScope.awaitUntil(
        what: String,
        condition: suspend () -> Boolean,
    ) {
        val deadline = System.nanoTime() + AWAIT_TIMEOUT_NANOS
        runCurrent()
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out waiting for $what" }
            withContext(Dispatchers.IO) { Thread.yield() }
            runCurrent()
        }
    }

    private companion object {
        const val WALK_FIXES = 10
        const val STEP_METERS = 4.0
        const val FIX_INTERVAL_MILLIS = 3_000L
        const val PAUSE_MILLIS = 60_000L
        const val MOVED_DURING_PAUSE_METERS = 200.0
        const val EXPECTED_WALK_POINTS = 10
        const val AUTO_PAUSE_WALK_FIXES = 25
        const val MAX_STILL_FIXES = 60

        /** The first still fix opens the stop window; the hike stop duration (45 s) then needs 15 more. */
        const val EXPECTED_STILL_FIXES_TO_AUTO_PAUSE = 16

        /** The pause is backdated to the first still fix, one hike stop duration before confirmation. */
        const val EXPECTED_AUTO_PAUSE_BACKDATE_MILLIS = 45_000L
        const val AWAIT_TIMEOUT_NANOS = 10_000_000_000L
    }
}
