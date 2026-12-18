package com.glancemap.glancemapwearos.core.service.diagnostics

import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.FixGapBuckets
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.RecordingDistanceComparisonInsights
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.RecordingTrackFilterInsights
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.TelemetryInsights
import kotlin.math.roundToInt

/** Turns a telemetry capture window into the location and recording figures of a diagnostics export. */
internal fun deriveTelemetryInsights(
    lines: List<String>,
    captureWindowEndEpochMs: Long?,
): TelemetryInsights {
    if (lines.isEmpty()) return TelemetryInsights()

    var burstStartCount = 0
    var burstEndCount = 0
    var availabilityTrueCount = 0
    var availabilityFalseCount = 0
    var availabilityInferredFromFixCount = 0
    var screenResumeCount = 0
    var screenPauseCount = 0
    var ambientEnterCount = 0
    var ambientExitCount = 0
    var trackingEnabledTrueCount = 0
    var trackingEnabledFalseCount = 0
    var trackingDisabledByScreenPauseCount = 0
    var requestAppliedCount = 0
    var requestModeBurstCount = 0
    var requestModeStationaryBoundCount = 0
    var requestModeStationaryBackgroundCount = 0
    var requestModeOtherwiseCount = 0
    var lastObservedBound: Boolean? = null
    var lastObservedTrackingEnabled: Boolean? = null
    var lastObservedKeepOpen: Boolean? = null
    var startupBogusSampleIgnoredCount = 0
    var staleFixDropCount = 0
    var sourceMismatchDropCount = 0
    var immediateRequestGuardSkipCount = 0
    var immediateRequestDeferredWakeBurstCount = 0
    var gpsFreshTrueCount = 0
    var gpsFreshFalseCount = 0
    var passiveExternalSignalSampleCount = 0
    var passiveExternalFreshSampleCount = 0
    var passiveExternalStaleSampleCount = 0
    var passiveExternalAcceptedSampleCount = 0
    var passiveExternalRejectedSampleCount = 0
    var passiveExternalLastAgeMs: Long? = null
    var passiveExternalMinAgeMs: Long? = null
    var passiveExternalMaxAgeMs: Long? = null
    var passiveExternalLastMaxAgeMs: Long? = null
    var passiveExternalLastAccuracyM: Float? = null
    var passiveExternalLastProvider: String? = null
    var watchGpsDegradedEnteredCount = 0
    var watchGpsDegradedClearedCount = 0
    var watchGpsDegradedSampleCount = 0
    var watchGpsDegradedLastObserved: Boolean? = null
    var watchGpsSelfHealSkippedCount = 0
    var watchGpsSelfHealRestartCount = 0
    var watchGpsSelfHealMaxSearchAgeMs: Long? = null
    var batchEventCount = 0
    var batchOriginAutoFusedCount = 0
    var batchOriginPassiveExternalCount = 0
    var batchOriginWatchGpsCount = 0
    var batchFallbackCount = 0
    var batchDuplicateCandidatesDroppedTotal = 0
    var batchRawCandidatesTotal = 0
    var batchNormalizedCandidatesTotal = 0
    var batchAcceptedCandidatesTotal = 0
    var batchRawCandidatesMax = 0
    var batchNormalizedCandidatesMax = 0
    var callbackAcceptedFixCount = 0
    var immediateAcceptedFixCount = 0
    var acceptedFixOriginAutoFusedCount = 0
    var acceptedFixOriginPassiveExternalCount = 0
    var acceptedFixOriginWatchGpsCount = 0
    var requestBackendAutoFusedCount = 0
    var requestBackendPassiveExternalCount = 0
    var requestBackendWatchGpsCount = 0
    var failoverAutoToWatchAccuracyCount = 0
    var failoverAutoToWatchNoFixCount = 0
    var failoverWatchToAutoCount = 0
    var failoverClearedTrackingDisabledCount = 0
    var failoverClearedOtherCount = 0
    var fixProviderGpsCount = 0
    var fixProviderFusedCount = 0
    var screenOnFixGapSampleCount = 0
    var screenOnFixGapSumMs = 0L
    var screenOnFixGapMaxMs = 0L
    var interactiveFixGapSampleCount = 0
    var interactiveFixGapSumMs = 0L
    var interactiveFixGapMaxMs = 0L
    var nonInteractiveFixGapSampleCount = 0
    var nonInteractiveFixGapSumMs = 0L
    var nonInteractiveFixGapMaxMs = 0L
    var unknownScreenFixGapSampleCount = 0
    var unknownScreenFixGapSumMs = 0L
    var unknownScreenFixGapMaxMs = 0L
    var delayedFixGapCount = 0
    var turnByTurnSampleCount = 0
    var turnByTurnActiveSampleCount = 0
    var turnByTurnPausedSampleCount = 0
    var turnByTurnOffRouteSampleCount = 0
    var turnByTurnGuideBackActiveSampleCount = 0
    var turnByTurnGuideBackPromptSampleCount = 0
    var turnByTurnStartHereDecisionCount = 0
    var turnByTurnReverseDecisionCount = 0
    var turnByTurnGeometryInstructionSampleCount = 0
    var turnByTurnBrouterHintInstructionSampleCount = 0
    var turnByTurnTurnHapticCount = 0
    var turnByTurnOffRouteHapticCount = 0
    var turnByTurnTurnAlertFiredCount = 0
    var turnByTurnTurnAlertFilteredCount = 0
    var turnByTurnTurnAlertOffRouteCount = 0
    var turnByTurnTurnAlertMissedWindowCount = 0
    var turnByTurnMaxDistanceToRouteMeters: Int? = null
    var recordingStartCount = 0
    var recordingRecoveredCount = 0
    var recordingPauseCount = 0
    var recordingResumeCount = 0
    var recordingPointSampleCount = 0
    var recordingSaveStartCount = 0
    var recordingSaveSuccessCount = 0
    var recordingSaveFailureCount = 0
    var recordingDiscardCount = 0
    var recordingDraftFailureCount = 0
    var recordingDraftClearFailureCount = 0
    var recordingLastUiAction: String? = null
    var recordingLastEndReason: String? = null
    var recordingLastPointCount: Int? = null
    var recordingMaxPointCount: Int? = null
    var recordingLastDistanceMeters: Int? = null
    var recordingMaxDistanceMeters: Int? = null
    var recordingGpsDistanceMeters: Int? = null
    var recordingDisplayDistanceMeters: Int? = null
    var recordingPodSessionDistanceMeters: Int? = null
    var recordingPodIntegratedDistanceMeters: Int? = null
    var recordingSavedGpxWrittenPoints: Int? = null
    var recordingSavedGpxParsedPoints: Int? = null
    var recordingSavedGpxSummaryPoints: Int? = null
    var recordingSavedGpxSummaryDistanceMeters: Int? = null
    var recordingLastDurationMs: Long? = null
    var recordingMaxDurationMs: Long? = null
    var recordingLastPausedMs: Long? = null
    var recordingMaxPausedMs: Long? = null
    var recordingGpsActiveDurationMs: Long? = null
    var recordingExpectedPointCount: Int? = null
    var recordingAveragePointIntervalMs: Long? = null
    var recordingPointCaptureRatePercent: Int? = null
    var recordingGapCount: Int? = null
    var recordingGapEventCount = 0
    var recordingGapEndpointDistanceSampleCount = 0
    var recordingGapEndpointDistanceSumMeters = 0.0
    var recordingGapEndpointDistanceMaxMeters = 0f
    var recordingMaxGapMs: Long? = null
    var recordingLastPointAgeMs: Long? = null
    var recordingForcedAcceptCount: Int? = null
    var recordingGapRecoveryAcceptCount: Int? = null
    var recordingTrackSmoothingMode: String? = null
    var recordingTrackFilterVersion: Int? = null
    var recordingQualityHeldFixCount: Int? = null
    var recordingQualityRejectedFixCount: Int? = null
    var recordingQualityRelocationCount: Int? = null
    var recordingSmoothedPointCount: Int? = null
    var recordingSmoothedAdjustmentMeters: String? = null
    var recordingMaxSmoothedAdjustmentMeters: String? = null
    var recordingDistanceDiagnosticsScope: String? = null
    var recordingDistanceActivityMeters: String? = null
    var recordingDistanceWatchGpsRawGeometryMeters: String? = null
    var recordingDistanceContinuityCappedMeters: String? = null
    var recordingDistanceContinuityCapCount: Int? = null
    var recordingDistanceCanonicalGeometryMeters: String? = null
    var recordingDistanceActivityMinusCanonicalMeters: String? = null
    var recordingDistanceActivityVsCanonicalPercent: String? = null
    var recordingDistanceAcceptedPointCount: Int? = null
    var recordingDistanceSegmentCount: Int? = null
    var recordingDistanceSegmentBoundaryCount: Int? = null
    var recordingDistanceContinuityRecoverySegmentCount: Int? = null
    var recordingDistanceSmoothingMode: String? = null
    var recordingDistanceSmoothedAdjustmentMeters: String? = null
    var recordingDistanceSmoothedPointCount: Int? = null
    var recordingDistanceTrajectoryGapResetCount: Int? = null
    var recordingDistanceTrajectoryBarrierCount: Int? = null
    val recordingSmartTrack = RecordingSmartTrackInsightsAccumulator()
    val recordingPointDensity = RecordingPointDensityInsightsAccumulator()
    var recordingLastSkippedIntervalElapsedMs: Long? = null
    var recordingMaxSkippedIntervalElapsedMs: Long? = null
    var recordingLastLiveProvider: String? = null
    var recordingLastLiveAccuracyMeters: Int? = null
    var recordingSkippedIntervalCount: Int? = null
    var recordingSkippedPausedCount: Int? = null
    var recordingSkippedUnusableCount: Int? = null
    var recordingElevationSource: String? = null
    var recordingDemHitCount: Int? = null
    var recordingDemMissCount: Int? = null
    var recordingGpsElevationUsedCount: Int? = null
    var recordingAccuracySampleCount: Int? = null
    var recordingAccuracyAvgMeters: Int? = null
    var recordingAccuracyMinMeters: Int? = null
    var recordingAccuracyMaxMeters: Int? = null
    var recordingElevationGainMeters: Int? = null
    var recordingElevationLossMeters: Int? = null
    var recordingLiveHeartRateBpm: Int? = null
    var recordingAverageHeartRateBpm: Int? = null
    var recordingLiveStepCount: Int? = null
    var recordingLiveCadenceSpm: Int? = null
    var recordingLiveExternalSpeedMps: String? = null
    var recordingLiveExternalRawDistanceUnits: Long? = null
    var recordingLiveExternalDistanceMeters: Int? = null
    var recordingLiveExternalSessionDistanceMeters: Int? = null
    var recordingLiveExternalIntegratedDistanceMeters: Int? = null
    var recordingLivePressureHpa: Int? = null
    var recordingHeartRateAgeMs: Long? = null
    var recordingStepCountAgeMs: Long? = null
    var recordingCadenceAgeMs: Long? = null
    var recordingExternalSpeedAgeMs: Long? = null
    var recordingExternalDistanceAgeMs: Long? = null
    var recordingPressureAgeMs: Long? = null
    var recordingHeartRateSensorEventCount: Int? = null
    var recordingStepSensorEventCount: Int? = null
    var recordingCadenceSensorEventCount: Int? = null
    var recordingPressureSensorEventCount: Int? = null
    var recordingSensorRegisterCount = 0
    var recordingSensorRequested: String? = null
    var recordingSensorRegistered: String? = null
    var recordingSensorAvailable: String? = null
    var recordingBodySensorsGranted: Boolean? = null
    var recordingActivityRecognitionGranted: Boolean? = null
    var externalSensorScanStartCount = 0
    var externalSensorScanStopCount = 0
    var externalSensorScanFailedCount = 0
    var externalSensorLastScanDeviceCount: Int? = null
    var externalSensorLastScanSummary: String? = null
    var externalSensorLastScanFailureReason: String? = null
    var externalHeartRateBridgeStartCount = 0
    var externalHeartRateBridgeStopCount = 0
    var externalHeartRateConnectRequestedCount = 0
    var externalHeartRateConnectSkippedCount = 0
    var externalHeartRateLastConnectSkippedReason: String? = null
    var externalHeartRateConnectedCount = 0
    var externalHeartRateDisconnectedCount = 0
    var externalHeartRateReconnectScheduledCount = 0
    var externalHeartRateReconnectAttemptCount = 0
    var externalHeartRateNotifyRequestedCount = 0
    var externalHeartRateNotifyFailedCount = 0
    var externalHeartRateServiceFailureCount = 0
    var externalHeartRateMeasurementMissingCount = 0
    var externalHeartRateSampleCount = 0
    var externalHeartRateLastBpm: Int? = null
    var externalHeartRateMinBpm: Int? = null
    var externalHeartRateMaxBpm: Int? = null
    var externalHeartRateLastSampleAtMs: Long? = null
    var externalRunPodBridgeStartCount = 0
    var externalRunPodBridgeStopCount = 0
    var externalRunPodConnectRequestedCount = 0
    var externalRunPodConnectSkippedCount = 0
    var externalRunPodLastConnectSkippedReason: String? = null
    var externalRunPodConnectedCount = 0
    var externalRunPodDisconnectedCount = 0
    var externalRunPodNotifyRequestedCount = 0
    var externalRunPodNotifyFailedCount = 0
    var externalRunPodServiceFailureCount = 0
    var externalRunPodMeasurementMissingCount = 0
    var externalRunPodSampleCount = 0
    var externalRunPodLastCadenceSpm: Int? = null
    var externalRunPodLastPowerWatts: Int? = null
    var externalRunPodLastBatteryPercent: Int? = null
    var externalRunPodLastSpeedMps: String? = null
    var externalRunPodLastRawDistanceUnits: Long? = null
    var externalRunPodLastDistanceMeters: Int? = null
    var externalRunPodLastSampleAtMs: Long? = null
    var recordingCalorieModel: String? = null
    var recordingCaloriesGrossKcal: Int? = null
    var recordingCaloriesActiveKcal: Int? = null
    var recordingCaloriesRestingKcal: Int? = null
    var recordingPandolfBaseGrossKcal: Int? = null
    var recordingPandolfBaseActiveKcal: Int? = null
    var recordingPandolfBaseRestingKcal: Int? = null
    var recordingCalorieCompareModel: String? = null
    var recordingLcdaGrossKcal: Int? = null
    var recordingLcdaActiveKcal: Int? = null
    var recordingLcdaRestingKcal: Int? = null
    var recordingLastSavedByteSize: Int? = null
    var locationServiceStartFailureCount = 0
    var locationServiceStartFallbackFailureCount = 0
    var locationStartForegroundFailureCount = 0
    var thermalStatusEventCount = 0
    var thermalMaxStatus: Int? = null
    var thermalLastStatusLabel: String? = null
    var screenActive = false
    var pendingScreenPauseTrackingDisable = false
    var lastScreenFixAtMs: Long? = null
    val modeSamples = mutableListOf<ModeSample>()
    val backendSamples = mutableListOf<BackendSample>()
    val requestStopSamples = mutableListOf<Long>()

    lines.forEach { line ->
        recordingSmartTrack.observe(line)
        recordingPointDensity.observe(line)
        val lineEpochMs = parseTelemetryLineEpochMs(line)
        val requestMode = parseRequestMode(line)
        if (requestMode != null) {
            requestAppliedCount += 1
            when (requestMode) {
                LocationRequestMode.BURST -> requestModeBurstCount += 1
                LocationRequestMode.STATIONARY_BOUND -> requestModeStationaryBoundCount += 1
                LocationRequestMode.STATIONARY_BACKGROUND -> requestModeStationaryBackgroundCount += 1
                LocationRequestMode.OTHERWISE -> requestModeOtherwiseCount += 1
            }
            lastObservedBound = parseBooleanToken(line, "bound=") ?: lastObservedBound
            lastObservedTrackingEnabled = parseBooleanToken(line, "trackingEnabled=")
                ?: lastObservedTrackingEnabled
            lastObservedKeepOpen = parseBooleanToken(line, "keepOpen=") ?: lastObservedKeepOpen
            val backendMode = parseBackendMode(extractTokenValue(line, "backend="))
            when (backendMode) {
                RequestBackendMode.AUTO_FUSED -> requestBackendAutoFusedCount += 1
                RequestBackendMode.PASSIVE_EXTERNAL -> requestBackendPassiveExternalCount += 1
                RequestBackendMode.WATCH_GPS -> requestBackendWatchGpsCount += 1
                null -> Unit
            }

            lineEpochMs?.let { ts ->
                modeSamples += ModeSample(atEpochMs = ts, mode = requestMode)
                if (backendMode != null) {
                    backendSamples += BackendSample(atEpochMs = ts, backend = backendMode)
                }
            }
        }
        if (isRequestStopLine(line)) {
            lineEpochMs?.let { requestStopSamples += it }
            lastObservedBound = parseBooleanToken(line, "bound=") ?: lastObservedBound
            lastObservedTrackingEnabled =
                parseBooleanToken(line, "trackingEnabled=")
                    ?: parseLegacyTrackingEnabled(line)
                    ?: lastObservedTrackingEnabled
            lastObservedKeepOpen = parseBooleanToken(line, "keepOpen=") ?: lastObservedKeepOpen
        }

        if ("locationBatch:" in line) {
            batchEventCount += 1
            val rawCandidates = parseIntToken(line, "raw=") ?: 0
            val normalizedCandidates = parseIntToken(line, "normalized=") ?: 0
            val acceptedCandidates = parseIntToken(line, "accepted=") ?: 0
            val fallback = parseBooleanToken(line, "fallback=") ?: false
            val duplicateCandidatesDropped = parseIntToken(line, "duplicatesDropped=") ?: 0
            if (fallback) {
                batchFallbackCount += 1
            }
            when (extractTokenValue(line, "origin=")) {
                "auto_fused" -> batchOriginAutoFusedCount += 1
                "passive_external" -> batchOriginPassiveExternalCount += 1
                "watch_gps" -> batchOriginWatchGpsCount += 1
            }
            batchDuplicateCandidatesDroppedTotal += duplicateCandidatesDropped
            batchRawCandidatesTotal += rawCandidates
            batchNormalizedCandidatesTotal += normalizedCandidates
            batchAcceptedCandidatesTotal += acceptedCandidates
            batchRawCandidatesMax = maxOf(batchRawCandidatesMax, rawCandidates)
            batchNormalizedCandidatesMax = maxOf(batchNormalizedCandidatesMax, normalizedCandidates)
        }

        if ("fixAccepted: source=" in line) {
            availabilityInferredFromFixCount += 1
            when (extractTokenValue(line, "source=")) {
                "callback" -> callbackAcceptedFixCount += 1
                "immediate" -> immediateAcceptedFixCount += 1
            }
            when (extractTokenValue(line, "origin=")) {
                "auto_fused" -> acceptedFixOriginAutoFusedCount += 1
                "passive_external" -> acceptedFixOriginPassiveExternalCount += 1
                "watch_gps" -> acceptedFixOriginWatchGpsCount += 1
            }
            when (extractTokenValue(line, "provider=")?.lowercase()) {
                "gps" -> fixProviderGpsCount += 1
                "fused" -> fixProviderFusedCount += 1
            }
            val acceptedGapMs = parseLongToken(line, "gapMs=")
            if (acceptedGapMs != null) {
                when (extractTokenValue(line, "screenState=")) {
                    "INTERACTIVE" -> {
                        interactiveFixGapSampleCount += 1
                        interactiveFixGapSumMs += acceptedGapMs
                        if (acceptedGapMs > interactiveFixGapMaxMs) interactiveFixGapMaxMs = acceptedGapMs
                    }
                    "SCREEN_OFF",
                    "AMBIENT",
                    -> {
                        nonInteractiveFixGapSampleCount += 1
                        nonInteractiveFixGapSumMs += acceptedGapMs
                        if (acceptedGapMs > nonInteractiveFixGapMaxMs) {
                            nonInteractiveFixGapMaxMs = acceptedGapMs
                        }
                    }
                    else -> {
                        unknownScreenFixGapSampleCount += 1
                        unknownScreenFixGapSumMs += acceptedGapMs
                        if (acceptedGapMs > unknownScreenFixGapMaxMs) {
                            unknownScreenFixGapMaxMs = acceptedGapMs
                        }
                    }
                }
                parseLongToken(line, "expectedIntervalMs=")?.takeIf { it > 0L }?.let { expectedIntervalMs ->
                    val delayedThresholdMs = maxOf(expectedIntervalMs * 2L, expectedIntervalMs + 2_000L)
                    if (acceptedGapMs > delayedThresholdMs) {
                        delayedFixGapCount += 1
                    }
                }
            }
            if (screenActive && lineEpochMs != null) {
                lastScreenFixAtMs?.let { previousFixAtMs ->
                    val gapMs = (lineEpochMs - previousFixAtMs).coerceAtLeast(0L)
                    screenOnFixGapSampleCount += 1
                    screenOnFixGapSumMs += gapMs
                    if (gapMs > screenOnFixGapMaxMs) {
                        screenOnFixGapMaxMs = gapMs
                    }
                }
                lastScreenFixAtMs = lineEpochMs
            }
        }

        if ("gpsSignal: sample" in line) {
            if (extractTokenValue(line, "sourceMode=") == "passive_external") {
                passiveExternalSignalSampleCount += 1
                val ageMs = parseLongToken(line, "ageMs=")
                val maxAgeMs = parseLongToken(line, "maxAgeMs=")
                val accuracyM = parseFloatToken(line, "accuracyM=")
                val provider = extractTokenValue(line, "provider=")?.takeIf { it != "unknown" }
                val fresh = parseBooleanToken(line, "fresh=")
                val accepted = parseBooleanToken(line, "accepted=")

                when (fresh) {
                    true -> passiveExternalFreshSampleCount += 1
                    false -> passiveExternalStaleSampleCount += 1
                    null -> Unit
                }
                when (accepted) {
                    true -> passiveExternalAcceptedSampleCount += 1
                    false -> passiveExternalRejectedSampleCount += 1
                    null -> Unit
                }
                ageMs?.let { age ->
                    passiveExternalLastAgeMs = age
                    passiveExternalMinAgeMs = minOf(passiveExternalMinAgeMs ?: age, age)
                    passiveExternalMaxAgeMs = maxOf(passiveExternalMaxAgeMs ?: age, age)
                }
                passiveExternalLastMaxAgeMs = maxAgeMs ?: passiveExternalLastMaxAgeMs
                passiveExternalLastAccuracyM = accuracyM ?: passiveExternalLastAccuracyM
                passiveExternalLastProvider = provider ?: passiveExternalLastProvider
            }
            when (extractTokenValue(line, "watchGpsDegraded=")) {
                "true" -> {
                    watchGpsDegradedSampleCount += 1
                    watchGpsDegradedLastObserved = true
                }
                "false" -> watchGpsDegradedLastObserved = false
            }
        }

        if ("[TurnByTurn]" in line) {
            when (extractTokenValue(line, "haptic=")) {
                "turn" -> turnByTurnTurnHapticCount += 1
                "off_route" -> turnByTurnOffRouteHapticCount += 1
            }
            when (extractTokenValue(line, "turnAlert=")) {
                "fired" -> turnByTurnTurnAlertFiredCount += 1
                "filtered" -> turnByTurnTurnAlertFilteredCount += 1
                "off_route" -> turnByTurnTurnAlertOffRouteCount += 1
                "missed_window" -> turnByTurnTurnAlertMissedWindowCount += 1
            }
            if (" active=" in line || line.contains("[TurnByTurn] active=")) {
                turnByTurnSampleCount += 1
                if (parseBooleanToken(line, "active=") == true) {
                    turnByTurnActiveSampleCount += 1
                }
                if (parseBooleanToken(line, "paused=") == true) {
                    turnByTurnPausedSampleCount += 1
                }
                if (parseBooleanToken(line, "offRoute=") == true) {
                    turnByTurnOffRouteSampleCount += 1
                }
                if (parseBooleanToken(line, "guideBackActive=") == true) {
                    turnByTurnGuideBackActiveSampleCount += 1
                }
                if (parseBooleanToken(line, "guideBackPrompt=") == true) {
                    turnByTurnGuideBackPromptSampleCount += 1
                }
                when (extractTokenValue(line, "startDecision=")) {
                    "START_HERE" -> turnByTurnStartHereDecisionCount += 1
                    "REVERSE_ROUTE" -> turnByTurnReverseDecisionCount += 1
                }
                when (extractTokenValue(line, "nextSource=")) {
                    "GPX_GEOMETRY" -> turnByTurnGeometryInstructionSampleCount += 1
                    "BROUTER_HINT" -> turnByTurnBrouterHintInstructionSampleCount += 1
                }
                parseFloatToken(line, "distToRouteM=")?.roundToInt()?.let { distance ->
                    turnByTurnMaxDistanceToRouteMeters =
                        maxOf(turnByTurnMaxDistanceToRouteMeters ?: distance, distance)
                }
            }
        }

        if ("[TraceRecording]" in line) {
            when (extractTokenValue(line, "event=")) {
                "start" -> recordingStartCount += 1
                "recovered" -> recordingRecoveredCount += 1
                "pause" -> recordingPauseCount += 1
                "resume" -> recordingResumeCount += 1
                "point" -> recordingPointSampleCount += 1
                "gap" -> {
                    recordingGapEventCount += 1
                    parseFloatToken(line, "gapEndpointDistanceM=")?.takeIf { it >= 0f }?.let { distance ->
                        recordingGapEndpointDistanceSampleCount += 1
                        recordingGapEndpointDistanceSumMeters += distance
                        recordingGapEndpointDistanceMaxMeters =
                            maxOf(recordingGapEndpointDistanceMaxMeters, distance)
                    }
                }
                "gap_recovery_accept" -> {
                    parseIntToken(line, "gapRecoveryAcceptCount=")?.let { count ->
                        recordingGapRecoveryAcceptCount = maxOf(recordingGapRecoveryAcceptCount ?: count, count)
                    }
                }
                "save_start" -> recordingSaveStartCount += 1
                "save_success" -> recordingSaveSuccessCount += 1
                "save_failure" -> recordingSaveFailureCount += 1
                "discard" -> recordingDiscardCount += 1
                "draft_failure" -> recordingDraftFailureCount += 1
                "draft_clear_failure" -> recordingDraftClearFailureCount += 1
            }
            if (extractTokenValue(line, "event=") == "saved_gpx_verified") {
                parseIntToken(line, "writtenPoints=")?.takeIf { it >= 0 }?.let {
                    recordingSavedGpxWrittenPoints = it
                }
                parseIntToken(line, "parsedPoints=")?.takeIf { it >= 0 }?.let {
                    recordingSavedGpxParsedPoints = it
                }
                parseIntToken(line, "summaryPoints=")?.takeIf { it >= 0 }?.let {
                    recordingSavedGpxSummaryPoints = it
                }
                parseIntToken(line, "summaryDistanceMeters=")?.takeIf { it >= 0 }?.let {
                    recordingSavedGpxSummaryDistanceMeters = it
                }
            }
            if (extractTokenValue(line, "event=") == "distance_comparison") {
                extractTokenValue(line, "diagnosticsScope=")?.let {
                    recordingDistanceDiagnosticsScope = it
                }
                extractTokenValue(line, "activityDistanceMeters=")?.let {
                    recordingDistanceActivityMeters = it
                }
                extractTokenValue(line, "watchGpsRawGeometryMeters=")?.let {
                    recordingDistanceWatchGpsRawGeometryMeters = it
                }
                extractTokenValue(line, "continuityCappedMeters=")?.let {
                    recordingDistanceContinuityCappedMeters = it
                }
                parseIntToken(line, "continuityCapCount=")?.let {
                    recordingDistanceContinuityCapCount = it
                }
                extractTokenValue(line, "canonicalGeometryMeters=")?.let {
                    recordingDistanceCanonicalGeometryMeters = it
                }
                extractTokenValue(line, "activityMinusCanonicalMeters=")?.let {
                    recordingDistanceActivityMinusCanonicalMeters = it
                }
                extractTokenValue(line, "activityVsCanonicalPercent=")?.let {
                    recordingDistanceActivityVsCanonicalPercent = it
                }
                parseIntToken(line, "acceptedPointCount=")?.let {
                    recordingDistanceAcceptedPointCount = it
                }
                parseIntToken(line, "segmentCount=")?.let {
                    recordingDistanceSegmentCount = it
                }
                parseIntToken(line, "segmentBoundaryCount=")?.let {
                    recordingDistanceSegmentBoundaryCount = it
                }
                parseIntToken(line, "continuityRecoverySegmentCount=")?.let {
                    recordingDistanceContinuityRecoverySegmentCount = it
                }
                extractTokenValue(line, "trackSmoothingMode=")?.let {
                    recordingDistanceSmoothingMode = it
                }
                extractTokenValue(line, "smoothedAdjustmentMeters=")?.let {
                    recordingDistanceSmoothedAdjustmentMeters = it
                }
                parseIntToken(line, "smoothedPointCount=")?.let {
                    recordingDistanceSmoothedPointCount = it
                }
                parseIntToken(line, "trajectoryGapResetCount=")?.let {
                    recordingDistanceTrajectoryGapResetCount = it
                }
                parseIntToken(line, "trajectoryBarrierCount=")?.let {
                    recordingDistanceTrajectoryBarrierCount = it
                }
            }
            extractTokenValue(line, "lastUiAction=")?.takeIf { it.isNotBlank() && it != "na" }?.let {
                recordingLastUiAction = it
            }
            extractTokenValue(line, "endReason=")?.takeIf { it.isNotBlank() && it != "na" }?.let {
                recordingLastEndReason = it
            }
            parseIntToken(line, "points=")?.let { points ->
                recordingLastPointCount = points
                recordingMaxPointCount = maxOf(recordingMaxPointCount ?: points, points)
            }
            parseIntToken(line, "distanceMeters=")?.let { distance ->
                recordingLastDistanceMeters = distance
                recordingMaxDistanceMeters = maxOf(recordingMaxDistanceMeters ?: distance, distance)
            }
            parseIntToken(line, "gpsDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingGpsDistanceMeters = it
            }
            parseIntToken(line, "displayDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingDisplayDistanceMeters = it
            }
            parseIntToken(line, "podSessionDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingPodSessionDistanceMeters = it
            }
            parseIntToken(line, "podIntegratedDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingPodIntegratedDistanceMeters = it
            }
            parseLongToken(line, "durationMs=")?.let { duration ->
                recordingLastDurationMs = duration
                recordingMaxDurationMs = maxOf(recordingMaxDurationMs ?: duration, duration)
            }
            parseLongToken(line, "pausedMs=")?.let { paused ->
                recordingLastPausedMs = paused
                recordingMaxPausedMs = maxOf(recordingMaxPausedMs ?: paused, paused)
            }
            parseLongToken(line, "gpsActiveDurationMs=")?.let { duration ->
                recordingGpsActiveDurationMs = maxOf(recordingGpsActiveDurationMs ?: duration, duration)
            }
            (parseIntToken(line, "expectedStoredSampleCount=") ?: parseIntToken(line, "expectedPointCount="))?.let { count ->
                recordingExpectedPointCount = maxOf(recordingExpectedPointCount ?: count, count)
            }
            parseLongToken(line, "averagePointIntervalMs=")?.takeIf { it >= 0L }?.let { interval ->
                recordingAveragePointIntervalMs = interval
            }
            (parseIntToken(line, "storedSampleCaptureRatePercent=") ?: parseIntToken(line, "pointCaptureRatePercent="))
                ?.takeIf { it >= 0 }
                ?.let { rate ->
                    recordingPointCaptureRatePercent = rate
                }
            parseIntToken(line, "recordingGapCount=")?.let { count ->
                recordingGapCount = maxOf(recordingGapCount ?: count, count)
            }
            parseLongToken(line, "recordingMaxGapMs=")?.let { gap ->
                recordingMaxGapMs = maxOf(recordingMaxGapMs ?: gap, gap)
            }
            parseLongToken(line, "lastPointAgeMs=")?.takeIf { it >= 0L }?.let { age ->
                recordingLastPointAgeMs = age
            }
            parseIntToken(line, "forcedAcceptCount=")?.let { count ->
                recordingForcedAcceptCount = maxOf(recordingForcedAcceptCount ?: count, count)
            }
            parseIntToken(line, "gapRecoveryAcceptCount=")?.let { count ->
                recordingGapRecoveryAcceptCount = maxOf(recordingGapRecoveryAcceptCount ?: count, count)
            }
            extractTokenValue(line, "trackSmoothingMode=")?.takeIf { it.isNotBlank() }?.let {
                recordingTrackSmoothingMode = it
            }
            parseIntToken(line, "trackFilterVersion=")?.takeIf { it > 0 }?.let {
                recordingTrackFilterVersion = it
            }
            (
                parseIntToken(line, "qualityHeldFixCount=")
                    ?: parseIntToken(line, "qualityHeld=")
                    ?: parseIntToken(line, "held=")
            )?.let { count ->
                recordingQualityHeldFixCount = maxOf(recordingQualityHeldFixCount ?: count, count)
            }
            (
                parseIntToken(line, "qualityRejectedFixCount=")
                    ?: parseIntToken(line, "qualityRejected=")
                    ?: parseIntToken(line, "rejected=")
            )?.let { count ->
                recordingQualityRejectedFixCount = maxOf(recordingQualityRejectedFixCount ?: count, count)
            }
            (parseIntToken(line, "qualityRelocationCount=") ?: parseIntToken(line, "qualityRelocations="))
                ?.let { count ->
                    recordingQualityRelocationCount = maxOf(recordingQualityRelocationCount ?: count, count)
                }
            (parseIntToken(line, "smoothedPointCount=") ?: parseIntToken(line, "smoothedPoints="))
                ?.let { count ->
                    recordingSmoothedPointCount = maxOf(recordingSmoothedPointCount ?: count, count)
                }
            extractTokenValue(line, "smoothedAdjustmentMeters=")?.let {
                recordingSmoothedAdjustmentMeters = it
            }
            extractTokenValue(line, "maxSmoothedAdjustmentMeters=")?.let {
                recordingMaxSmoothedAdjustmentMeters = it
            }
            parseLongToken(line, "lastSkippedIntervalElapsedMs=")?.takeIf { it >= 0L }?.let { elapsed ->
                recordingLastSkippedIntervalElapsedMs = elapsed
            }
            parseLongToken(line, "maxSkippedIntervalElapsedMs=")?.takeIf { it >= 0L }?.let { elapsed ->
                recordingMaxSkippedIntervalElapsedMs = maxOf(recordingMaxSkippedIntervalElapsedMs ?: elapsed, elapsed)
            }
            extractTokenValue(line, "lastLiveProvider=")?.takeIf { it.isNotBlank() && it != "na" }?.let {
                recordingLastLiveProvider = it
            }
            parseIntToken(line, "lastLiveAccuracyMeters=")?.takeIf { it >= 0 }?.let {
                recordingLastLiveAccuracyMeters = it
            }
            parseIntToken(line, "skippedInterval=")?.let { skipped ->
                recordingSkippedIntervalCount = maxOf(recordingSkippedIntervalCount ?: skipped, skipped)
            }
            parseIntToken(line, "skippedPaused=")?.let { skipped ->
                recordingSkippedPausedCount = maxOf(recordingSkippedPausedCount ?: skipped, skipped)
            }
            parseIntToken(line, "skippedUnusable=")?.let { skipped ->
                recordingSkippedUnusableCount = maxOf(recordingSkippedUnusableCount ?: skipped, skipped)
            }
            extractTokenValue(line, "elevationSource=")?.takeIf { it.isNotBlank() }?.let {
                recordingElevationSource = it
            }
            parseIntToken(line, "demHits=")?.let { hits ->
                recordingDemHitCount = maxOf(recordingDemHitCount ?: hits, hits)
            }
            parseIntToken(line, "demMisses=")?.let { misses ->
                recordingDemMissCount = maxOf(recordingDemMissCount ?: misses, misses)
            }
            parseIntToken(line, "gpsElevationUsed=")?.let { count ->
                recordingGpsElevationUsedCount = maxOf(recordingGpsElevationUsedCount ?: count, count)
            }
            parseIntToken(line, "accuracySamples=")?.let { recordingAccuracySampleCount = it }
            parseIntToken(line, "accuracyAvgMeters=")?.takeIf { it >= 0 }?.let {
                recordingAccuracyAvgMeters = it
            }
            parseIntToken(line, "accuracyMinMeters=")?.takeIf { it >= 0 }?.let {
                recordingAccuracyMinMeters = it
            }
            parseIntToken(line, "accuracyMaxMeters=")?.takeIf { it >= 0 }?.let {
                recordingAccuracyMaxMeters = it
            }
            parseIntToken(line, "elevationGainMeters=")?.let { recordingElevationGainMeters = it }
            parseIntToken(line, "elevationLossMeters=")?.let { recordingElevationLossMeters = it }
            parseIntToken(line, "liveHeartRateBpm=")?.takeIf { it >= 0 }?.let {
                recordingLiveHeartRateBpm = it
            }
            parseIntToken(line, "averageHeartRateBpm=")?.takeIf { it >= 0 }?.let {
                recordingAverageHeartRateBpm = it
            }
            parseIntToken(line, "liveStepCount=")?.takeIf { it >= 0 }?.let {
                recordingLiveStepCount = it
            }
            parseIntToken(line, "liveCadenceSpm=")?.takeIf { it >= 0 }?.let {
                recordingLiveCadenceSpm = it
            }
            extractTokenValue(line, "liveExternalSpeedMps=")
                ?.takeIf { value ->
                    value.isNotBlank() && value != "-1.0" && value != "-1"
                }?.let {
                    recordingLiveExternalSpeedMps = it
                }
            parseLongToken(line, "liveExternalRawDistanceUnits=")?.takeIf { it >= 0 }?.let {
                recordingLiveExternalRawDistanceUnits = it
            }
            parseIntToken(line, "liveExternalDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingLiveExternalDistanceMeters = it
            }
            parseIntToken(line, "liveExternalSessionDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingLiveExternalSessionDistanceMeters = it
            }
            parseIntToken(line, "liveExternalIntegratedDistanceMeters=")?.takeIf { it >= 0 }?.let {
                recordingLiveExternalIntegratedDistanceMeters = it
            }
            parseIntToken(line, "livePressureHpa=")?.takeIf { it >= 0 }?.let {
                recordingLivePressureHpa = it
            }
            parseLongToken(line, "heartRateAgeMs=")?.takeIf { it >= 0L }?.let {
                recordingHeartRateAgeMs = it
            }
            parseLongToken(line, "stepCountAgeMs=")?.takeIf { it >= 0L }?.let {
                recordingStepCountAgeMs = it
            }
            parseLongToken(line, "cadenceAgeMs=")?.takeIf { it >= 0L }?.let {
                recordingCadenceAgeMs = it
            }
            parseLongToken(line, "externalSpeedAgeMs=")?.takeIf { it >= 0L }?.let {
                recordingExternalSpeedAgeMs = it
            }
            parseLongToken(line, "externalDistanceAgeMs=")?.takeIf { it >= 0L }?.let {
                recordingExternalDistanceAgeMs = it
            }
            parseLongToken(line, "pressureAgeMs=")?.takeIf { it >= 0L }?.let {
                recordingPressureAgeMs = it
            }
            parseIntToken(line, "heartRateSensorEvents=")?.let {
                recordingHeartRateSensorEventCount = maxOf(recordingHeartRateSensorEventCount ?: it, it)
            }
            parseIntToken(line, "stepSensorEvents=")?.let {
                recordingStepSensorEventCount = maxOf(recordingStepSensorEventCount ?: it, it)
            }
            parseIntToken(line, "cadenceSensorEvents=")?.let {
                recordingCadenceSensorEventCount = maxOf(recordingCadenceSensorEventCount ?: it, it)
            }
            parseIntToken(line, "pressureSensorEvents=")?.let {
                recordingPressureSensorEventCount = maxOf(recordingPressureSensorEventCount ?: it, it)
            }
            extractTokenValue(line, "calorieModel=")?.takeIf { it.isNotBlank() }?.let {
                recordingCalorieModel = it
            }
            parseIntToken(line, "caloriesGrossKcal=")?.let { recordingCaloriesGrossKcal = it }
            parseIntToken(line, "caloriesActiveKcal=")?.let { recordingCaloriesActiveKcal = it }
            parseIntToken(line, "caloriesRestingKcal=")?.let { recordingCaloriesRestingKcal = it }
            parseIntToken(line, "pandolfBaseGrossKcal=")?.let { recordingPandolfBaseGrossKcal = it }
            parseIntToken(line, "pandolfBaseActiveKcal=")?.let { recordingPandolfBaseActiveKcal = it }
            parseIntToken(line, "pandolfBaseRestingKcal=")?.let { recordingPandolfBaseRestingKcal = it }
            extractTokenValue(line, "calorieCompareModel=")?.takeIf { it.isNotBlank() }?.let {
                recordingCalorieCompareModel = it
            }
            parseIntToken(line, "lcdaGrossKcal=")?.let { recordingLcdaGrossKcal = it }
            parseIntToken(line, "lcdaActiveKcal=")?.let { recordingLcdaActiveKcal = it }
            parseIntToken(line, "lcdaRestingKcal=")?.let { recordingLcdaRestingKcal = it }
            parseIntToken(line, "byteSize=")?.takeIf { it >= 0 }?.let {
                recordingLastSavedByteSize = it
            }
        }

        if ("[TraceRecordingSensors]" in line) {
            when (extractTokenValue(line, "event=")) {
                "register" -> recordingSensorRegisterCount += 1
            }
            extractTokenValue(line, "requested=")?.takeIf { it.isNotBlank() && it != "unknown" }?.let {
                recordingSensorRequested = it
            }
            extractTokenValue(line, "registered=")?.takeIf { it.isNotBlank() && it != "unknown" }?.let {
                recordingSensorRegistered = it
            }
            extractTokenValue(line, "available=")?.takeIf { it.isNotBlank() }?.let {
                recordingSensorAvailable = it
            }
            parseBooleanToken(line, "bodySensorsGranted=")?.let {
                recordingBodySensorsGranted = it
            }
            parseBooleanToken(line, "activityRecognitionGranted=")?.let {
                recordingActivityRecognitionGranted = it
            }
        }

        if ("[ExternalSensors]" in line) {
            when (extractTokenValue(line, "event=")) {
                "scan_started" -> externalSensorScanStartCount += 1
                "scan_summary" -> {
                    if (extractTokenValue(line, "outcome=") == "stopped") {
                        externalSensorScanStopCount += 1
                    }
                    externalSensorLastScanSummary =
                        line.substringAfter("event=scan_summary ", "").takeIf { it.isNotBlank() }
                }
                "scan_failed",
                "scan_start_failed",
                -> externalSensorScanFailedCount += 1
                "scan_unavailable" -> {
                    externalSensorScanFailedCount += 1
                    extractTokenValue(line, "reason=")?.takeIf { it.isNotBlank() }?.let {
                        externalSensorLastScanFailureReason = it
                    }
                }
            }
            parseIntToken(line, "devices=")?.takeIf { it >= 0 }?.let {
                externalSensorLastScanDeviceCount = it
            }
            extractTokenValue(line, "error=")?.takeIf { it.isNotBlank() }?.let {
                externalSensorLastScanFailureReason = it
            }
            parseIntToken(line, "code=")?.let {
                externalSensorLastScanFailureReason = "code_$it"
            }
        }

        if ("[ExternalHeartRate]" in line) {
            when (extractTokenValue(line, "event=")) {
                "bridge_start" -> externalHeartRateBridgeStartCount += 1
                "bridge_stop" -> externalHeartRateBridgeStopCount += 1
                "connect_requested" -> externalHeartRateConnectRequestedCount += 1
                "connect_skipped" -> {
                    externalHeartRateConnectSkippedCount += 1
                    extractTokenValue(line, "reason=")?.takeIf { it.isNotBlank() }?.let {
                        externalHeartRateLastConnectSkippedReason = it
                    }
                }
                "connected" -> externalHeartRateConnectedCount += 1
                "disconnected" -> externalHeartRateDisconnectedCount += 1
                "reconnect_scheduled" -> externalHeartRateReconnectScheduledCount += 1
                "reconnect_attempt" -> externalHeartRateReconnectAttemptCount += 1
                "notify_requested" -> externalHeartRateNotifyRequestedCount += 1
                "notify_failed" -> externalHeartRateNotifyFailedCount += 1
                "services_failed" -> externalHeartRateServiceFailureCount += 1
                "measurement_missing" -> externalHeartRateMeasurementMissingCount += 1
                "sample" -> {
                    externalHeartRateSampleCount =
                        parseIntToken(line, "count=")
                            ?.let { maxOf(externalHeartRateSampleCount, it) }
                            ?: (externalHeartRateSampleCount + 1)
                    parseIntToken(line, "bpm=")?.takeIf { it > 0 }?.let { bpm ->
                        externalHeartRateLastBpm = bpm
                        externalHeartRateMinBpm = minOf(externalHeartRateMinBpm ?: bpm, bpm)
                        externalHeartRateMaxBpm = maxOf(externalHeartRateMaxBpm ?: bpm, bpm)
                    }
                    lineEpochMs?.let { externalHeartRateLastSampleAtMs = it }
                }
            }
        }

        if ("[ExternalRunPod]" in line) {
            when (extractTokenValue(line, "event=")) {
                "bridge_start" -> externalRunPodBridgeStartCount += 1
                "bridge_stop" -> externalRunPodBridgeStopCount += 1
                "connect_requested" -> externalRunPodConnectRequestedCount += 1
                "connect_skipped" -> {
                    externalRunPodConnectSkippedCount += 1
                    extractTokenValue(line, "reason=")?.takeIf { it.isNotBlank() }?.let {
                        externalRunPodLastConnectSkippedReason = it
                    }
                }
                "connected" -> externalRunPodConnectedCount += 1
                "disconnected" -> externalRunPodDisconnectedCount += 1
                "notify_requested" -> externalRunPodNotifyRequestedCount += 1
                "notify_failed" -> externalRunPodNotifyFailedCount += 1
                "services_failed" -> externalRunPodServiceFailureCount += 1
                "measurement_missing" -> externalRunPodMeasurementMissingCount += 1
                "sample" -> {
                    externalRunPodSampleCount =
                        parseIntToken(line, "count=")
                            ?.let { maxOf(externalRunPodSampleCount, it) }
                            ?: (externalRunPodSampleCount + 1)
                    parseIntToken(line, "cadenceSpm=")?.takeIf { it > 0 }?.let {
                        externalRunPodLastCadenceSpm = it
                    }
                    extractTokenValue(line, "speedMps=")?.takeIf { it.isNotBlank() && it != "na" }?.let {
                        externalRunPodLastSpeedMps = it
                    }
                    parseLongToken(line, "rawDistanceUnits=")?.takeIf { it >= 0 }?.let {
                        externalRunPodLastRawDistanceUnits = it
                    }
                    parseFloatToken(line, "distanceMeters=")?.takeIf { it >= 0f }?.let {
                        externalRunPodLastDistanceMeters = it.roundToInt()
                    }
                    lineEpochMs?.let { externalRunPodLastSampleAtMs = it }
                }
                "power_sample" -> {
                    parseIntToken(line, "powerWatts=")?.takeIf { it >= 0 }?.let {
                        externalRunPodLastPowerWatts = it
                    }
                    lineEpochMs?.let { externalRunPodLastSampleAtMs = it }
                }
                "battery" -> {
                    parseIntToken(line, "levelPercent=")?.takeIf { it in 0..100 }?.let {
                        externalRunPodLastBatteryPercent = it
                    }
                }
            }
        }

        if ("serviceStartFailed" in line) {
            locationServiceStartFailureCount += 1
        }
        if ("serviceStartFallbackFailed" in line) {
            locationServiceStartFallbackFailureCount += 1
        }
        if ("startForegroundFailed" in line) {
            locationStartForegroundFailureCount += 1
        }
        if ("[ThermalTelemetry]" in line) {
            thermalStatusEventCount += 1
            parseIntToken(line, "status=")?.let { status ->
                thermalMaxStatus = maxOf(thermalMaxStatus ?: status, status)
            }
            extractTokenValue(line, "label=")?.takeIf { it.isNotBlank() }?.let { label ->
                thermalLastStatusLabel = label
            }
        }

        when {
            "immediateRequest: burstStart" in line -> burstStartCount += 1
            "immediateRequest: burstEnd" in line -> burstEndCount += 1
            "locationAvailability: available=true" in line -> availabilityTrueCount += 1
            "locationAvailability: available=false" in line -> availabilityFalseCount += 1
            "tracking: enabled=true" in line -> {
                trackingEnabledTrueCount += 1
                pendingScreenPauseTrackingDisable = false
            }
            "tracking: enabled=false" in line -> {
                trackingEnabledFalseCount += 1
                if (pendingScreenPauseTrackingDisable) {
                    trackingDisabledByScreenPauseCount += 1
                    pendingScreenPauseTrackingDisable = false
                }
            }
            "sourceFailover: auto_fused->watch_gps reason=accuracy_plateau" in line -> {
                failoverAutoToWatchAccuracyCount += 1
            }
            "sourceFailover: auto_fused->watch_gps reason=no_fix_gap" in line -> {
                failoverAutoToWatchNoFixCount += 1
            }
            "sourceFailover: watch_gps->auto_fused" in line -> {
                failoverWatchToAutoCount += 1
            }
            "sourceFailover: cleared reason=tracking_disabled" in line -> {
                failoverClearedTrackingDisabledCount += 1
            }
            "sourceFailover: cleared reason=" in line -> {
                failoverClearedOtherCount += 1
            }
            "[ScreenTelemetry] event=activity_resume" in line -> {
                screenResumeCount += 1
                screenActive = true
                pendingScreenPauseTrackingDisable = false
                lastScreenFixAtMs = null
            }
            "[ScreenTelemetry] event=activity_pause" in line -> {
                screenPauseCount += 1
                screenActive = false
                pendingScreenPauseTrackingDisable = true
                lastScreenFixAtMs = null
            }
            "[ScreenTelemetry] event=ambient_enter" in line -> ambientEnterCount += 1
            "[ScreenTelemetry] event=ambient_exit" in line -> ambientExitCount += 1
            "startup_bogus_sample ignored" in line -> startupBogusSampleIgnoredCount += 1
            "staleFix: dropped" in line -> staleFixDropCount += 1
            "sourceMismatch: dropped" in line -> sourceMismatchDropCount += 1
            "immediateRequest: skipGuard" in line -> immediateRequestGuardSkipCount += 1
            "immediateRequest: deferWakeBurst" in line -> immediateRequestDeferredWakeBurstCount += 1
            "gpsSignal: sample" in line && "fresh=true" in line -> gpsFreshTrueCount += 1
            "gpsSignal: sample" in line && "fresh=false" in line -> gpsFreshFalseCount += 1
            "watchGpsDegraded: state=entered" in line -> {
                watchGpsDegradedEnteredCount += 1
                watchGpsDegradedLastObserved = true
            }
            "watchGpsDegraded: state=cleared" in line -> {
                watchGpsDegradedClearedCount += 1
                watchGpsDegradedLastObserved = false
            }
            "watchGpsSelfHeal: skipped" in line -> {
                watchGpsSelfHealSkippedCount += 1
                parseLongToken(line, "searchAgeMs=")?.let { searchAgeMs ->
                    watchGpsSelfHealMaxSearchAgeMs =
                        maxOf(watchGpsSelfHealMaxSearchAgeMs ?: searchAgeMs, searchAgeMs)
                }
            }
            "watchGpsSelfHeal: restarting" in line -> {
                watchGpsSelfHealRestartCount += 1
                parseLongToken(line, "searchAgeMs=")?.let { searchAgeMs ->
                    watchGpsSelfHealMaxSearchAgeMs =
                        maxOf(watchGpsSelfHealMaxSearchAgeMs ?: searchAgeMs, searchAgeMs)
                }
            }
        }
    }

    val modeDurations =
        accumulateModeDurations(
            samples = modeSamples,
            requestStopSamples = requestStopSamples,
            captureWindowEndEpochMs = captureWindowEndEpochMs,
        )
    val backendDurations =
        accumulateBackendDurations(
            samples = backendSamples,
            requestStopSamples = requestStopSamples,
            captureWindowEndEpochMs = captureWindowEndEpochMs,
        )
    val recordingObservedPointCount =
        maxOf(
            recordingPointSampleCount,
            recordingMaxPointCount ?: 0,
            recordingSavedGpxWrittenPoints ?: 0,
            recordingSavedGpxParsedPoints ?: 0,
            recordingSavedGpxSummaryPoints ?: 0,
        )

    return TelemetryInsights(
        burstStartCount = burstStartCount,
        burstEndCount = burstEndCount,
        availabilityTrueCount = availabilityTrueCount,
        availabilityFalseCount = availabilityFalseCount,
        availabilityInferredFromFixCount = availabilityInferredFromFixCount,
        screenResumeCount = screenResumeCount,
        screenPauseCount = screenPauseCount,
        ambientEnterCount = ambientEnterCount,
        ambientExitCount = ambientExitCount,
        trackingEnabledTrueCount = trackingEnabledTrueCount,
        trackingEnabledFalseCount = trackingEnabledFalseCount,
        trackingDisabledByScreenPauseCount = trackingDisabledByScreenPauseCount,
        requestAppliedCount = requestAppliedCount,
        requestModeBurstCount = requestModeBurstCount,
        requestModeStationaryBoundCount = requestModeStationaryBoundCount,
        requestModeStationaryBackgroundCount = requestModeStationaryBackgroundCount,
        requestModeOtherwiseCount = requestModeOtherwiseCount,
        requestModeBurstDurationMs = modeDurations.burstMs,
        requestModeStationaryBoundDurationMs = modeDurations.stationaryBoundMs,
        requestModeStationaryBackgroundDurationMs = modeDurations.stationaryBackgroundMs,
        requestModeOtherwiseDurationMs = modeDurations.otherwiseMs,
        requestModeDurationCoverageMs = modeDurations.coverageMs,
        lastObservedBound = lastObservedBound,
        lastObservedTrackingEnabled = lastObservedTrackingEnabled,
        lastObservedKeepOpen = lastObservedKeepOpen,
        startupBogusSampleIgnoredCount = startupBogusSampleIgnoredCount,
        staleFixDropCount = staleFixDropCount,
        sourceMismatchDropCount = sourceMismatchDropCount,
        immediateRequestGuardSkipCount = immediateRequestGuardSkipCount,
        immediateRequestDeferredWakeBurstCount = immediateRequestDeferredWakeBurstCount,
        gpsFreshTrueCount = gpsFreshTrueCount,
        gpsFreshFalseCount = gpsFreshFalseCount,
        passiveExternalSignalSampleCount = passiveExternalSignalSampleCount,
        passiveExternalFreshSampleCount = passiveExternalFreshSampleCount,
        passiveExternalStaleSampleCount = passiveExternalStaleSampleCount,
        passiveExternalAcceptedSampleCount = passiveExternalAcceptedSampleCount,
        passiveExternalRejectedSampleCount = passiveExternalRejectedSampleCount,
        passiveExternalLastAgeMs = passiveExternalLastAgeMs,
        passiveExternalMinAgeMs = passiveExternalMinAgeMs,
        passiveExternalMaxAgeMs = passiveExternalMaxAgeMs,
        passiveExternalLastMaxAgeMs = passiveExternalLastMaxAgeMs,
        passiveExternalLastAccuracyM = passiveExternalLastAccuracyM,
        passiveExternalLastProvider = passiveExternalLastProvider,
        watchGpsDegradedEnteredCount = watchGpsDegradedEnteredCount,
        watchGpsDegradedClearedCount = watchGpsDegradedClearedCount,
        watchGpsDegradedSampleCount = watchGpsDegradedSampleCount,
        watchGpsDegradedLastObserved = watchGpsDegradedLastObserved,
        batchEventCount = batchEventCount,
        batchOriginAutoFusedCount = batchOriginAutoFusedCount,
        batchOriginPassiveExternalCount = batchOriginPassiveExternalCount,
        batchOriginWatchGpsCount = batchOriginWatchGpsCount,
        batchFallbackCount = batchFallbackCount,
        batchDuplicateCandidatesDroppedTotal = batchDuplicateCandidatesDroppedTotal,
        batchRawCandidatesTotal = batchRawCandidatesTotal,
        batchNormalizedCandidatesTotal = batchNormalizedCandidatesTotal,
        batchAcceptedCandidatesTotal = batchAcceptedCandidatesTotal,
        batchRawCandidatesMax = batchRawCandidatesMax,
        batchNormalizedCandidatesMax = batchNormalizedCandidatesMax,
        callbackAcceptedFixCount = callbackAcceptedFixCount,
        immediateAcceptedFixCount = immediateAcceptedFixCount,
        acceptedFixOriginAutoFusedCount = acceptedFixOriginAutoFusedCount,
        acceptedFixOriginPassiveExternalCount = acceptedFixOriginPassiveExternalCount,
        acceptedFixOriginWatchGpsCount = acceptedFixOriginWatchGpsCount,
        requestBackendAutoFusedCount = requestBackendAutoFusedCount,
        requestBackendPassiveExternalCount = requestBackendPassiveExternalCount,
        requestBackendWatchGpsCount = requestBackendWatchGpsCount,
        requestBackendSwitchCount = backendDurations.switchCount,
        requestBackendAutoFusedDurationMs = backendDurations.autoFusedMs,
        requestBackendPassiveExternalDurationMs = backendDurations.passiveExternalMs,
        requestBackendWatchGpsDurationMs = backendDurations.watchGpsMs,
        requestBackendDurationCoverageMs = backendDurations.coverageMs,
        failoverAutoToWatchAccuracyCount = failoverAutoToWatchAccuracyCount,
        failoverAutoToWatchNoFixCount = failoverAutoToWatchNoFixCount,
        failoverWatchToAutoCount = failoverWatchToAutoCount,
        failoverClearedTrackingDisabledCount = failoverClearedTrackingDisabledCount,
        failoverClearedOtherCount = failoverClearedOtherCount,
        fixProviderGpsCount = fixProviderGpsCount,
        fixProviderFusedCount = fixProviderFusedCount,
        screenOnFixGapSampleCount = screenOnFixGapSampleCount,
        screenOnFixGapAvgMs =
            if (screenOnFixGapSampleCount > 0) {
                screenOnFixGapSumMs / screenOnFixGapSampleCount
            } else {
                null
            },
        screenOnFixGapMaxMs = screenOnFixGapMaxMs,
        turnByTurnSampleCount = turnByTurnSampleCount,
        turnByTurnActiveSampleCount = turnByTurnActiveSampleCount,
        turnByTurnPausedSampleCount = turnByTurnPausedSampleCount,
        turnByTurnOffRouteSampleCount = turnByTurnOffRouteSampleCount,
        turnByTurnGuideBackActiveSampleCount = turnByTurnGuideBackActiveSampleCount,
        turnByTurnGuideBackPromptSampleCount = turnByTurnGuideBackPromptSampleCount,
        turnByTurnStartHereDecisionCount = turnByTurnStartHereDecisionCount,
        turnByTurnReverseDecisionCount = turnByTurnReverseDecisionCount,
        turnByTurnGeometryInstructionSampleCount = turnByTurnGeometryInstructionSampleCount,
        turnByTurnBrouterHintInstructionSampleCount = turnByTurnBrouterHintInstructionSampleCount,
        turnByTurnTurnHapticCount = turnByTurnTurnHapticCount,
        turnByTurnOffRouteHapticCount = turnByTurnOffRouteHapticCount,
        turnByTurnMaxDistanceToRouteMeters = turnByTurnMaxDistanceToRouteMeters,
        recordingStartCount = recordingStartCount,
        recordingRecoveredCount = recordingRecoveredCount,
        recordingPauseCount = recordingPauseCount,
        recordingResumeCount = recordingResumeCount,
        recordingPointSampleCount = recordingObservedPointCount,
        recordingSaveStartCount = recordingSaveStartCount,
        recordingSaveSuccessCount = recordingSaveSuccessCount,
        recordingSaveFailureCount = recordingSaveFailureCount,
        recordingDiscardCount = recordingDiscardCount,
        recordingDraftFailureCount = recordingDraftFailureCount,
        recordingDraftClearFailureCount = recordingDraftClearFailureCount,
        recordingLastUiAction = recordingLastUiAction,
        recordingLastEndReason = recordingLastEndReason,
        recordingLastPointCount = recordingLastPointCount,
        recordingMaxPointCount = recordingMaxPointCount,
        recordingLastDistanceMeters = recordingLastDistanceMeters,
        recordingMaxDistanceMeters = recordingMaxDistanceMeters,
        recordingGpsDistanceMeters = recordingGpsDistanceMeters,
        recordingDisplayDistanceMeters = recordingDisplayDistanceMeters,
        recordingPodSessionDistanceMeters = recordingPodSessionDistanceMeters,
        recordingPodIntegratedDistanceMeters = recordingPodIntegratedDistanceMeters,
        recordingSavedGpxWrittenPoints = recordingSavedGpxWrittenPoints,
        recordingSavedGpxParsedPoints = recordingSavedGpxParsedPoints,
        recordingSavedGpxSummaryPoints = recordingSavedGpxSummaryPoints,
        recordingSavedGpxSummaryDistanceMeters = recordingSavedGpxSummaryDistanceMeters,
        recordingLastDurationMs = recordingLastDurationMs,
        recordingMaxDurationMs = recordingMaxDurationMs,
        recordingLastPausedMs = recordingLastPausedMs,
        recordingMaxPausedMs = recordingMaxPausedMs,
        recordingGpsActiveDurationMs = recordingGpsActiveDurationMs,
        recordingExpectedPointCount = recordingExpectedPointCount,
        recordingAveragePointIntervalMs = recordingAveragePointIntervalMs,
        recordingPointCaptureRatePercent = recordingPointCaptureRatePercent,
        recordingGapCount = recordingGapCount,
        recordingGapEventCount = recordingGapEventCount,
        recordingMaxGapMs = recordingMaxGapMs,
        recordingLastPointAgeMs = recordingLastPointAgeMs,
        recordingForcedAcceptCount = recordingForcedAcceptCount,
        recordingGapRecoveryAcceptCount = recordingGapRecoveryAcceptCount,
        recordingLastSkippedIntervalElapsedMs = recordingLastSkippedIntervalElapsedMs,
        recordingMaxSkippedIntervalElapsedMs = recordingMaxSkippedIntervalElapsedMs,
        recordingLastLiveProvider = recordingLastLiveProvider,
        recordingLastLiveAccuracyMeters = recordingLastLiveAccuracyMeters,
        recordingSkippedIntervalCount = recordingSkippedIntervalCount,
        recordingSkippedPausedCount = recordingSkippedPausedCount,
        recordingSkippedUnusableCount = recordingSkippedUnusableCount,
        recordingElevationSource = recordingElevationSource,
        recordingDemHitCount = recordingDemHitCount,
        recordingDemMissCount = recordingDemMissCount,
        recordingGpsElevationUsedCount = recordingGpsElevationUsedCount,
        recordingAccuracySampleCount = recordingAccuracySampleCount,
        recordingAccuracyAvgMeters = recordingAccuracyAvgMeters,
        recordingAccuracyMinMeters = recordingAccuracyMinMeters,
        recordingAccuracyMaxMeters = recordingAccuracyMaxMeters,
        recordingElevationGainMeters = recordingElevationGainMeters,
        recordingElevationLossMeters = recordingElevationLossMeters,
        recordingLiveHeartRateBpm = recordingLiveHeartRateBpm,
        recordingAverageHeartRateBpm = recordingAverageHeartRateBpm,
        recordingLiveStepCount = recordingLiveStepCount,
        recordingLiveCadenceSpm = recordingLiveCadenceSpm,
        recordingLiveExternalSpeedMps = recordingLiveExternalSpeedMps,
        recordingLiveExternalRawDistanceUnits = recordingLiveExternalRawDistanceUnits,
        recordingLiveExternalDistanceMeters = recordingLiveExternalDistanceMeters,
        recordingLiveExternalSessionDistanceMeters = recordingLiveExternalSessionDistanceMeters,
        recordingLiveExternalIntegratedDistanceMeters = recordingLiveExternalIntegratedDistanceMeters,
        recordingLivePressureHpa = recordingLivePressureHpa,
        recordingHeartRateAgeMs = recordingHeartRateAgeMs,
        recordingStepCountAgeMs = recordingStepCountAgeMs,
        recordingCadenceAgeMs = recordingCadenceAgeMs,
        recordingExternalSpeedAgeMs = recordingExternalSpeedAgeMs,
        recordingExternalDistanceAgeMs = recordingExternalDistanceAgeMs,
        recordingPressureAgeMs = recordingPressureAgeMs,
        recordingHeartRateSensorEventCount = recordingHeartRateSensorEventCount,
        recordingStepSensorEventCount = recordingStepSensorEventCount,
        recordingCadenceSensorEventCount = recordingCadenceSensorEventCount,
        recordingPressureSensorEventCount = recordingPressureSensorEventCount,
        recordingSensorRegisterCount = recordingSensorRegisterCount,
        recordingSensorRequested = recordingSensorRequested,
        recordingSensorRegistered = recordingSensorRegistered,
        recordingSensorAvailable = recordingSensorAvailable,
        recordingBodySensorsGranted = recordingBodySensorsGranted,
        recordingActivityRecognitionGranted = recordingActivityRecognitionGranted,
        externalSensorScanStartCount = externalSensorScanStartCount,
        externalSensorScanStopCount = externalSensorScanStopCount,
        externalSensorScanFailedCount = externalSensorScanFailedCount,
        externalSensorLastScanDeviceCount = externalSensorLastScanDeviceCount,
        externalSensorLastScanSummary = externalSensorLastScanSummary,
        externalSensorLastScanFailureReason = externalSensorLastScanFailureReason,
        externalHeartRateBridgeStartCount = externalHeartRateBridgeStartCount,
        externalHeartRateBridgeStopCount = externalHeartRateBridgeStopCount,
        externalHeartRateConnectRequestedCount = externalHeartRateConnectRequestedCount,
        externalHeartRateConnectSkippedCount = externalHeartRateConnectSkippedCount,
        externalHeartRateLastConnectSkippedReason = externalHeartRateLastConnectSkippedReason,
        externalHeartRateConnectedCount = externalHeartRateConnectedCount,
        externalHeartRateDisconnectedCount = externalHeartRateDisconnectedCount,
        externalHeartRateNotifyRequestedCount = externalHeartRateNotifyRequestedCount,
        externalHeartRateNotifyFailedCount = externalHeartRateNotifyFailedCount,
        externalHeartRateServiceFailureCount = externalHeartRateServiceFailureCount,
        externalHeartRateMeasurementMissingCount = externalHeartRateMeasurementMissingCount,
        externalHeartRateSampleCount = externalHeartRateSampleCount,
        externalHeartRateLastBpm = externalHeartRateLastBpm,
        externalHeartRateMinBpm = externalHeartRateMinBpm,
        externalHeartRateMaxBpm = externalHeartRateMaxBpm,
        externalHeartRateLastSampleAgeMs =
            externalHeartRateLastSampleAtMs?.let { sampleAt ->
                val end = captureWindowEndEpochMs ?: sampleAt
                (end - sampleAt).coerceAtLeast(0L)
            },
        externalRunPodBridgeStartCount = externalRunPodBridgeStartCount,
        externalRunPodBridgeStopCount = externalRunPodBridgeStopCount,
        externalRunPodConnectRequestedCount = externalRunPodConnectRequestedCount,
        externalRunPodConnectSkippedCount = externalRunPodConnectSkippedCount,
        externalRunPodLastConnectSkippedReason = externalRunPodLastConnectSkippedReason,
        externalRunPodConnectedCount = externalRunPodConnectedCount,
        externalRunPodDisconnectedCount = externalRunPodDisconnectedCount,
        externalRunPodNotifyRequestedCount = externalRunPodNotifyRequestedCount,
        externalRunPodNotifyFailedCount = externalRunPodNotifyFailedCount,
        externalRunPodServiceFailureCount = externalRunPodServiceFailureCount,
        externalRunPodMeasurementMissingCount = externalRunPodMeasurementMissingCount,
        externalRunPodSampleCount = externalRunPodSampleCount,
        externalRunPodLastCadenceSpm = externalRunPodLastCadenceSpm,
        externalRunPodLastPowerWatts = externalRunPodLastPowerWatts,
        externalRunPodLastBatteryPercent = externalRunPodLastBatteryPercent,
        externalRunPodLastSpeedMps = externalRunPodLastSpeedMps,
        externalRunPodLastRawDistanceUnits = externalRunPodLastRawDistanceUnits,
        externalRunPodLastDistanceMeters = externalRunPodLastDistanceMeters,
        externalRunPodLastSampleAgeMs =
            externalRunPodLastSampleAtMs?.let { sampleAt ->
                val end = captureWindowEndEpochMs ?: sampleAt
                (end - sampleAt).coerceAtLeast(0L)
            },
        recordingCalorieModel = recordingCalorieModel,
        recordingCaloriesGrossKcal = recordingCaloriesGrossKcal,
        recordingCaloriesActiveKcal = recordingCaloriesActiveKcal,
        recordingCaloriesRestingKcal = recordingCaloriesRestingKcal,
        recordingPandolfBaseGrossKcal = recordingPandolfBaseGrossKcal,
        recordingPandolfBaseActiveKcal = recordingPandolfBaseActiveKcal,
        recordingPandolfBaseRestingKcal = recordingPandolfBaseRestingKcal,
        recordingCalorieCompareModel = recordingCalorieCompareModel,
        recordingLcdaGrossKcal = recordingLcdaGrossKcal,
        recordingLcdaActiveKcal = recordingLcdaActiveKcal,
        recordingLcdaRestingKcal = recordingLcdaRestingKcal,
        recordingLastSavedByteSize = recordingLastSavedByteSize,
        locationServiceStartFailureCount = locationServiceStartFailureCount,
        locationServiceStartFallbackFailureCount = locationServiceStartFallbackFailureCount,
        locationStartForegroundFailureCount = locationStartForegroundFailureCount,
        thermalStatusEventCount = thermalStatusEventCount,
        thermalMaxStatus = thermalMaxStatus,
        thermalLastStatusLabel = thermalLastStatusLabel,
    ).also { insights ->
        insights.watchGpsSelfHealSkippedCount = watchGpsSelfHealSkippedCount
        insights.watchGpsSelfHealRestartCount = watchGpsSelfHealRestartCount
        insights.watchGpsSelfHealMaxSearchAgeMs = watchGpsSelfHealMaxSearchAgeMs
        insights.fixGapBuckets =
            FixGapBuckets(
                interactiveSampleCount = interactiveFixGapSampleCount,
                interactiveAvgMs =
                    if (interactiveFixGapSampleCount > 0) {
                        interactiveFixGapSumMs / interactiveFixGapSampleCount
                    } else {
                        null
                    },
                interactiveMaxMs = interactiveFixGapMaxMs,
                nonInteractiveSampleCount = nonInteractiveFixGapSampleCount,
                nonInteractiveAvgMs =
                    if (nonInteractiveFixGapSampleCount > 0) {
                        nonInteractiveFixGapSumMs / nonInteractiveFixGapSampleCount
                    } else {
                        null
                    },
                nonInteractiveMaxMs = nonInteractiveFixGapMaxMs,
                unknownScreenSampleCount = unknownScreenFixGapSampleCount,
                unknownScreenAvgMs =
                    if (unknownScreenFixGapSampleCount > 0) {
                        unknownScreenFixGapSumMs / unknownScreenFixGapSampleCount
                    } else {
                        null
                    },
                unknownScreenMaxMs = unknownScreenFixGapMaxMs,
                delayedCount = delayedFixGapCount,
            )
        insights.externalHeartRateReconnectScheduledCount = externalHeartRateReconnectScheduledCount
        insights.externalHeartRateReconnectAttemptCount = externalHeartRateReconnectAttemptCount
        insights.turnByTurnTurnAlertFiredCount = turnByTurnTurnAlertFiredCount
        insights.turnByTurnTurnAlertFilteredCount = turnByTurnTurnAlertFilteredCount
        insights.turnByTurnTurnAlertOffRouteCount = turnByTurnTurnAlertOffRouteCount
        insights.turnByTurnTurnAlertMissedWindowCount = turnByTurnTurnAlertMissedWindowCount
        insights.recordingGapEndpointDistanceSampleCount = recordingGapEndpointDistanceSampleCount
        insights.recordingGapEndpointDistanceAvgMeters =
            if (recordingGapEndpointDistanceSampleCount > 0) {
                (recordingGapEndpointDistanceSumMeters / recordingGapEndpointDistanceSampleCount).toFloat()
            } else {
                null
            }
        insights.recordingGapEndpointDistanceMaxMeters =
            recordingGapEndpointDistanceMaxMeters.takeIf { recordingGapEndpointDistanceSampleCount > 0 }
        insights.recordingTrackFilter =
            RecordingTrackFilterInsights(
                smoothingMode = recordingTrackSmoothingMode,
                filterVersion = recordingTrackFilterVersion,
                qualityHeldFixCount = recordingQualityHeldFixCount,
                qualityRejectedFixCount = recordingQualityRejectedFixCount,
                qualityRelocationCount = recordingQualityRelocationCount,
                smoothedPointCount = recordingSmoothedPointCount,
                smoothedAdjustmentMeters = recordingSmoothedAdjustmentMeters,
                maxSmoothedAdjustmentMeters = recordingMaxSmoothedAdjustmentMeters,
                smartTrack = recordingSmartTrack.snapshot(),
                pointDensity = recordingPointDensity.snapshot(),
            )
        insights.recordingDistanceComparison =
            RecordingDistanceComparisonInsights(
                diagnosticsScope = recordingDistanceDiagnosticsScope,
                activityDistanceMeters = recordingDistanceActivityMeters,
                watchGpsRawGeometryMeters = recordingDistanceWatchGpsRawGeometryMeters,
                continuityCappedMeters = recordingDistanceContinuityCappedMeters,
                continuityCapCount = recordingDistanceContinuityCapCount,
                canonicalGeometryMeters = recordingDistanceCanonicalGeometryMeters,
                activityMinusCanonicalMeters = recordingDistanceActivityMinusCanonicalMeters,
                activityVsCanonicalPercent = recordingDistanceActivityVsCanonicalPercent,
                acceptedPointCount = recordingDistanceAcceptedPointCount,
                segmentCount = recordingDistanceSegmentCount,
                segmentBoundaryCount = recordingDistanceSegmentBoundaryCount,
                continuityRecoverySegmentCount = recordingDistanceContinuityRecoverySegmentCount,
                smoothingMode = recordingDistanceSmoothingMode,
                smoothedAdjustmentMeters = recordingDistanceSmoothedAdjustmentMeters,
                smoothedPointCount = recordingDistanceSmoothedPointCount,
                trajectoryGapResetCount = recordingDistanceTrajectoryGapResetCount,
                trajectoryBarrierCount = recordingDistanceTrajectoryBarrierCount,
            )
    }
}
