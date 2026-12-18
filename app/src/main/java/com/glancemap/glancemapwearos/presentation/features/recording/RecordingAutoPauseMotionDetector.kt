package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.recording.health.RecordingHealthMetric
import com.glancemap.glancemapwearos.presentation.features.recording.sensors.RecordingSensorMetrics
import java.util.Locale
import com.glancemap.trailcore.recording.RecordingSettings as Rec

/**
 * Motion evidence behind auto-pause and auto-resume: the stop and movement confirmation windows,
 * step and cycling-sensor evidence, and the per-profile thresholds. It only answers "stopped for
 * how long" and "moving"; [TraceRecordingViewModel] still owns pausing, resuming, the auto-resume
 * fix replay and their effects on distance, timing and the draft.
 */
internal class RecordingAutoPauseMotionDetector(
    private val activityProfile: () -> String,
    private val knownWatchGpsAccuracyFloorActive: (Float?) -> Boolean,
    private val screenState: () -> String,
) {
    private val stepTracker = RecordingPauseStepTracker()
    private val positionAnchor = RecordingPausePositionAnchor()
    private val stopTelemetry = RecordingAutoPauseStopTelemetry()
    private val stationaryWindow = RecordingGpsConfirmationWindow()
    val movingWindow = RecordingGpsConfirmationWindow()
    val stepResumeEvidence = RecordingStepResumeEvidence()
    val bikeResumeEvidence = RecordingBikeResumeEvidence()

    fun reset() {
        stationaryWindow.reset()
        stepTracker.reset()
        positionAnchor.reset()
        stopTelemetry.reset()
        movingWindow.reset()
        stepResumeEvidence.reset()
        bikeResumeEvidence.reset()
    }

    /** An unusable fix breaks both confirmation windows, and the stop anchor if it is newer. */
    fun observeUnusableFix(
        callbackElapsedMs: Long,
        expectedIntervalMs: Long,
    ) {
        if (callbackElapsedMs > stationaryWindow.lastObservationElapsedMillis) {
            positionAnchor.reset()
        }
        stationaryWindow.observe(callbackElapsedMs, false, expectedIntervalMs)
        movingWindow.observe(callbackElapsedMs, false, expectedIntervalMs)
    }

    @Suppress("LongParameterList", "LongMethod")
    fun observeStop(
        state: TraceRecordingUiState,
        livePoint: RecordedTracePoint,
        previousPoint: RecordedTracePoint,
        nowElapsedMs: Long,
        expectedIntervalMs: Long,
        locationQuality: RecordedLocationQuality,
        sensor: RecordingSensorMetrics,
        healthOwnedKinds: Set<RecordingHealthMetric>,
    ): Long? {
        val bike = state.activityProfile == SettingsRepository.ACTIVITY_PROFILE_BIKE
        val priorFixElapsed = stationaryWindow.lastObservationElapsedMillis
        val ignoredTimestamp = nowElapsedMs <= priorFixElapsed
        val stepSource =
            when {
                sensor.stepCountFromBluetooth -> "bluetooth"
                RecordingHealthMetric.STEPS_TOTAL in healthOwnedKinds -> "health"
                else -> "watch"
            }
        val steps =
            if (bike || ignoredTimestamp) {
                RecordingPauseStepEvidence.UNKNOWN
            } else {
                stepTracker.observe(
                    sensor.stepCount,
                    sensor.stepCountUpdatedAtMillis,
                    livePoint.timeMillis,
                    stepSource,
                )
            }
        val gapRestart = stationaryWindow.crossesGap(nowElapsedMs, expectedIntervalMs)
        val lastPointDistanceMeters = haversineMeters(previousPoint.latLong, livePoint.latLong)
        val distanceMeters =
            if (bike) {
                lastPointDistanceMeters
            } else {
                positionAnchor.distanceMeters(previousPoint.latLong, livePoint.latLong, gapRestart)
            }
        val radiusMeters = RecordingAutoPauseThresholds.stationaryRadiusMeters(activityProfile(), livePoint)
        val decision =
            recordingAutoPauseStopDecision(
                bike = bike,
                reliable = hasReliableFix(livePoint),
                distanceMeters = distanceMeters,
                radiusMeters = radiusMeters,
                speedMps = livePoint.speedMps,
                speedAccuracyMps = locationQuality.speedAccuracyMps,
                stopSpeedMps = RecordingAutoPauseThresholds.stopSpeedMps(activityProfile()),
                resumeSpeedMps = resumeSpeedMps(),
                steps = steps,
            )
        val hadCandidate = stationaryWindow.hasCandidate
        val stationaryDurationMs =
            stationaryWindow.observe(nowElapsedMs, decision.stationary, expectedIntervalMs)
        if (!bike) {
            positionAnchor.update(
                livePoint.latLong,
                decision.stationary,
                stationaryDurationMs,
                ignoredTimestamp,
            )
        }
        if (DebugTelemetry.isEnabled()) {
            logStopEvidence(
                RecordingAutoPauseStopDiagnosticContext(
                    profile = state.activityProfile,
                    point = livePoint,
                    quality = locationQuality,
                    sensor = sensor,
                    elapsedMs = nowElapsedMs,
                    expectedIntervalMs = expectedIntervalMs,
                    priorFixGapMs = priorFixElapsed.takeIf { it > 0L }?.let { nowElapsedMs - it },
                    effectiveAccuracyMeters =
                        resolveRecordingFilterAccuracyMeters(
                            livePoint.accuracyMeters,
                            knownWatchGpsAccuracyFloorActive(livePoint.accuracyMeters),
                        ),
                    decision = decision,
                    steps = steps,
                    stepSource = stepSource,
                    lastPointDistanceMeters = lastPointDistanceMeters,
                    stationaryDistanceMeters = distanceMeters,
                    radiusMeters = radiusMeters,
                    durationMs = stationaryDurationMs,
                    timerReset = !ignoredTimestamp && hadCandidate && (!decision.stationary || gapRestart),
                    gapRestart = gapRestart,
                    ignoredTimestamp = ignoredTimestamp,
                ),
            )
        }
        return stationaryDurationMs
    }

    @Suppress("CyclomaticComplexMethod")
    private fun logStopEvidence(context: RecordingAutoPauseStopDiagnosticContext) {
        val confirming = context.durationMs != null && context.durationMs >= stopDurationMs()
        val shouldReport =
            stopTelemetry.observe(
                context.elapsedMs,
                context.decision.reason,
                context.timerReset,
                context.gapRestart,
                confirming,
                context.ignoredTimestamp,
            )
        if (!shouldReport) return
        val summary = stopTelemetry.takeSummary()
        val reasons = summary.reasons.entries.joinToString(",") { "${it.key.name.lowercase(Locale.ROOT)}:${it.value}" }
        val stepAge =
            context.sensor.stepCountUpdatedAtMillis
                .takeIf { it > 0L }
                ?.let { context.point.timeMillis - it }
        val maxAccuracyMeters = RecordingAutoPauseThresholds.maxAccuracyMeters(activityProfile())
        DebugTelemetry.log(
            "TraceRecording",
            "event=auto_pause_evidence phase=${if (confirming) "confirmed" else "monitoring"} " +
                "profile=${context.profile} reason=${context.decision.reason.name.lowercase(Locale.ROOT)} " +
                "qualifies=${context.decision.stationary} durationMs=${context.durationMs ?: -1L} " +
                "requiredMs=${stopDurationMs()} sampleElapsedMs=${context.elapsedMs} " +
                "sampleAgeMs=${context.quality.ageMillis ?: -1L} expectedIntervalMs=${context.expectedIntervalMs} " +
                "priorFixGapMs=${context.priorFixGapMs ?: -1L} " +
                "maxEvidenceGapMs=${gpsEvidenceGapLimit(context.expectedIntervalMs)} " +
                "speedMps=${context.point.speedMps?.formatTelemetry(2) ?: "na"} " +
                "speedAccuracyMps=${context.quality.speedAccuracyMps?.formatTelemetry(2) ?: "na"} " +
                "accuracyMeters=${context.point.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
                "effectiveAccuracyMeters=${context.effectiveAccuracyMeters?.formatTelemetry(1) ?: "na"} " +
                "maxAccuracyMeters=${maxAccuracyMeters.formatTelemetry(1)} " +
                "stopSpeedMps=${RecordingAutoPauseThresholds.stopSpeedMps(activityProfile()).formatTelemetry(2)} " +
                "resumeSpeedMps=${resumeSpeedMps().formatTelemetry(2)} " +
                "lastPointDistanceMeters=${context.lastPointDistanceMeters.formatTelemetry(1)} " +
                "stationaryDistanceMeters=${context.stationaryDistanceMeters.formatTelemetry(1)} " +
                "stationaryRadiusMeters=${context.radiusMeters.formatTelemetry(1)} " +
                "stepEvidence=${context.steps.name.lowercase(Locale.ROOT)} stepSource=${context.stepSource} " +
                "stepAgeAtFixMs=${stepAge ?: -1L} " +
                "sourceMode=${sanitizeTelemetryValue(context.quality.sourceMode ?: "na")} " +
                "provider=${sanitizeTelemetryValue(context.quality.provider ?: "na")} " +
                "screenState=${screenState()} resets=${summary.resets} " +
                "gapRestarts=${summary.gapRestarts} outOfOrder=${summary.outOfOrder} reasons=$reasons",
        )
    }

    fun hasReliableFix(livePoint: RecordedTracePoint): Boolean {
        val accuracy =
            resolveRecordingFilterAccuracyMeters(
                rawAccuracyMeters = livePoint.accuracyMeters,
                knownWatchGpsAccuracyFloorActive =
                    knownWatchGpsAccuracyFloorActive(livePoint.accuracyMeters),
            ) ?: return false
        if (!accuracy.isFinite() || accuracy < 0f) return false
        return accuracy <= RecordingAutoPauseThresholds.maxAccuracyMeters(activityProfile())
    }

    fun isMoving(
        livePoint: RecordedTracePoint,
        previousPoint: RecordedTracePoint,
    ): Boolean {
        val speed = livePoint.speedMps?.takeIf { it.isFinite() && it >= 0f }
        val distanceMeters = haversineMeters(previousPoint.latLong, livePoint.latLong)
        return speed?.let { it >= resumeSpeedMps() } == true ||
            distanceMeters >= RecordingAutoPauseThresholds.resumeDistanceMeters(activityProfile(), livePoint)
    }

    fun motionTelemetry(
        livePoint: RecordedTracePoint,
        previousPoint: RecordedTracePoint?,
    ): String {
        val distanceMeters = previousPoint?.let { haversineMeters(it.latLong, livePoint.latLong) }
        return "speedMps=${livePoint.speedMps?.formatTelemetry(2) ?: "na"} " +
            "accuracyMeters=${livePoint.accuracyMeters?.formatTelemetry(1) ?: "na"} " +
            "distanceFromLastPointMeters=${distanceMeters?.formatTelemetry(1) ?: "na"}"
    }

    fun stopDurationMs(): Long = RecordingAutoPauseThresholds.stopDurationMs(activityProfile())

    fun resumeDurationMs(): Long = RecordingAutoPauseThresholds.resumeDurationMs(activityProfile())

    fun resumeSpeedMps(): Float = RecordingAutoPauseThresholds.resumeSpeedMps(activityProfile())
}

