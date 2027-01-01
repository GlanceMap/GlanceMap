package com.glancemap.glancemapwearos.core.service.diagnostics

import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.RecordingPointDensityInsights
import com.glancemap.glancemapwearos.core.service.diagnostics.DiagnosticsExporter.RecordingSmartTrackInsights
import java.io.BufferedWriter

/**
 * Smart-track and point-density figures of a recording, collected while reading telemetry and written
 * to the diagnostics export.
 */
internal class RecordingSmartTrackInsightsAccumulator {
    private val counts = mutableMapOf<String, Int>()
    private val values = mutableMapOf<String, String>()
    private var adaptiveAccuracyLimitActive: Boolean? = null

    fun observe(line: String) {
        if ("smartTrack" !in line) return
        SMART_TRACK_COUNT_TOKENS.forEach { token ->
            parseIntToken(line, "$token=")
                ?.takeIf { it >= 0 }
                ?.let { value -> counts[token] = maxOf(counts[token] ?: value, value) }
        }
        SMART_TRACK_VALUE_TOKENS.forEach { token ->
            extractTokenValue(line, "$token=")
                ?.takeUnless { it.isBlank() || it == "na" }
                ?.let { values[token] = it }
        }
        parseBooleanToken(line, "smartTrackAdaptiveAccuracyLimitActive=")?.let {
            adaptiveAccuracyLimitActive = it
        }
    }

    fun snapshot(): RecordingSmartTrackInsights =
        RecordingSmartTrackInsights(
            motionEvaluatedFixCount = count("smartTrackMotionEvaluatedFixCount"),
            acceptedReportedSpeedCount = count("smartTrackAcceptedReportedSpeedCount"),
            acceptedSensorCount = count("smartTrackAcceptedSensorCount"),
            acceptedConfirmedSlowCount = count("smartTrackAcceptedConfirmedSlowCount"),
            suppressedStationaryCount = count("smartTrackSuppressedStationaryCount"),
            suppressedStepStillnessCount = count("smartTrackSuppressedStepStillnessCount"),
            heldSlowCount = count("smartTrackHeldSlowCount"),
            segmentStartBypassCount = count("smartTrackSegmentStartBypassCount"),
            stepMotionEvidenceCount = count("smartTrackStepMotionEvidenceCount"),
            cadenceMotionEvidenceCount = count("smartTrackCadenceMotionEvidenceCount"),
            speedAboveThresholdCount = count("smartTrackSpeedAboveThresholdCount"),
            credibleSpeedCount = count("smartTrackCredibleSpeedCount"),
            noMotionSensorDataCount = count("smartTrackNoMotionSensorDataCount"),
            stationaryRadiusSampleCount = count("smartTrackStationaryRadiusSampleCount"),
            stationaryRadiusAvgMeters = value("smartTrackStationaryRadiusAvgMeters"),
            stationaryRadiusMaxMeters = value("smartTrackStationaryRadiusMaxMeters"),
            nonAcceptedDisplacementSampleCount = count("smartTrackNonAcceptedDisplacementSampleCount"),
            nonAcceptedDisplacementAvgMeters = value("smartTrackNonAcceptedDisplacementAvgMeters"),
            nonAcceptedDisplacementMaxMeters = value("smartTrackNonAcceptedDisplacementMaxMeters"),
            poorAccuracyRejectedCount = count("smartTrackPoorAccuracyRejectedCount"),
            nonMonotonicRejectedCount = count("smartTrackNonMonotonicRejectedCount"),
            implausibleJumpHeldCount = count("smartTrackImplausibleJumpHeldCount"),
            confirmedSustainedMovementCount = count("smartTrackConfirmedSustainedMovementCount"),
            adaptiveAccuracyFixCount = count("smartTrackAdaptiveAccuracyFixCount"),
            accuracyBaselineSampleCount = count("smartTrackAccuracyBaselineSampleCount"),
            accuracyBaselineMedianMeters = value("smartTrackAccuracyBaselineMedianMeters"),
            accuracyProfileLimitMeters = value("smartTrackAccuracyProfileLimitMeters"),
            accuracyResolvedLimitMeters = value("smartTrackAccuracyResolvedLimitMeters"),
            adaptiveAccuracyLimitActive = adaptiveAccuracyLimitActive,
        )

