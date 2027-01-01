package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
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
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Pins the exact `event=pause` summary line, which embeds the smart-track, point-density, sensor and
 * smart-elevation token groups, for a deterministic recording. Diagnostics exports are parsed by
 * these key names, so moving the formatting code must keep this output byte-for-byte identical.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RecordingTelemetryTokensTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        DebugTelemetry.clear()
        DebugTelemetry.setEnabledFromCaptureSettings(true)
    }

    @After
    fun tearDown() {
        DebugTelemetry.setEnabledFromCaptureSettings(false)
        DebugTelemetry.clear()
        Dispatchers.resetMain()
    }

    @Test
    fun pauseSummaryTokensStayByteForByteIdentical() =
        runTest {
            val clock = TestRecordingClock()
            val harness = TraceRecordingHarness(tempFolder.root, clock, sampleIntervalSeconds = FIX_INTERVAL_SECONDS)
            try {
                val viewModel = harness.createViewModel()
                settle()
                viewModel.onEffectiveRecordingSamplingIntervalChanged(FIX_INTERVAL_MILLIS)
                viewModel.onGpsSignalSnapshot(harness.freshSignal())
                viewModel.onLocation(harness.fixAt(0.0))?.join()
                viewModel.startRecording()
                repeat(FIXES) { index ->
                    clock.advance(FIX_INTERVAL_MILLIS)
                    viewModel.onLocation(harness.fixAt((index + 1) * STEP_METERS))?.join()
                }
                viewModel.pauseRecording()

                val line = DebugTelemetry.snapshot().single { PAUSE_MARKER in it }
                val tokens = line.substringAfter(PAUSE_MARKER)
                val golden = File(checkNotNull(javaClass.classLoader?.getResource(GOLDEN)).toURI()).readText().trimEnd()
                assertEquals(golden, tokens)
            } finally {
                harness.shutdown()
            }
        }

    private suspend fun TestScope.settle() {
        runCurrent()
        repeat(SETTLE_HOPS) {
            withContext(Dispatchers.IO) { Thread.yield() }
            runCurrent()
        }
    }

    private companion object {
        const val FIXES = 10
        const val STEP_METERS = 4.0
        const val FIX_INTERVAL_SECONDS = 3
        const val FIX_INTERVAL_MILLIS = FIX_INTERVAL_SECONDS * 1_000L
        const val SETTLE_HOPS = 5
        const val PAUSE_MARKER = "[TraceRecording] event=pause "
        const val GOLDEN = "recording/pause_summary_tokens.txt"
    }
}
