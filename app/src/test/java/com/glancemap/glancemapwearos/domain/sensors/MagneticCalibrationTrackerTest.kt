package com.glancemap.glancemapwearos.domain.sensors

import org.junit.Assert.assertEquals
import org.junit.Test

class MagneticCalibrationTrackerTest {
    private val tracker = MagneticCalibrationTracker()
    private var nowMs = 1_000L

    @Test
    fun anUncalibratedSensorIsReportedOnlyAfterItLasted() {
        feed(accuracy = 0, strengthUt = 2_030f, durationMs = 2_900)
        assertState(MagneticCalibrationState.UNKNOWN)
        feed(accuracy = 0, strengthUt = 2_030f, durationMs = 200)
        assertState(MagneticCalibrationState.UNCALIBRATED)
    }

    @Test
    fun lowAccuracyInANormalFieldNeverAsksForCalibration() {
        feed(accuracy = 0, strengthUt = 48f, durationMs = 60_000)
        feed(accuracy = 1, strengthUt = 48f, durationMs = 60_000)
        assertState(MagneticCalibrationState.UNKNOWN)
    }

    @Test
    fun aStrongFieldWithATrustedSensorIsAMagnetNearbyAndNotAMissingCalibration() {
        feed(accuracy = 3, strengthUt = 300f, durationMs = 60_000)
        assertState(MagneticCalibrationState.UNKNOWN)
    }

    @Test
    fun theMovementEndsInCalibratedOnceTheSensorStaysReliable() {
        feed(accuracy = 0, strengthUt = 2_030f, durationMs = 5_000)
        feed(accuracy = 1, strengthUt = 56f, durationMs = 2_000)
        assertState(MagneticCalibrationState.UNCALIBRATED)
        feed(accuracy = 2, strengthUt = 63f, durationMs = 900)
        assertState(MagneticCalibrationState.UNCALIBRATED)
        feed(accuracy = 3, strengthUt = 55f, durationMs = 200)
        assertState(MagneticCalibrationState.CALIBRATED)
    }

    @Test
    fun aBriefGoodReadingIsNotASuccess() {
        feed(accuracy = 0, strengthUt = 2_095f, durationMs = 5_000)
        feed(accuracy = 2, strengthUt = 72f, durationMs = 500)
        feed(accuracy = 0, strengthUt = 2_095f, durationMs = 500)
        feed(accuracy = 2, strengthUt = 72f, durationMs = 700)
        assertState(MagneticCalibrationState.UNCALIBRATED)
    }

    @Test
    fun aRestartForgetsTheStateAndItsTimer() {
        feed(accuracy = 0, strengthUt = 2_030f, durationMs = 5_000)
        tracker.reset()
        assertState(MagneticCalibrationState.UNKNOWN)
        feed(accuracy = 0, strengthUt = 2_030f, durationMs = 2_000)
        assertState(MagneticCalibrationState.UNKNOWN)
    }

    private fun feed(
        accuracy: Int,
        strengthUt: Float,
        durationMs: Long,
    ) {
        val endMs = nowMs + durationMs
        while (nowMs <= endMs) {
            tracker.onSample(accuracy, strengthUt, nowMs)
            nowMs += 100
        }
    }

    private fun assertState(expected: MagneticCalibrationState) = assertEquals(expected, tracker.state.value)
}