private data class RecordingAutoPauseStopDiagnosticContext(
    val profile: String,
    val point: RecordedTracePoint,
    val quality: RecordedLocationQuality,
    val sensor: RecordingSensorMetrics,
    val elapsedMs: Long,
    val expectedIntervalMs: Long,
    val priorFixGapMs: Long?,
    val effectiveAccuracyMeters: Float?,
    val decision: RecordingStopDecision,
    val steps: RecordingPauseStepEvidence,
    val stepSource: String,
    val lastPointDistanceMeters: Double,
    val stationaryDistanceMeters: Double,
    val radiusMeters: Double,
    val durationMs: Long?,
    val timerReset: Boolean,
    val gapRestart: Boolean,
    val ignoredTimestamp: Boolean,
)

/** Per-profile auto-pause thresholds; bike uses its own, every other profile uses the hiking ones. */
internal object RecordingAutoPauseThresholds {
    fun stopDurationMs(profile: String): Long =
        if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_STOP_DURATION_MS
        } else {
            AUTO_PAUSE_HIKE_STOP_DURATION_MS
        }

    fun resumeDurationMs(profile: String): Long =
        if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_RESUME_DURATION_MS
        } else {
            AUTO_PAUSE_HIKE_RESUME_DURATION_MS
        }

    fun stopSpeedMps(profile: String): Float =
        if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_STOP_SPEED_MPS
        } else {
            AUTO_PAUSE_HIKE_STOP_SPEED_MPS
        }

    fun resumeSpeedMps(profile: String): Float =
        if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_RESUME_SPEED_MPS
        } else {
            AUTO_PAUSE_HIKE_RESUME_SPEED_MPS
        }

    fun maxAccuracyMeters(profile: String): Float =
        if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
            AUTO_PAUSE_BIKE_MAX_ACCURACY_M
        } else {
            AUTO_PAUSE_HIKE_MAX_ACCURACY_M
        }

    fun stationaryRadiusMeters(
        profile: String,
        livePoint: RecordedTracePoint,
    ): Double {
        val base =
            if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
                AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M
            } else {
                AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M
            }
        val accuracy = livePoint.accuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: return base.toDouble()
        return maxOf(base, accuracy * AUTO_PAUSE_ACCURACY_RADIUS_FACTOR).toDouble()
    }

    fun resumeDistanceMeters(
        profile: String,
        livePoint: RecordedTracePoint,
    ): Double {
        val base =
            if (profile == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
                AUTO_PAUSE_BIKE_RESUME_DISTANCE_M
            } else {
                AUTO_PAUSE_HIKE_RESUME_DISTANCE_M
            }
        val accuracy = livePoint.accuracyMeters?.takeIf { it.isFinite() && it >= 0f } ?: return base.toDouble()
        return maxOf(base, accuracy * AUTO_PAUSE_ACCURACY_RESUME_FACTOR).toDouble()
    }
}

