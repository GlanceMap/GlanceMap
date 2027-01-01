package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingSensorMetrics

/** External distance seen by one sensor update: the session distance and the speed-integrated distance. */
internal data class RecordingExternalDistanceReading(
    val sessionMeters: Double?,
    val integratedMeters: Double?,
)

/**
 * Per-session bookkeeping for sensor updates: external (RunPod) distance bases, speed integration and
 * sensor event counts. [TraceRecordingViewModel] decides when a session starts, resumes or is restored
 * from a draft; this class keeps the numbers consistent across those moments.
 */
internal class RecordingSensorSession {
    private var externalDistanceBaseMeters: Double? = null
    var externalSessionDistanceMeters: Double? = null
        private set
    var externalIntegratedDistanceMeters: Double? = null
        private set
    private var externalSpeedIntegrationLastTimeMillis: Long? = null
    private var externalSpeedIntegrationLastMps: Float? = null
    private var externalDistanceRebaseAfterAutoPause = false
    private var heartRateSensorEventCount = 0
    private var stepSensorEventCount = 0
    private var cadenceSensorEventCount = 0
    private var pressureSensorEventCount = 0

    fun reset() {
        externalDistanceBaseMeters = null
        externalDistanceRebaseAfterAutoPause = false
        externalSessionDistanceMeters = null
        externalIntegratedDistanceMeters = null
        externalSpeedIntegrationLastTimeMillis = null
        externalSpeedIntegrationLastMps = null
        heartRateSensorEventCount = 0
        stepSensorEventCount = 0
        cadenceSensorEventCount = 0
        pressureSensorEventCount = 0
    }

    /** A restored draft keeps its distances; the pod's base is learned again from its next reading. */
    fun restore(
        externalSessionDistanceMeters: Double?,
        externalIntegratedDistanceMeters: Double?,
    ) {
        externalDistanceBaseMeters = null
        externalDistanceRebaseAfterAutoPause = false
        this.externalSessionDistanceMeters = externalSessionDistanceMeters
        this.externalIntegratedDistanceMeters = externalIntegratedDistanceMeters
        externalSpeedIntegrationLastTimeMillis = null
        externalSpeedIntegrationLastMps = null
    }

    /** The pod kept counting during an auto-pause, so its next distance becomes the new base. */
    fun onAutoResume() {
        externalDistanceRebaseAfterAutoPause = true
        externalSpeedIntegrationLastTimeMillis = null
        externalSpeedIntegrationLastMps = null
    }

    fun eventCounts(): RecordingSensorEventCounts =
        RecordingSensorEventCounts(
            heartRate = heartRateSensorEventCount,
            step = stepSensorEventCount,
            cadence = cadenceSensorEventCount,
            pressure = pressureSensorEventCount,
        )

    fun observe(
        previous: RecordingSensorMetrics,
        metrics: RecordingSensorMetrics,
    ): RecordingExternalDistanceReading {
        updateSensorEventCounts(previous = previous, next = metrics)
        val integratedDistanceMeters =
            if (metrics.externalSpeedUpdatedAtMillis > previous.externalSpeedUpdatedAtMillis) {
                updateExternalSpeedIntegration(metrics)
            } else {
                externalIntegratedDistanceMeters
            }
        if (externalDistanceRebaseAfterAutoPause &&
            metrics.externalDistanceUpdatedAtMillis > previous.externalDistanceUpdatedAtMillis
        ) {
            metrics.externalDistanceMeters?.takeIf { it.isFinite() && it >= 0.0 }?.let {
                externalDistanceBaseMeters = it - (externalSessionDistanceMeters ?: 0.0)
                externalDistanceRebaseAfterAutoPause = false
            }
        }
        val externalDistanceUpdate =
            metrics.externalDistanceMeters?.let { distance ->
                advanceExternalDistanceSession(
                    totalDistanceMeters = distance,
                    baseMeters = externalDistanceBaseMeters,
                    previousSessionMeters = externalSessionDistanceMeters,
                )
            }
        externalDistanceUpdate?.let { update ->
            externalDistanceBaseMeters = update.baseMeters
            externalSessionDistanceMeters = update.sessionMeters
        }
        return RecordingExternalDistanceReading(
            sessionMeters = externalDistanceUpdate?.sessionMeters,
            integratedMeters = integratedDistanceMeters,
        )
    }

    private fun updateSensorEventCounts(
        previous: RecordingSensorMetrics,
        next: RecordingSensorMetrics,
    ) {
        if (next.heartRateSensorEventCount > previous.heartRateSensorEventCount) {
            val newEvents = next.heartRateSensorEventCount - previous.heartRateSensorEventCount
            heartRateSensorEventCount =
                (heartRateSensorEventCount.toLong() + newEvents)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
        } else if (
            next.heartRateFromBluetooth &&
            next.heartRateUpdatedAtMillis > previous.heartRateUpdatedAtMillis
        ) {
            heartRateSensorEventCount += 1
        }
        if (next.stepCountUpdatedAtMillis > previous.stepCountUpdatedAtMillis) {
            stepSensorEventCount += 1
        }
        if (next.cadenceUpdatedAtMillis > previous.cadenceUpdatedAtMillis) {
            cadenceSensorEventCount += 1
        }
        if (next.barometricPressureSensorEventCount > previous.barometricPressureSensorEventCount) {
            val newEvents =
                next.barometricPressureSensorEventCount - previous.barometricPressureSensorEventCount
            pressureSensorEventCount =
                (pressureSensorEventCount.toLong() + newEvents)
                    .coerceAtMost(Int.MAX_VALUE.toLong())
                    .toInt()
        }
    }

    private fun updateExternalSpeedIntegration(metrics: RecordingSensorMetrics): Double? {
        val speedMps =
            metrics.externalSpeedMps?.takeIf { it.isFinite() && it >= 0f } ?: return externalIntegratedDistanceMeters
        val sampleTimeMillis =
            metrics.externalSpeedUpdatedAtMillis.takeIf { it > 0L } ?: return externalIntegratedDistanceMeters
        val previousTimeMillis = externalSpeedIntegrationLastTimeMillis
        val previousSpeedMps = externalSpeedIntegrationLastMps
        if (previousTimeMillis != null && sampleTimeMillis > previousTimeMillis) {
            val deltaMillis = sampleTimeMillis - previousTimeMillis
            if (deltaMillis <= EXTERNAL_SPEED_INTEGRATION_MAX_GAP_MS) {
                val averageSpeedMps = ((previousSpeedMps ?: speedMps) + speedMps) / 2.0
                externalIntegratedDistanceMeters =
                    (externalIntegratedDistanceMeters ?: 0.0) + averageSpeedMps * (deltaMillis / 1000.0)
            }
        }
        externalSpeedIntegrationLastTimeMillis = sampleTimeMillis
        externalSpeedIntegrationLastMps = speedMps
        return externalIntegratedDistanceMeters
    }
}

private const val EXTERNAL_SPEED_INTEGRATION_MAX_GAP_MS = 5_000L
