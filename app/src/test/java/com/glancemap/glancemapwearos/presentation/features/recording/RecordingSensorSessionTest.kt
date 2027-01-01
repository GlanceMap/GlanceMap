package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingSensorMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecordingSensorSessionTest {
    private val session = RecordingSensorSession()
    private var previous = RecordingSensorMetrics()

    private fun observe(metrics: RecordingSensorMetrics): RecordingExternalDistanceReading {
        val reading = session.observe(previous, metrics)
        previous = metrics
        return reading
    }

    private fun distance(
        meters: Double,
        atMillis: Long,
    ) = previous.copy(externalDistanceMeters = meters, externalDistanceUpdatedAtMillis = atMillis)

    private fun speed(
        mps: Float,
        atMillis: Long,
    ) = previous.copy(externalSpeedMps = mps, externalSpeedUpdatedAtMillis = atMillis)

    @Test
    fun podDistanceStartsTheSessionAtZero() {
        assertEquals(0.0, observe(distance(250.0, 1_000L)).sessionMeters!!, 0.001)
        assertEquals(40.0, observe(distance(290.0, 2_000L)).sessionMeters!!, 0.001)
    }

    @Test
    fun autoResumeRebasesSoPausedMovementIsNotAdded() {
        observe(distance(100.0, 1_000L))
        observe(distance(150.0, 2_000L))
        session.onAutoResume()
        // The pod counted 30 m while paused; that distance is dropped.
        assertEquals(50.0, observe(distance(180.0, 3_000L)).sessionMeters!!, 0.001)
        assertEquals(60.0, observe(distance(190.0, 4_000L)).sessionMeters!!, 0.001)
    }

    @Test
    fun restoredDraftContinuesFromItsDistance() {
        session.restore(externalSessionDistanceMeters = 107.0, externalIntegratedDistanceMeters = 90.0)
        observe(distance(600.0, 1_000L))
        assertEquals(117.0, observe(distance(610.0, 2_000L)).sessionMeters!!, 0.001)
        assertEquals(90.0, session.externalIntegratedDistanceMeters!!, 0.001)
    }

    @Test
    fun speedIntegratesWithTrapezoidsAndSkipsLongGaps() {
        observe(speed(2f, 1_000L))
        assertEquals(5.0, observe(speed(3f, 3_000L)).integratedMeters!!, 0.001)
        // A gap over 5 s adds nothing.
        assertEquals(5.0, observe(speed(3f, 9_000L)).integratedMeters!!, 0.001)
        assertEquals(6.5, observe(speed(3f, 9_500L)).integratedMeters!!, 0.001)
    }

    @Test
    fun eventCountsAddSensorDeltasAndResetClearsThem() {
        observe(previous.copy(heartRateSensorEventCount = 3L, stepCountUpdatedAtMillis = 10L))
        observe(previous.copy(heartRateSensorEventCount = 5L, cadenceUpdatedAtMillis = 20L))
        val counts = session.eventCounts()
        assertEquals(5, counts.heartRate)
        assertEquals(1, counts.step)
        assertEquals(1, counts.cadence)
        session.reset()
        assertEquals(0, session.eventCounts().heartRate)
        assertNull(session.externalSessionDistanceMeters)
    }
}
