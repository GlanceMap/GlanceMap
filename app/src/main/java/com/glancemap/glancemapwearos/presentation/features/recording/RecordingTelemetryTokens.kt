package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingSensorMetrics

// Diagnostics exports are parsed by these key names: keep every token and its formatting unchanged.

/** Sensor callback counts since the session started, for the sensor token group. */
internal data class RecordingSensorEventCounts(
    val heartRate: Int,
    val step: Int,
    val cadence: Int,
    val pressure: Int,
)

internal fun smartTrackTelemetryTokens(snapshot: RecordingSmartTrackTelemetrySnapshot): String {
    val policy = snapshot.accuracyPolicy
    return "smartTrackMotionEvaluatedFixCount=${snapshot.motionEvaluatedFixCount} " +
        "smartTrackAcceptedReportedSpeedCount=${snapshot.acceptedReportedSpeedCount} " +
        "smartTrackAcceptedSensorCount=${snapshot.acceptedSensorCount} " +
        "smartTrackAcceptedConfirmedSlowCount=${snapshot.acceptedConfirmedSlowCount} " +
        "smartTrackAcceptedDelayedDeliveryRecoveryCount=${snapshot.acceptedDelayedDeliveryRecoveryCount} " +
        "smartTrackSuppressedStationaryCount=${snapshot.suppressedStationaryCount} " +
        "smartTrackSuppressedStepStillnessCount=${snapshot.suppressedStepStillnessCount} " +
        "smartTrackHeldSlowCount=${snapshot.heldSlowCount} " +
        "smartTrackSegmentStartBypassCount=${snapshot.segmentStartBypassCount} " +
        "smartTrackStepMotionEvidenceCount=${snapshot.stepMotionEvidenceCount} " +
        "smartTrackCadenceMotionEvidenceCount=${snapshot.cadenceMotionEvidenceCount} " +
        "smartTrackSpeedAboveThresholdCount=${snapshot.speedAboveThresholdCount} " +
        "smartTrackCredibleSpeedCount=${snapshot.credibleSpeedCount} " +
        "smartTrackNoMotionSensorDataCount=${snapshot.noMotionSensorDataCount} " +
        "smartTrackStationaryRadiusSampleCount=${snapshot.stationaryRadiusSampleCount} " +
        "smartTrackStationaryRadiusAvgMeters=${
            snapshot.stationaryRadiusAverageMeters?.formatTelemetry(2) ?: "na"
        } " +
        "smartTrackStationaryRadiusMaxMeters=${
            snapshot.stationaryRadiusMaxMeters?.formatTelemetry(2) ?: "na"
        } " +
        "smartTrackNonAcceptedDisplacementSampleCount=${snapshot.nonAcceptedDisplacementSampleCount} " +
        "smartTrackNonAcceptedDisplacementAvgMeters=${
            snapshot.nonAcceptedDisplacementAverageMeters?.formatTelemetry(2) ?: "na"
        } " +
        "smartTrackNonAcceptedDisplacementMaxMeters=${
            snapshot.nonAcceptedDisplacementMaxMeters?.formatTelemetry(2) ?: "na"
        } " +
        "smartTrackPoorAccuracyRejectedCount=${snapshot.poorAccuracyRejectedCount} " +
        "smartTrackNonMonotonicRejectedCount=${snapshot.nonMonotonicRejectedCount} " +
        "smartTrackImplausibleJumpHeldCount=${snapshot.implausibleJumpHeldCount} " +
        "smartTrackConfirmedSustainedMovementCount=${snapshot.confirmedSustainedMovementCount} " +
        "smartTrackAdaptiveAccuracyFixCount=${snapshot.adaptiveAccuracyFixCount} " +
        "smartTrackAccuracyBaselineSampleCount=${policy?.sampleCount ?: -1} " +
        "smartTrackAccuracyBaselineMedianMeters=${
            policy?.baselineMedianMeters?.formatTelemetry(1) ?: "na"
        } " +
        "smartTrackAccuracyProfileLimitMeters=${policy?.profileLimitMeters?.formatTelemetry(1) ?: "na"} " +
        "smartTrackAccuracyResolvedLimitMeters=${policy?.resolvedLimitMeters?.formatTelemetry(1) ?: "na"} " +
        "smartTrackAdaptiveAccuracyLimitActive=${policy?.adaptiveLimitActive ?: "na"}"
}

internal fun recordingPointDensityTelemetryTokens(snapshot: RecordingPointDensityTelemetrySnapshot): String =
    "locationCallbackReceivedCount=${snapshot.callbackReceivedCount} " +
        "usableLocationCallbackCount=${snapshot.usableCallbackCount} " +
        "smartTrackDecisionCount=${snapshot.smartTrackDecisionCount} " +
        "storedPointCount=${snapshot.storedPointCount} " +
        "movingExpectedStoredSampleCount=${snapshot.movingExpectedStoredSampleCount} " +
        "movingStoredSampleCount=${snapshot.movingStoredSampleCount} " +
        "movingStoredSampleCaptureRatePercent=${snapshot.movingStoredSampleCaptureRatePercent ?: "na"} " +
        "movingGapCount=${snapshot.movingGapCount} " +
        "movingGapMaxMs=${snapshot.movingGapMaxMs} " +
        "movingGapEndpointDistanceMaxM=${snapshot.movingGapEndpointDistanceMaxM?.formatTelemetry(1) ?: "na"} " +
        "stationaryGapCount=${snapshot.stationaryGapCount} " +
        "stationaryGapMaxMs=${snapshot.stationaryGapMaxMs} " +
        "slowMovementGapCount=${snapshot.slowMovementGapCount} " +
        "slowMovementGapMaxMs=${snapshot.slowMovementGapMaxMs} " +
        "unknownCallbackGapCount=${snapshot.unknownCallbackGapCount} " +
        "unknownCallbackGapMaxMs=${snapshot.unknownCallbackGapMaxMs}"