    private fun count(token: String): Int? = counts[token]

    private fun value(token: String): String? = values[token]

    private companion object {
        val SMART_TRACK_COUNT_TOKENS =
            listOf(
                "smartTrackMotionEvaluatedFixCount",
                "smartTrackAcceptedReportedSpeedCount",
                "smartTrackAcceptedSensorCount",
                "smartTrackAcceptedConfirmedSlowCount",
                "smartTrackSuppressedStationaryCount",
                "smartTrackSuppressedStepStillnessCount",
                "smartTrackHeldSlowCount",
                "smartTrackSegmentStartBypassCount",
                "smartTrackStepMotionEvidenceCount",
                "smartTrackCadenceMotionEvidenceCount",
                "smartTrackSpeedAboveThresholdCount",
                "smartTrackCredibleSpeedCount",
                "smartTrackNoMotionSensorDataCount",
                "smartTrackStationaryRadiusSampleCount",
                "smartTrackNonAcceptedDisplacementSampleCount",
                "smartTrackPoorAccuracyRejectedCount",
                "smartTrackNonMonotonicRejectedCount",
                "smartTrackImplausibleJumpHeldCount",
                "smartTrackConfirmedSustainedMovementCount",
                "smartTrackAdaptiveAccuracyFixCount",
                "smartTrackAccuracyBaselineSampleCount",
            )
        val SMART_TRACK_VALUE_TOKENS =
            listOf(
                "smartTrackStationaryRadiusAvgMeters",
                "smartTrackStationaryRadiusMaxMeters",
                "smartTrackNonAcceptedDisplacementAvgMeters",
                "smartTrackNonAcceptedDisplacementMaxMeters",
                "smartTrackAccuracyBaselineMedianMeters",
                "smartTrackAccuracyProfileLimitMeters",
                "smartTrackAccuracyResolvedLimitMeters",
            )
    }
}

internal class RecordingPointDensityInsightsAccumulator {
    private val counts = mutableMapOf<String, Int>()
    private val durations = mutableMapOf<String, Long>()
    private var movingGapEndpointDistanceMaxM: String? = null

    fun observe(line: String) {
        if (
            "locationCallbackReceivedCount=" !in line &&
            "movingGapCount=" !in line &&
            "point_density_gap" !in line
        ) {
            return
        }
        COUNT_TOKENS.forEach { token ->
            parseIntToken(line, "$token=")
                ?.takeIf { it >= 0 }
                ?.let { value -> counts[token] = maxOf(counts[token] ?: value, value) }
        }
        DURATION_TOKENS.forEach { token ->
            parseLongToken(line, "$token=")
                ?.takeIf { it >= 0L }
                ?.let { value -> durations[token] = maxOf(durations[token] ?: value, value) }
        }
        extractTokenValue(line, "movingGapEndpointDistanceMaxM=")
            ?.takeUnless { it.isBlank() || it == "na" }
            ?.let { movingGapEndpointDistanceMaxM = it }
    }

