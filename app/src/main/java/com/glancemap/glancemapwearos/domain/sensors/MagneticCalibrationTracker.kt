package com.glancemap.glancemapwearos.domain.sensors

import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class MagneticCalibrationState {
    UNKNOWN,
    UNCALIBRATED,
    CALIBRATED,
}

/**
 * What the magnetic sensor says about its own calibration while Google Fused runs. Only the calibration hint reads
 * this. It never reaches the heading, its trust or the map.
 *
 * Uncalibrated needs both an unreliable sensor and a field that cannot be the Earth's, so that a sensor that merely
 * reports a low accuracy never asks the user for anything. Readings in between keep the last state.
 */
internal class MagneticCalibrationTracker {
    private val _state = MutableStateFlow(MagneticCalibrationState.UNKNOWN)
    val state: StateFlow<MagneticCalibrationState> = _state.asStateFlow()

    private var candidate: MagneticCalibrationState? = null
    private var candidateSinceElapsedMs = 0L

    @Synchronized
    fun reset() {
        candidate = null
        _state.value = MagneticCalibrationState.UNKNOWN
    }

    @Synchronized
    fun onSample(
        accuracy: Int,
        strengthUt: Float,
        atElapsedMs: Long,
    ) {
        val next =
            when {
                strengthUt > MAX_EARTH_FIELD_UT ->
                    MagneticCalibrationState.UNCALIBRATED
                        .takeIf { accuracy <= SensorManager.SENSOR_STATUS_UNRELIABLE }
                accuracy >= SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> MagneticCalibrationState.CALIBRATED
                else -> null
            }
        if (next != candidate) {
            candidate = next
            candidateSinceElapsedMs = atElapsedMs
        }
        if (next == null) return
        val holdMs = if (next == MagneticCalibrationState.CALIBRATED) CALIBRATED_HOLD_MS else UNCALIBRATED_HOLD_MS
        if (atElapsedMs - candidateSinceElapsedMs >= holdMs) _state.value = next
    }

    private companion object {
        /** The Earth's field is 25 to 65 uT. The integrity engine's hard limit is the same 120 uT. */
        const val MAX_EARTH_FIELD_UT = 120f
        const val UNCALIBRATED_HOLD_MS = 3_000L
        const val CALIBRATED_HOLD_MS = 1_000L
    }
}
