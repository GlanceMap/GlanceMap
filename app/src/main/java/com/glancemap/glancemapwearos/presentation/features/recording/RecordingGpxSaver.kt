package com.glancemap.glancemapwearos.presentation.features.recording

import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffActivity
import com.glancemap.glancemapwearos.core.service.diagnostics.RecordingScreenOffDiagnostics
import com.glancemap.glancemapwearos.data.repository.GpxRepositoryImpl
import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.gpx.parseGpxData
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardSnapshot
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.buildRecordingDashboardSnapshot
import kotlinx.coroutines.flow.first
import java.io.ByteArrayInputStream
import java.io.File

/** Counters written into the saved GPX summary, captured when the save starts. */
internal data class RecordingSaveCounters(
    val locationCallbackCount: Int,
    val rejectedFixCount: Int,
    val heldFixCount: Int,
    val motionSuppressedFixCount: Int,
    val countersScope: String,
)

internal data class RecordingGpxSaveRequest(
    val exportState: TraceRecordingUiState,
    val accumulatedPausedMillis: Long,
    val titleOverride: String?,
    val startedAtMillis: Long,
    val endedAtMillis: Long,
    val userWeightKg: Float,
    val backpackWeightKg: Float,
    val bikeWeightKg: Float,
    val smartElevationDiagnostics: RecordingSmartElevationDiagnostics,
    val counters: RecordingSaveCounters,
    val writtenPointCount: Int,
    val showOnMap: Boolean,
)

internal data class RecordingSaveInfo(
    val fileName: String,
    val byteSize: Int,
)

/**
 * Writes a finished recording as a GPX file: title and unique file name, summary, encoding, the
 * atomic write, a read-back check and showing it on the map. It runs on the caller's dispatcher and
 * throws on failure; [TraceRecordingViewModel] owns the session state around the save.
 */
internal class RecordingGpxSaver(
    private val gpxRepository: GpxRepositoryImpl,
) {
    suspend fun save(request: RecordingGpxSaveRequest): RecordingSaveInfo {
        val customTitle =
            request.titleOverride?.trim()?.takeIf { it.isNotBlank() }?.take(
                MAX_RECORDING_TITLE_LENGTH,
            )
        val startedAtMillis = request.startedAtMillis
        val now = request.endedAtMillis
        val title =
            customTitle
                ?: buildRecordingTitle(
                    startedAtMillis = startedAtMillis,
                    endedAtMillis = now,
                )
        val fileName =
            uniqueFileName(
                startedAtMillis = startedAtMillis,
                endedAtMillis = now,
                titleOverride = customTitle,
            )
        val bytes = encodeGpx(request, title)
        val savedPath = persistAndVerify(request, fileName, bytes)
        if (request.showOnMap) {
            val activePaths = gpxRepository.getActiveGpxFiles().first()
            gpxRepository.setActiveGpxFiles(activePaths + savedPath)
        }
        return RecordingSaveInfo(fileName = fileName, byteSize = bytes.size)
    }

    private fun encodeGpx(
        request: RecordingGpxSaveRequest,
        title: String,
    ): ByteArray {
        val summarySnapshot =
            buildRecordingDashboardSnapshot(
                state =
                    request.exportState.copy(
                        accumulatedPausedMillis = request.accumulatedPausedMillis,
                        paused = false,
                        autoPaused = false,
                        pausedAtMillis = null,
                    ),
                nowMillis = request.endedAtMillis,
                userWeightKg = request.userWeightKg,
                backpackWeightKg = request.backpackWeightKg,
                bikeWeightKg = request.bikeWeightKg,
                activityProfile = request.exportState.activityProfile,
            )
        return encodeRecordedTraceAsGpx(
            title = title,
            points = request.exportState.points,
            summary =
                summarySnapshot
                    .toRecordedTraceSummary(
                        activityProfile = request.exportState.activityProfile,
                        trackSmoothingMode = request.exportState.trackSmoothingMode,
                        distanceSource = request.exportState.distanceSource,
                        smartElevationDiagnostics = request.smartElevationDiagnostics,
                    ).copy(
                        recordingLocationCallbackCount = request.counters.locationCallbackCount,
                        recordingQualityRejectedFixCount = request.counters.rejectedFixCount,
                        recordingQualityHeldFixCount = request.counters.heldFixCount,
                        recordingMotionSuppressedFixCount = request.counters.motionSuppressedFixCount,
                        recordingCountersScope = request.counters.countersScope,
                    ),
            recordingMetadata = request.exportState.recordingMetadata,
        )
    }

    private suspend fun persistAndVerify(
        request: RecordingGpxSaveRequest,
        fileName: String,
        bytes: ByteArray,
    ): String {
        val gpxPersistStartedAtElapsedMs =
            RecordingScreenOffDiagnostics.start()
        gpxRepository.saveGpxFileAtomic(
            fileName = fileName,
            inputStream = ByteArrayInputStream(bytes),
            onProgress = {},
            expectedSize = bytes.size.toLong(),
        )
        RecordingScreenOffDiagnostics.stop(
            activity = RecordingScreenOffActivity.GPX_PERSIST,
            startedAtElapsedMs = gpxPersistStartedAtElapsedMs,
        )
        val savedPath = gpxRepository.absolutePathForFileName(fileName)
        runCatching { parseGpxData(File(savedPath)) }
            .onSuccess { parsed ->
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=saved_gpx_verified fileName=$fileName " +
                        "writtenPoints=${request.writtenPointCount} parsedPoints=${parsed.points.size} " +
                        "summaryPoints=${parsed.activitySummary?.pointCount ?: -1} " +
                        "summaryDistanceMeters=${parsed.activitySummary?.distanceMeters?.toInt() ?: -1}",
                )
            }.onFailure { error ->
                DebugTelemetry.log(
                    "TraceRecording",
                    "event=saved_gpx_verify_failed fileName=$fileName " +
                        "error=${sanitizeTelemetryValue(error.javaClass.simpleName)}",
                )
            }
        return savedPath
    }

    private suspend fun uniqueFileName(
        startedAtMillis: Long,
        endedAtMillis: Long,
        titleOverride: String?,
    ): String {
        val base =
            titleOverride
                ?.let { buildRecordingFileNameFromTitle(it).removeSuffix(".gpx") }
                ?: buildRecordingFileName(
                    startedAtMillis = startedAtMillis,
                    endedAtMillis = endedAtMillis,
                ).removeSuffix(".gpx")
        var candidate = "$base.gpx"
        var index = 2
        while (gpxRepository.fileExists(candidate)) {
            candidate = "$base-$index.gpx"
            index += 1
        }
        return candidate
    }
}

