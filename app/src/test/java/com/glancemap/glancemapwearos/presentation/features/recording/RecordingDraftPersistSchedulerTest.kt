package com.glancemap.glancemapwearos.presentation.features.recording

import android.content.Context
import android.content.ContextWrapper
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mapsforge.core.model.LatLong
import java.io.File

/** The draft write throttle, driven by an injected clock and the test scheduler's virtual time. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordingDraftPersistSchedulerTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    // The scheduler's coroutines, so a wait can also require that none is mid-write.
    private var schedulerJobs: Job? = null
    private var elapsedMillis = 1_000_000L
    private var state = recordingState(pointCount = 1)

    @After
    fun tearDown() {
        DebugTelemetry.setEnabledFromCaptureSettings(false)
        DebugTelemetry.clear()
    }

    @Test
    fun firstPointBatchWritesAtOnceThenWaitsTheFullInterval() =
        runTest {
            val store = TraceRecordingDraftStore(DirContext(tempFolder.root))
            val scheduler = scheduler(store)

            scheduler.schedulePointBatch()
            awaitDraftPoints(store, 1)

            state = recordingState(pointCount = 2)
            scheduler.schedulePointBatch()
            advanceTimeBy(RECORDING_DRAFT_PERSIST_INTERVAL_MS - 1)
            awaitIo()
            assertEquals(1, loadedPoints(store))

            // A second request while one is waiting does not move the deadline.
            scheduler.schedulePointBatch()
            advanceTimeBy(1)
            runCurrent()
            awaitDraftPoints(store, 2)
        }

    @Test
    fun pointBatchWaitsOnlyForWhatRemainsSinceAnImmediateWrite() =
        runTest {
            val store = TraceRecordingDraftStore(DirContext(tempFolder.root))
            val scheduler = scheduler(store)

            scheduler.persistNow(reason = "pause")
            awaitDraftPoints(store, 1)

            elapsedMillis += 20_000L
            state = recordingState(pointCount = 3)
            scheduler.schedulePointBatch()
            advanceTimeBy(39_999L)
            awaitIo()
            assertEquals(1, loadedPoints(store))
            advanceTimeBy(1L)
            runCurrent()
            awaitDraftPoints(store, 3)
        }

    @Test
    fun immediateWriteReplacesAWaitingBatchAndResetForgetsTheThrottle() =
        runTest {
            val store = TraceRecordingDraftStore(DirContext(tempFolder.root))
            val scheduler = scheduler(store)
            scheduler.persistNow(reason = "start")
            awaitDraftPoints(store, 1)

            state = recordingState(pointCount = 2)
            scheduler.schedulePointBatch()
            state = recordingState(pointCount = 4)
            scheduler.persistNow(reason = "pause")
            awaitDraftPoints(store, 4)
            // The cancelled batch never writes its later state over the immediate one.
            state = recordingState(pointCount = 5)
            advanceTimeBy(RECORDING_DRAFT_PERSIST_INTERVAL_MS * 2)
            awaitIo()
            assertEquals(4, loadedPoints(store))

            scheduler.reset()
            scheduler.schedulePointBatch()
            awaitDraftPoints(store, 5)
        }

    @Test
    fun inactiveOrSavingStateIsNotWrittenAndClearsRemoveTheDraft() =
        runTest {
            val store = TraceRecordingDraftStore(DirContext(tempFolder.root))
            val scheduler = scheduler(store)
            state = recordingState(pointCount = 2).copy(saving = true)
            scheduler.persistNow(reason = "save")
            state = recordingState(pointCount = 2).copy(active = false)
            scheduler.persistNow(reason = "stop")
            awaitIo()
            assertNull(runBlocking { store.load() })

            state = recordingState(pointCount = 2)
            scheduler.persistNow(reason = "start")
            awaitDraftPoints(store, 2)
            scheduler.clearAsync(reason = "user_discard")
            awaitUntil("draft cleared") { runBlocking { store.load() } == null }

            scheduler.persistNow(reason = "resume")
            awaitDraftPoints(store, 2)
            scheduler.clearAfterSave()
            assertNull(runBlocking { store.load() })
        }

    @Test
    fun writeFailureIsLoggedWithItsReasonAndNotThrown() =
        runTest {
            DebugTelemetry.setEnabledFromCaptureSettings(true)
            val blocker = File(tempFolder.root, "blocked").apply { writeText("not a directory") }
            val scheduler = scheduler(TraceRecordingDraftStore(FileAsDirContext(blocker)))

            scheduler.persistNow(reason = "pause")

            awaitUntil("draft failure logged") {
                DebugTelemetry.snapshot().any { "event=draft_failure reason=pause" in it }
            }
        }

    private fun TestScope.scheduler(store: TraceRecordingDraftStore) =
        RecordingDraftPersistScheduler(
            scope =
                CoroutineScope(
                    backgroundScope.coroutineContext +
                        Job(backgroundScope.coroutineContext[Job]).also { schedulerJobs = it },
                ),
            draftStore = store,
            elapsedRealtimeMillis = { elapsedMillis },
            currentState = { state },
            lastUiAction = { "test" },
        )

    private fun loadedPoints(store: TraceRecordingDraftStore): Int? = runBlocking { store.load() }?.points?.size

    private fun TestScope.awaitDraftPoints(
        store: TraceRecordingDraftStore,
        count: Int,
    ) = awaitUntil("draft with $count points") { loadedPoints(store) == count }

    private fun TestScope.awaitIo() = awaitUntil("queued work", requireIdle = false) { true }

    /**
     * Lets IO the scheduler started finish, then runs what it queued. It blocks rather than suspends:
     * a suspended test body lets runTest skip virtual time ahead and fire a throttled write early.
     */
    private fun TestScope.awaitUntil(
        what: String,
        requireIdle: Boolean = true,
        condition: () -> Boolean,
    ) {
        val deadline = System.nanoTime() + AWAIT_TIMEOUT_NANOS
        runCurrent()
        repeat(SETTLE_HOPS) {
            Thread.yield()
            runCurrent()
        }
        while (!condition() || (requireIdle && schedulerJobs?.children?.any { it.isActive } == true)) {
            assertTrue("Timed out waiting for $what", System.nanoTime() < deadline)
            Thread.yield()
            runCurrent()
        }
    }

    private fun recordingState(pointCount: Int): TraceRecordingUiState =
        TraceRecordingUiState(
            active = true,
            startedAtMillis = START_MILLIS,
            points =
                List(pointCount) { index ->
                    RecordedTracePoint(
                        latLong = LatLong(45.0 + index * 0.0001, 6.0),
                        elevationMeters = 500.0,
                        timeMillis = START_MILLIS + index * 3_000L,
                        accuracyMeters = 4f,
                        speedMps = 1.3f,
                    )
                },
        )

    private class DirContext(
        private val root: File,
    ) : ContextWrapper(null) {
        override fun getDir(
            name: String,
            mode: Int,
        ): File = File(root, "app_$name").apply { mkdirs() }

        override fun getApplicationContext(): Context = this
    }

    /** Hands the draft store a plain file as its directory, so every write fails. */
    private class FileAsDirContext(
        private val file: File,
    ) : ContextWrapper(null) {
        override fun getDir(
            name: String,
            mode: Int,
        ): File = file

        override fun getApplicationContext(): Context = this
    }

    private companion object {
        const val START_MILLIS = 1_767_000_000_000L
        const val SETTLE_HOPS = 3
        const val AWAIT_TIMEOUT_NANOS = 10_000_000_000L
    }
}
