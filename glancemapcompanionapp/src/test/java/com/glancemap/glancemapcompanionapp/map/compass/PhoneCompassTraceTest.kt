package com.glancemap.glancemapcompanionapp.map.compass

import android.hardware.SensorManager
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureSlot
import com.glancemap.glancemapcompanionapp.map.layers.summary
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class PhoneCompassTraceTest {
    private lateinit var directory: File
    private var nowMs = 0L

    @Before
    fun setUp() {
        directory = File(System.getProperty("java.io.tmpdir"), "phone-compass-trace-${System.nanoTime()}")
        PhoneDebugCapture.useTestStorage(directory)
        PhoneCompassTrace.resetForTest()
        PhoneCompassTrace.clock = { nowMs }
    }

    @After
    fun tearDown() {
        PhoneDebugCapture.stop()
        PhoneCompassTrace.resetForTest()
        directory.deleteRecursively()
    }

    @Test
    fun windowSummarisesRateLatencyAndWraparoundThroughNorth() {
        val aggregator = PhoneCompassTraceAggregator()
        aggregator.record(sample(atMs = 0L, heading = 350f))
        aggregator.record(sample(atMs = 100L, heading = 355f))
        aggregator.record(sample(atMs = 200L, heading = 5f))
        aggregator.record(sample(atMs = 300L, heading = 10f))

        val window = aggregator.record(sample(atMs = 5_000L, heading = 10f)).single { "compass_window" in it }

        assertTrue(window, "samples=4" in window)
        assertTrue(window, "maxGapMs=100" in window)
        assertTrue(window, "latencyAvgMs=20" in window)
        assertTrue(window, "input=350->10/net20/spread20/step10" in window)
        assertTrue(window, "accuracy=High..High" in window)
    }

    @Test
    fun stateOnlyUpdatesEmitChangesWithoutCountingAsSamples() {
        val aggregator = PhoneCompassTraceAggregator()
        val initial = aggregator.record(sample(atMs = 0L, heading = 90f))
        assertTrue(initial.single().startsWith("event=compass_initial"))

        val change =
            aggregator.record(
                sample(atMs = 50L, heading = 90f, sensor = false, accuracy = SensorManager.SENSOR_STATUS_ACCURACY_LOW),
            )
        assertEquals(listOf("event=compass_change field=accuracy from=High to=Low heading=90"), change)

        val window = aggregator.flush(nowElapsedMs = 1_000L).single()
        assertTrue(window, "samples=1" in window)
        assertTrue(aggregator.summary(), "State changes: 1" in aggregator.summary())
    }

    @Test
    fun longSampleGapIsReportedImmediately() {
        val aggregator = PhoneCompassTraceAggregator()
        aggregator.record(sample(atMs = 0L, heading = 0f))
        val lines = aggregator.record(sample(atMs = 1_500L, heading = 0f))
        assertTrue(lines.toString(), "event=compass_gap gapMs=1500 pipeline=ROTATION_VECTOR" in lines)
    }

    @Test
    fun traceWritesNothingUntilRequestedDuringCapture() {
        PhoneDebugCapture.start()
        PhoneCompassTrace.record(sample(atMs = 0L, heading = 0f))
        assertTrue(PhoneDebugCapture.snapshot().none { PHONE_COMPASS_TRACE_TAG in it })

        PhoneCompassTrace.setRequested(true)
        PhoneCompassTrace.record(sample(atMs = 0L, heading = 0f))

        val traced = PhoneDebugCapture.snapshot().filter { PHONE_COMPASS_TRACE_TAG in it }
        assertTrue(traced.toString(), traced.first().contains("event=compass_trace_start"))
        assertTrue(traced.toString(), traced.any { "event=compass_initial" in it })
    }

    @Test
    fun requestWithoutCaptureStaysArmedAndWritesNothing() {
        PhoneCompassTrace.setRequested(true)
        PhoneCompassTrace.record(sample(atMs = 0L, heading = 0f))
        assertEquals(false, PhoneCompassTrace.isActive())

        PhoneDebugCapture.start()
        assertTrue(PhoneCompassTrace.isActive())
    }

    @Test
    fun stoppingCaptureFlushesPartialWindowAndSummary() {
        PhoneCompassTrace.setRequested(true)
        PhoneDebugCapture.start()
        PhoneCompassTrace.record(sample(atMs = 0L, heading = 0f))
        PhoneCompassTrace.record(sample(atMs = 100L, heading = 2f))
        nowMs = 2_000L

        PhoneDebugCapture.stop()

        assertTrue(PhoneDebugCapture.snapshot().any { "event=compass_window durationMs=2000 samples=2" in it })
        val summary = PhoneDebugCapture.sectionForTest(PhoneDebugCaptureSlot.CURRENT, "compass_trace")
        assertNotNull(summary)
        assertTrue(summary!!, "Samples: 2" in summary)
    }

    @Test
    fun turningTraceOffMidCaptureLogsStop() {
        PhoneCompassTrace.setRequested(true)
        PhoneDebugCapture.start()
        PhoneCompassTrace.record(sample(atMs = 0L, heading = 0f))
        nowMs = 500L

        PhoneCompassTrace.setRequested(false)
        PhoneCompassTrace.record(sample(atMs = 600L, heading = 0f))

        val traced = PhoneDebugCapture.snapshot().filter { PHONE_COMPASS_TRACE_TAG in it }
        assertTrue(traced.last(), traced.last().contains("event=compass_trace_stop reason=manual"))
    }

    private fun sample(
        atMs: Long,
        heading: Float,
        sensor: Boolean = true,
        accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
    ) = PhoneCompassTraceSample(
        atElapsedMs = atMs,
        sensorElapsedMs = if (sensor) atMs - 20L else null,
        pipeline = PhoneCompassPipeline.ROTATION_VECTOR,
        inputHeadingDegrees = heading,
        outputHeadingDegrees = heading,
        accuracy = accuracy,
        renderable = true,
        calibrationRecommended = false,
        magneticInterference = false,
    )
}