    fun snapshot(): RecordingPointDensityInsights =
        RecordingPointDensityInsights(
            callbackReceivedCount = count("locationCallbackReceivedCount"),
            usableCallbackCount = count("usableLocationCallbackCount"),
            smartTrackDecisionCount = count("smartTrackDecisionCount"),
            storedPointCount = count("storedPointCount"),
            movingExpectedStoredSampleCount = count("movingExpectedStoredSampleCount"),
            movingStoredSampleCount = count("movingStoredSampleCount"),
            movingStoredSampleCaptureRatePercent = count("movingStoredSampleCaptureRatePercent"),
            movingGapCount = count("movingGapCount"),
            movingGapMaxMs = duration("movingGapMaxMs"),
            movingGapEndpointDistanceMaxM = movingGapEndpointDistanceMaxM,
            stationaryGapCount = count("stationaryGapCount"),
            stationaryGapMaxMs = duration("stationaryGapMaxMs"),
            slowMovementGapCount = count("slowMovementGapCount"),
            slowMovementGapMaxMs = duration("slowMovementGapMaxMs"),
            unknownCallbackGapCount = count("unknownCallbackGapCount"),
            unknownCallbackGapMaxMs = duration("unknownCallbackGapMaxMs"),
        )

    private fun count(token: String): Int? = counts[token]

    private fun duration(token: String): Long? = durations[token]

    private companion object {
        val COUNT_TOKENS =
            listOf(
                "locationCallbackReceivedCount",
                "usableLocationCallbackCount",
                "smartTrackDecisionCount",
                "storedPointCount",
                "movingExpectedStoredSampleCount",
                "movingStoredSampleCount",
                "movingStoredSampleCaptureRatePercent",
                "movingGapCount",
                "stationaryGapCount",
                "slowMovementGapCount",
                "unknownCallbackGapCount",
            )
        val DURATION_TOKENS =
            listOf(
                "movingGapMaxMs",
                "stationaryGapMaxMs",
                "slowMovementGapMaxMs",
                "unknownCallbackGapMaxMs",
            )
    }
}

internal fun writeRecordingSmartTrackSection(
    writer: BufferedWriter,
    insights: RecordingSmartTrackInsights,
) {
    writer.writeSmartTrackMotionMetrics(insights)
    writer.writeSmartTrackAccuracyMetrics(insights)
}

internal fun writeRecordingPointDensitySection(
    writer: BufferedWriter,
    insights: RecordingPointDensityInsights,
) {
    writer.appendLine("recordingStoredSampleCaptureRateDefinition=configured_cadence_includes_stationary_suppression")
    writer.appendPointDensityMetric("LocationCallbackReceivedCount", insights.callbackReceivedCount)
    writer.appendPointDensityMetric("UsableLocationCallbackCount", insights.usableCallbackCount)
    writer.appendPointDensityMetric("SmartTrackDecisionCount", insights.smartTrackDecisionCount)
    writer.appendPointDensityMetric("StoredPointCount", insights.storedPointCount)
    writer.appendPointDensityMetric("MovingExpectedStoredSampleCount", insights.movingExpectedStoredSampleCount)
    writer.appendPointDensityMetric("MovingStoredSampleCount", insights.movingStoredSampleCount)
    writer.appendPointDensityMetric("MovingStoredSampleCaptureRatePercent", insights.movingStoredSampleCaptureRatePercent)
    writer.appendPointDensityMetric("MovingGapCount", insights.movingGapCount)
    writer.appendPointDensityMetric("MovingGapMaxMs", insights.movingGapMaxMs)
    writer.appendPointDensityMetric("MovingGapEndpointDistanceMaxM", insights.movingGapEndpointDistanceMaxM)
    writer.appendPointDensityMetric("StationaryGapCount", insights.stationaryGapCount)
    writer.appendPointDensityMetric("StationaryGapMaxMs", insights.stationaryGapMaxMs)
    writer.appendPointDensityMetric("SlowMovementGapCount", insights.slowMovementGapCount)
    writer.appendPointDensityMetric("SlowMovementGapMaxMs", insights.slowMovementGapMaxMs)
    writer.appendPointDensityMetric("UnknownCallbackGapCount", insights.unknownCallbackGapCount)
    writer.appendPointDensityMetric("UnknownCallbackGapMaxMs", insights.unknownCallbackGapMaxMs)
}