private const val AUTO_PAUSE_BIKE_STOP_DURATION_MS = Rec.AUTO_PAUSE_BIKE_STOP_DURATION_MS
private const val AUTO_PAUSE_HIKE_STOP_DURATION_MS = Rec.AUTO_PAUSE_HIKE_STOP_DURATION_MS
private const val AUTO_PAUSE_BIKE_RESUME_DURATION_MS = Rec.AUTO_PAUSE_BIKE_RESUME_DURATION_MS
private const val AUTO_PAUSE_HIKE_RESUME_DURATION_MS = Rec.AUTO_PAUSE_HIKE_RESUME_DURATION_MS
private const val AUTO_PAUSE_BIKE_STOP_SPEED_MPS = Rec.AUTO_PAUSE_BIKE_STOP_SPEED_MPS
private const val AUTO_PAUSE_HIKE_STOP_SPEED_MPS = Rec.AUTO_PAUSE_HIKE_STOP_SPEED_MPS
private const val AUTO_PAUSE_BIKE_RESUME_SPEED_MPS = Rec.AUTO_PAUSE_BIKE_RESUME_SPEED_MPS
private const val AUTO_PAUSE_HIKE_RESUME_SPEED_MPS = Rec.AUTO_PAUSE_HIKE_RESUME_SPEED_MPS
private const val AUTO_PAUSE_BIKE_MAX_ACCURACY_M = Rec.AUTO_PAUSE_BIKE_MAX_ACCURACY_M
private const val AUTO_PAUSE_HIKE_MAX_ACCURACY_M = Rec.AUTO_PAUSE_HIKE_MAX_ACCURACY_M
private const val AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M = Rec.AUTO_PAUSE_BIKE_STATIONARY_RADIUS_M
private const val AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M = Rec.AUTO_PAUSE_HIKE_STATIONARY_RADIUS_M
private const val AUTO_PAUSE_BIKE_RESUME_DISTANCE_M = Rec.AUTO_PAUSE_BIKE_RESUME_DISTANCE_M
private const val AUTO_PAUSE_HIKE_RESUME_DISTANCE_M = Rec.AUTO_PAUSE_HIKE_RESUME_DISTANCE_M
private const val AUTO_PAUSE_ACCURACY_RADIUS_FACTOR = Rec.AUTO_PAUSE_ACCURACY_RADIUS_FACTOR
private const val AUTO_PAUSE_ACCURACY_RESUME_FACTOR = Rec.AUTO_PAUSE_ACCURACY_RESUME_FACTOR
