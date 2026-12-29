package com.glancemap.glancemapwearos.presentation.features.settings

import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState

internal enum class CompassCalibrationPhase { MOVE, CALIBRATED, NOT_YET }

/** Success comes from the sensor itself, also when it arrives after the countdown. */
internal fun compassCalibrationPhase(
    state: MagneticCalibrationState,
    elapsedMs: Long,
    minimumMoveMs: Long,
): CompassCalibrationPhase =
    when {
        state == MagneticCalibrationState.CALIBRATED && elapsedMs >= minimumMoveMs -> CompassCalibrationPhase.CALIBRATED
        elapsedMs >= CALIBRATION_MOVE_MS -> CompassCalibrationPhase.NOT_YET
        else -> CompassCalibrationPhase.MOVE
    }

internal fun calibrationSecondsLeft(elapsedMs: Long): Int {
    val leftMs = (CALIBRATION_MOVE_MS - elapsedMs).coerceAtLeast(0L)
    return ((leftMs + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
}

internal const val CALIBRATION_MOVE_MS = 20_000L

/** Opened by hand the sensor is often calibrated already: still give the movement time to refine it. */
internal const val SETTINGS_MINIMUM_MOVE_MS = 6_000L
private const val MILLIS_PER_SECOND = 1_000L
