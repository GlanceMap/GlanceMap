package com.glancemap.glancemapwearos.presentation.features.gpx

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import com.glancemap.glancemapwearos.presentation.features.recording.RECORDING_ACCURACY_INTERPRETATION_RAW
import com.glancemap.glancemapwearos.presentation.features.recording.RecordedTracePoint
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingCalorieEstimate
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.RecordingDashboardSnapshot
import com.glancemap.glancemapwearos.presentation.features.recording.dashboard.estimateRecordingCalories
import com.glancemap.glancemapwearos.presentation.features.recording.fastestContinuousSegmentSpeedMps

internal fun buildSavedActivitySummary(
    profile: TrackProfile,
    parsed: ParsedGpxData,
    profileContext: SavedActivityProfileContext,
): RecordingDashboardSnapshot? {
    if (!parsed.isActivity) return null

    val points = profile.points
    val hasElevationData = points.hasElevationData()
    parsed.activitySummary?.let { summary ->
        return summary.toRecordingDashboardSnapshot(
            fallbackProfile = profile,
            fallbackPoints = points,
            fallbackDurationSeconds = parsed.activityDurationSec ?: points.durationFromTimestampsSeconds(),
            profileContext = profileContext,
        )
    }
    if (points.isEmpty()) return null

    val durationSeconds = parsed.activityDurationSec ?: points.durationFromTimestampsSeconds()
    val recordedPoints = points.toRecordedTracePoints()
    val lastPoint = points.lastOrNull()
    val averageSpeedMps =
        durationSeconds
            ?.takeIf { it > 0.0 }
            ?.let { profile.totalDistance / it }
    val calorieEstimate =
        if (recordedPoints.size >= 2) {
            estimateRecordingCalories(
                points = recordedPoints,
                userWeightKg = profileContext.userWeightKg,
                backpackWeightKg = profileContext.backpackWeightKg,
                bikeWeightKg = profileContext.bikeWeightKg,
                activityProfile =
                    parsed.activitySummary?.activityProfile?.resolvedActivityProfile()
                        ?: profileContext.activityProfile,
            )
        } else {
            RecordingCalorieEstimate()
        }

    return RecordingDashboardSnapshot(
        activityProfile =
            parsed.activitySummary?.activityProfile?.resolvedActivityProfile() ?: profileContext.activityProfile,
        durationSeconds = durationSeconds ?: 0.0,
        totalDurationSeconds = durationSeconds ?: 0.0,
        distanceMeters = profile.totalDistance,
        elevationGainMeters = profile.totalAscent,
        elevationLossMeters = profile.totalDescent,
        currentElevationMeters = lastPoint?.elevation,
        currentSpeedMps = lastPoint?.speedMps ?: points.lastSegmentSpeedMps(),
        averageSpeedMps = averageSpeedMps,
        fastestSpeedMps = points.fastestContinuousSegmentSpeedMps(),
        gpsAccuracyMeters = points.lastMappedNotNull { it.accuracyMeters },
        pointCount = points.size,
        gpsActiveDurationSeconds = durationSeconds ?: 0.0,
        recordingGapCount = 0,
        recordingMaxGapSeconds = 0.0,
        userWeightKg = profileContext.userWeightKg,
        backpackWeightKg = profileContext.backpackWeightKg,
        calorieEstimate = calorieEstimate,
        heartRateBpm = points.lastMappedNotNull { it.heartRateBpm },
        averageHeartRateBpm = points.averageHeartRateBpm(),
        maxHeartRateBpm = points.maxHeartRateBpm(),
        stepCount = points.lastMappedNotNull { it.stepCount },
        cadenceSpm = points.lastMappedNotNull { it.cadenceSpm },
        averageCadenceSpm = points.averageCadenceSpm(),
        maxCadenceSpm = points.maxCadenceSpm(),
        powerWatts = points.lastMappedNotNull { it.powerWatts },
        averagePowerWatts = points.averagePowerWatts(),
        maxPowerWatts = points.maxPowerWatts(),
        powerFromBluetooth = points.lastMappedNotNull { it.powerWatts } != null,
        barometricPressureHpa = points.lastMappedNotNull { it.barometricPressureHpa },
        hasElevationData = hasElevationData,
    )
}