internal fun sensorTelemetryTokens(
    nowMillis: Long,
    metrics: RecordingSensorMetrics,
    externalSessionDistanceMeters: Double?,
    externalIntegratedDistanceMeters: Double?,
    events: RecordingSensorEventCounts,
): String =
    "liveHeartRateBpm=${metrics.heartRateBpm ?: -1} " +
        "liveStepCount=${metrics.stepCount ?: -1} " +
        "liveCadenceSpm=${metrics.cadenceSpm ?: -1} " +
        "liveExternalSpeedMps=${metrics.externalSpeedMps ?: -1f} " +
        "liveExternalRawDistanceUnits=${metrics.externalDistanceRawUnits ?: -1} " +
        "liveExternalDistanceMeters=${metrics.externalDistanceMeters?.toInt() ?: -1} " +
        "liveExternalSessionDistanceMeters=${externalSessionDistanceMeters?.toInt() ?: -1} " +
        "liveExternalIntegratedDistanceMeters=${externalIntegratedDistanceMeters?.toInt() ?: -1} " +
        "liveExternalPowerWatts=${metrics.externalPowerWatts ?: -1} " +
        "liveExternalBatteryPercent=${metrics.externalBatteryLevelPercent ?: -1} " +
        "livePressureHpa=${metrics.barometricPressureHpa?.toInt() ?: -1} " +
        "heartRateAgeMs=${sensorAgeMillis(nowMillis, metrics.heartRateUpdatedAtMillis)} " +
        "stepCountAgeMs=${sensorAgeMillis(nowMillis, metrics.stepCountUpdatedAtMillis)} " +
        "cadenceAgeMs=${sensorAgeMillis(nowMillis, metrics.cadenceUpdatedAtMillis)} " +
        "externalSpeedAgeMs=${sensorAgeMillis(nowMillis, metrics.externalSpeedUpdatedAtMillis)} " +
        "externalDistanceAgeMs=${sensorAgeMillis(
            nowMillis,
            metrics.externalDistanceUpdatedAtMillis,
        )} " +
        "externalPowerAgeMs=${sensorAgeMillis(nowMillis, metrics.externalPowerUpdatedAtMillis)} " +
        "externalBatteryAgeMs=${sensorAgeMillis(nowMillis, metrics.externalBatteryUpdatedAtMillis)} " +
        "pressureAgeMs=${sensorAgeMillis(nowMillis, metrics.barometricPressureUpdatedAtMillis)} " +
        "heartRateSensorEvents=${events.heartRate} " +
        "stepSensorEvents=${events.step} " +
        "cadenceSensorEvents=${events.cadence} " +
        "pressureSensorEvents=${events.pressure}"

internal fun smartElevationTelemetryTokens(diagnostics: RecordingSmartElevationDiagnostics): String =
    "smartElevationVersion=$RECORDING_ELEVATION_FILTER_VERSION " +
        "pressureObservations=${diagnostics.pressure.observationCount} " +
        "pressureOutliers=${diagnostics.pressure.outlierCount} " +
        "pressureInvalid=${diagnostics.pressure.invalidCount} " +
        "pressureRestarts=${diagnostics.pressure.restartCount} " +
        "pressureDeltas=${diagnostics.pressureDeltaCount} " +
        "pressurePlausibilityLimited=${diagnostics.plausibilityLimitedCount} " +
        "pressureWarmupSuppressed=${diagnostics.pressureWarmupSuppressedCount} " +
        "pressureWarmupDownWeighted=${diagnostics.pressureWarmupDownWeightedCount} " +
        "pressureStalePoints=${diagnostics.stalePressurePointCount} " +
        "pressureGapRebases=${diagnostics.gapRebaseCount} " +
        "pressureRawDeltaM=${diagnostics.lastPressureDeltaMeters.formatTelemetry(2)} " +
        "pressureAcceptedDeltaM=${diagnostics.lastAcceptedPressureDeltaMeters.formatTelemetry(2)} " +
        "anchorResidualM=${diagnostics.lastAnchorResidualMeters?.formatTelemetry(1) ?: "na"} " +
        "demAnchorPoints=${diagnostics.demAnchorCount} gpsAnchorPoints=${diagnostics.gpsAnchorCount}"

private fun sensorAgeMillis(
    nowMillis: Long,
    updatedAtMillis: Long,
): Long = updatedAtMillis.takeIf { it > 0L }?.let { (nowMillis - it).coerceAtLeast(0L) } ?: -1L
