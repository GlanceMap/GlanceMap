package com.glancemap.glancemapwearos.presentation.features.settings

import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState
import org.junit.Assert.assertEquals
import org.junit.Test

class CompassCalibrationPhaseTest {
    @Test
    fun theHintSucceedsAsSoonAsTheSensorIsCalibrated() {
        assertEquals(CompassCalibrationPhase.MOVE, phase(MagneticCalibrationState.UNCALIBRATED, 0L))
        assertEquals(CompassCalibrationPhase.MOVE, phase(MagneticCalibrationState.UNKNOWN, 4_000L))
        assertEquals(CompassCalibrationPhase.CALIBRATED, phase(MagneticCalibrationState.CALIBRATED, 4_000L))
    }

    @Test
    fun theCountdownEndsWithoutClaimingSuccessAndALateSuccessStillCounts() {
        val end = CALIBRATION_MOVE_MS
        assertEquals(CompassCalibrationPhase.MOVE, phase(MagneticCalibrationState.UNCALIBRATED, end - 1))
        assertEquals(CompassCalibrationPhase.NOT_YET, phase(MagneticCalibrationState.UNCALIBRATED, end))
        assertEquals(CompassCalibrationPhase.NOT_YET, phase(MagneticCalibrationState.UNKNOWN, end))
        assertEquals(CompassCalibrationPhase.CALIBRATED, phase(MagneticCalibrationState.CALIBRATED, end + 3_000))
    }

    @Test
    fun openedByHandACalibratedSensorStillGetsTheMovement() {
        val minimum = SETTINGS_MINIMUM_MOVE_MS
        assertEquals(CompassCalibrationPhase.MOVE, phase(MagneticCalibrationState.CALIBRATED, minimum - 1, minimum))
        assertEquals(CompassCalibrationPhase.CALIBRATED, phase(MagneticCalibrationState.CALIBRATED, minimum, minimum))
    }

    @Test
    fun theCountdownShowsWholeSecondsAndNeverGoesBelowZero() {
        assertEquals(10, calibrationSecondsLeft(0L))
        assertEquals(10, calibrationSecondsLeft(1L))
        assertEquals(1, calibrationSecondsLeft(CALIBRATION_MOVE_MS - 1))
        assertEquals(0, calibrationSecondsLeft(CALIBRATION_MOVE_MS + 5_000))
    }

    private fun phase(
        state: MagneticCalibrationState,
        elapsedMs: Long,
        minimumMoveMs: Long = 0L,
    ) = compassCalibrationPhase(state, elapsedMs, minimumMoveMs)
}