private fun GpxActivitySummary.toRecordingDashboardSnapshot(
    fallbackProfile: TrackProfile,
    fallbackPoints: List<TrackPoint>,
    fallbackDurationSeconds: Double?,
    profileContext: SavedActivityProfileContext,
): RecordingDashboardSnapshot {
    val lastPoint = fallbackPoints.lastOrNull()
    val duration = durationSeconds ?: fallbackDurationSeconds ?: 0.0
    val distance = distanceMeters ?: fallbackProfile.totalDistance
    val fallbackHasElevationData = fallbackPoints.hasElevationData()
    val shouldUseRecoveredElevation =
        fallbackHasElevationData &&
            currentElevationMeters == null &&
            (elevationGainMeters == null || elevationGainMeters == 0.0) &&
            (elevationLossMeters == null || elevationLossMeters == 0.0)
    val recoveredCalories =
        if (shouldUseRecoveredElevation) {
            val recordedPoints = fallbackPoints.toRecordedTracePoints()
            estimateRecordingCalories(
                points = recordedPoints,
                userWeightKg = profileContext.userWeightKg,
                backpackWeightKg = profileContext.backpackWeightKg,
                bikeWeightKg = profileContext.bikeWeightKg,
                activityProfile = activityProfile.resolvedActivityProfile(),
            )
        } else {
            null
        }
    return RecordingDashboardSnapshot(
        activityProfile = activityProfile.resolvedActivityProfile(),
        durationSeconds = duration,
        totalDurationSeconds = totalDurationSeconds ?: duration,
        distanceMeters = distance,
        elevationGainMeters =
            if (shouldUseRecoveredElevation) {
                fallbackProfile.totalAscent
            } else {
                elevationGainMeters ?: fallbackProfile.totalAscent
            },
        elevationLossMeters =
            if (shouldUseRecoveredElevation) {
                fallbackProfile.totalDescent
            } else {
                elevationLossMeters ?: fallbackProfile.totalDescent
            },
        currentElevationMeters = currentElevationMeters ?: lastPoint?.elevation,
        currentSpeedMps = currentSpeedMps ?: lastPoint?.speedMps ?: fallbackPoints.lastSegmentSpeedMps(),
        averageSpeedMps =
            averageSpeedMps
                ?: duration
                    .takeIf { it > 0.0 }
                    ?.let { distance / it },
        fastestSpeedMps =
            resolveImportedFastestSpeedMps(
                recomputedSpeedMps = fallbackPoints.fastestContinuousSegmentSpeedMps(),
                persistedSpeedMps = fastestSpeedMps,
                persistedMethod = fastestSpeedMethod,
            ),
        gpsAccuracyMeters = gpsAccuracyMeters ?: fallbackPoints.lastMappedNotNull { it.accuracyMeters },
        pointCount = pointCount ?: fallbackPoints.size,
        gpsActiveDurationSeconds = gpsActiveDurationSeconds ?: duration,
        recordingGapCount = recordingGapCount ?: 0,
        recordingMaxGapSeconds = recordingMaxGapSeconds ?: 0.0,
        userWeightKg = profileContext.userWeightKg,
        backpackWeightKg = profileContext.backpackWeightKg,
        calorieEstimate =
            recoveredCalories
                ?: RecordingCalorieEstimate(
                    grossKcal = caloriesGrossKcal ?: 0.0,
                    activeKcal = caloriesActiveKcal ?: 0.0,
                    restingKcal = caloriesRestingKcal ?: 0.0,
                    model = calorieModel ?: defaultCalorieModelForActivityProfile(activityProfile),
                    cyclingMechanicalKj = cyclingMechanicalKj ?: 0.0,
                    cyclingPowerSampleSegments = cyclingPowerSampleSegments ?: 0,
                    cyclingPhysicsSegments = cyclingPhysicsSegments ?: 0,
                ),
        heartRateBpm = fallbackPoints.lastMappedNotNull { it.heartRateBpm },
        averageHeartRateBpm =
            resolveImportedSensorAverage(
                averageHeartRateBpm,
                heartRateAverageMethod,
                heartRateBpm ?: fallbackPoints.averageHeartRateBpm(),
            ),
        heartRateCoveredSeconds = heartRateCoveredSeconds,
        maxHeartRateBpm =
            resolveImportedSensorAverage(
                maxHeartRateBpm,
                heartRateAverageMethod,
                fallbackPoints.maxHeartRateBpm() ?: heartRateBpm,
            ),
        stepCount = stepCount ?: fallbackPoints.lastMappedNotNull { it.stepCount },
        cadenceSpm = cadenceSpm ?: fallbackPoints.lastMappedNotNull { it.cadenceSpm },
        averageCadenceSpm =
            resolveImportedSensorAverage(
                averageCadenceSpm,
                cadenceAverageMethod,
                fallbackPoints.averageCadenceSpm(),
            ),
        maxCadenceSpm = maxCadenceSpm ?: fallbackPoints.maxCadenceSpm() ?: cadenceSpm,
        powerWatts = powerWatts ?: fallbackPoints.lastMappedNotNull { it.powerWatts },
        averagePowerWatts = averagePowerWatts ?: fallbackPoints.averagePowerWatts(),
        maxPowerWatts = maxPowerWatts ?: fallbackPoints.maxPowerWatts() ?: powerWatts,
        powerFromBluetooth = (powerWatts ?: fallbackPoints.lastMappedNotNull { it.powerWatts }) != null,
        barometricPressureHpa =
            barometricPressureHpa ?: fallbackPoints.lastMappedNotNull { it.barometricPressureHpa },
        hasElevationData = fallbackHasElevationData || currentElevationMeters != null,
    )
}