private fun RecordingDashboardSnapshot.toRecordedTraceSummary(
    activityProfile: String,
    trackSmoothingMode: String,
    distanceSource: String,
    smartElevationDiagnostics: RecordingSmartElevationDiagnostics,
): RecordedTraceSummary =
    RecordedTraceSummary(
        activityProfile = activityProfile,
        durationSeconds = durationSeconds,
        totalDurationSeconds = totalDurationSeconds,
        distanceMeters = distanceMeters,
        elevationGainMeters = elevationGainMeters,
        elevationLossMeters = elevationLossMeters,
        currentElevationMeters = currentElevationMeters,
        currentSpeedMps = currentSpeedMps,
        averageSpeedMps = averageSpeedMps,
        fastestSpeedMps = fastestSpeedMps,
        fastestSpeedMethod = FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V2,
        gpsAccuracyMeters = gpsAccuracyMeters,
        pointCount = pointCount,
        gpsActiveDurationSeconds = gpsActiveDurationSeconds,
        recordingGapCount = recordingGapCount,
        recordingMaxGapSeconds = recordingMaxGapSeconds,
        caloriesGrossKcal = calorieEstimate.grossKcal,
        caloriesActiveKcal = calorieEstimate.activeKcal,
        caloriesRestingKcal = calorieEstimate.restingKcal,
        calorieModel = calorieEstimate.model,
        cyclingMechanicalKj = calorieEstimate.cyclingMechanicalKj,
        cyclingPowerSampleSegments = calorieEstimate.cyclingPowerSampleSegments,
        cyclingPhysicsSegments = calorieEstimate.cyclingPhysicsSegments,
        heartRateBpm = averageHeartRateBpm ?: heartRateBpm,
        averageHeartRateBpm = averageHeartRateBpm,
        heartRateCoveredSeconds = heartRateCoveredSeconds,
        maxHeartRateBpm = maxHeartRateBpm,
        stepCount = stepCount,
        cadenceSpm = cadenceSpm,
        averageCadenceSpm = averageCadenceSpm,
        cadenceAverageMethod =
            if (
                activityProfile != SettingsRepository.ACTIVITY_PROFILE_BIKE &&
                cadenceSource == SettingsRepository.RECORDING_SENSOR_SOURCE_WATCH_GPS
            ) {
                "active_time_steps_v1"
            } else {
                null
            },
        maxCadenceSpm = maxCadenceSpm,
        powerWatts = powerWatts,
        averagePowerWatts = averagePowerWatts,
        maxPowerWatts = maxPowerWatts,
        barometricPressureHpa = barometricPressureHpa,
        recordingTrackSmoothingMode = trackSmoothingMode,
        recordingDistanceSource = distanceSource,
        recordingTrackFilterVersion = RECORDING_TRACK_FILTER_VERSION,
        recordingElevationFilterVersion = RECORDING_ELEVATION_FILTER_VERSION,
        smartElevationPressurePointCount = smartElevationDiagnostics.pressureDeltaCount,
        smartElevationDemAnchorPointCount = smartElevationDiagnostics.demAnchorCount,
        smartElevationGpsFallbackPointCount = smartElevationDiagnostics.gpsAnchorCount,
    )

private const val MAX_RECORDING_TITLE_LENGTH = 64