private fun BufferedWriter.writeSmartTrackMotionMetrics(insights: RecordingSmartTrackInsights) {
    appendSmartTrackMetric("MotionEvaluatedFixCount", insights.motionEvaluatedFixCount)
    appendSmartTrackMetric("AcceptedReportedSpeedCount", insights.acceptedReportedSpeedCount)
    appendSmartTrackMetric("AcceptedSensorCount", insights.acceptedSensorCount)
    appendSmartTrackMetric("AcceptedConfirmedSlowCount", insights.acceptedConfirmedSlowCount)
    appendSmartTrackMetric("SuppressedStationaryCount", insights.suppressedStationaryCount)
    appendSmartTrackMetric("SuppressedStepStillnessCount", insights.suppressedStepStillnessCount)
    appendSmartTrackMetric("HeldSlowCount", insights.heldSlowCount)
    appendSmartTrackMetric("SegmentStartBypassCount", insights.segmentStartBypassCount)
    appendSmartTrackMetric("StepMotionEvidenceCount", insights.stepMotionEvidenceCount)
    appendSmartTrackMetric("CadenceMotionEvidenceCount", insights.cadenceMotionEvidenceCount)
    appendSmartTrackMetric("SpeedAboveThresholdCount", insights.speedAboveThresholdCount)
    appendSmartTrackMetric("CredibleSpeedCount", insights.credibleSpeedCount)
    appendSmartTrackMetric("NoMotionSensorDataCount", insights.noMotionSensorDataCount)
    appendSmartTrackMetric("StationaryRadiusSampleCount", insights.stationaryRadiusSampleCount)
    appendSmartTrackMetric("StationaryRadiusAvgMeters", insights.stationaryRadiusAvgMeters)
    appendSmartTrackMetric("StationaryRadiusMaxMeters", insights.stationaryRadiusMaxMeters)
    appendSmartTrackMetric("NonAcceptedDisplacementSampleCount", insights.nonAcceptedDisplacementSampleCount)
    appendSmartTrackMetric("NonAcceptedDisplacementAvgMeters", insights.nonAcceptedDisplacementAvgMeters)
    appendSmartTrackMetric("NonAcceptedDisplacementMaxMeters", insights.nonAcceptedDisplacementMaxMeters)
}

private fun BufferedWriter.writeSmartTrackAccuracyMetrics(insights: RecordingSmartTrackInsights) {
    appendSmartTrackMetric("PoorAccuracyRejectedCount", insights.poorAccuracyRejectedCount)
    appendSmartTrackMetric("NonMonotonicRejectedCount", insights.nonMonotonicRejectedCount)
    appendSmartTrackMetric("ImplausibleJumpHeldCount", insights.implausibleJumpHeldCount)
    appendSmartTrackMetric("ConfirmedSustainedMovementCount", insights.confirmedSustainedMovementCount)
    appendSmartTrackMetric("AdaptiveAccuracyFixCount", insights.adaptiveAccuracyFixCount)
    appendSmartTrackMetric("AccuracyBaselineSampleCount", insights.accuracyBaselineSampleCount)
    appendSmartTrackMetric("AccuracyBaselineMedianMeters", insights.accuracyBaselineMedianMeters)
    appendSmartTrackMetric("AccuracyProfileLimitMeters", insights.accuracyProfileLimitMeters)
    appendSmartTrackMetric("AccuracyResolvedLimitMeters", insights.accuracyResolvedLimitMeters)
    appendSmartTrackMetric("AdaptiveAccuracyLimitActive", insights.adaptiveAccuracyLimitActive)
}

private fun BufferedWriter.appendSmartTrackMetric(
    name: String,
    value: Any?,
) {
    appendLine("recordingSmartTrack$name=${value ?: "na"}")
}

private fun BufferedWriter.appendPointDensityMetric(
    name: String,
    value: Any?,
) {
    appendLine("recordingPointDensity$name=${value ?: "na"}")
}