internal fun RecordingDashboardSnapshot.withRecoveredElevationIfAvailable(
    profile: TrackProfile,
    profileContext: SavedActivityProfileContext,
): RecordingDashboardSnapshot {
    if (hasElevationData || !profile.points.hasElevationData()) return this
    val recoveredCalories =
        estimateRecordingCalories(
            points = profile.points.toRecordedTracePoints(),
            userWeightKg = userWeightKg,
            backpackWeightKg = backpackWeightKg,
            bikeWeightKg = profileContext.bikeWeightKg,
            activityProfile = calorieEstimate.model.activityProfileFromCalorieModel(),
        )
    return copy(
        elevationGainMeters = profile.totalAscent,
        elevationLossMeters = profile.totalDescent,
        currentElevationMeters = profile.points.lastMappedNotNull { it.elevation },
        calorieEstimate = recoveredCalories,
        hasElevationData = true,
    )
}

internal inline fun <T, R : Any> List<T>.lastMappedNotNull(transform: (T) -> R?): R? {
    for (index in lastIndex downTo 0) {
        transform(this[index])?.let { return it }
    }
    return null
}

private fun List<TrackPoint>.toRecordedTracePoints(): List<RecordedTracePoint> =
    mapNotNull { point ->
        val timeMillis = point.timeMillis ?: return@mapNotNull null
        RecordedTracePoint(
            latLong = point.latLong,
            elevationMeters = point.elevation,
            timeMillis = timeMillis,
            accuracyMeters = point.accuracyMeters,
            effectiveAccuracyMeters = point.effectiveAccuracyMeters ?: point.accuracyMeters,
            accuracyInterpretation = point.accuracyInterpretation ?: RECORDING_ACCURACY_INTERPRETATION_RAW,
            speedMps = point.speedMps,
            startsNewSegment = point.startsNewSegment,
            segmentStartReason = point.segmentStartReason,
            gapDistanceMeters = point.gapDistanceMeters,
            heartRateBpm = point.heartRateBpm,
            stepCount = point.stepCount,
            cadenceSpm = point.cadenceSpm,
            powerWatts = point.powerWatts,
            barometricPressureHpa = point.barometricPressureHpa,
        )
    }

internal fun String?.resolvedActivityProfile(): String =
    when (this) {
        SettingsRepository.ACTIVITY_PROFILE_BIKE -> SettingsRepository.ACTIVITY_PROFILE_BIKE
        SettingsRepository.ACTIVITY_PROFILE_HIKE,
        SettingsRepository.ACTIVITY_PROFILE_WALK_HIKE,
        -> SettingsRepository.ACTIVITY_PROFILE_HIKE
        null -> SettingsRepository.DEFAULT_ACTIVITY_PROFILE
        else -> SettingsRepository.DEFAULT_ACTIVITY_PROFILE
    }

private fun String?.activityProfileFromCalorieModel(): String =
    if (this?.startsWith("cycling_", ignoreCase = true) == true) {
        SettingsRepository.ACTIVITY_PROFILE_BIKE
    } else {
        SettingsRepository.DEFAULT_ACTIVITY_PROFILE
    }

private fun defaultCalorieModelForActivityProfile(activityProfile: String?): String =
    if (activityProfile.resolvedActivityProfile() == SettingsRepository.ACTIVITY_PROFILE_BIKE) {
        "cycling_physics_fallback_v1"
    } else {
        "pandolf_santee_segment_v2"
    }

/** The activity profile and weights used to estimate calories when a saved activity has no stored summary. */
internal data class SavedActivityProfileContext(
    val activityProfile: String,
    val userWeightKg: Float,
    val backpackWeightKg: Float,
    val bikeWeightKg: Float,
)
