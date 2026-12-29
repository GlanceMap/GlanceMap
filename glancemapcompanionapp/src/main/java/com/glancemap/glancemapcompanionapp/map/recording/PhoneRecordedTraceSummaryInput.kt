package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.recording.*

/** What the service knows when a recording is saved; the summary is computed from it alone. */
internal data class PhoneRecordedTraceSummaryInput(
    val state: PhoneRecordingUiState,
    val points: List<RecordingPoint>,
    val profile: PhoneActivityProfile,
    val settings: PhoneRecordingSettings,
    val gpsActiveDurationMillis: Long,
    val sessionStepCount: Int?,
    val elevationDiagnostics: RecordingSmartElevationDiagnostics,
    val generalSettings: PhoneGeneralSettings,
    val nowMillis: Long,
    /** The linked strap's time-weighted heart rate for this recording; null without strap readings. */
    val heartRate: RecordingHeartRateSummary? = PhoneExternalHeartRate.summary(state.session.generation, nowMillis),
)

@Suppress("LongMethod", "NestedBlockDepth")
internal fun buildPhoneRecordedTraceSummary(input: PhoneRecordedTraceSummaryInput): RecordedTraceSummary {
    val state = input.state
    val points = input.points
    val profile = input.profile
    val settings = input.settings
    val gpsActiveDurationMillis = input.gpsActiveDurationMillis
    val sessionStepCount = input.sessionStepCount
    val segmentLengths =
        DoubleArray((points.size - 1).coerceAtLeast(0)) { index ->
            recordingStepDistanceMeters(points[index], points[index + 1])
        }
    val cumulativeDistances = DoubleArray(points.size)
    for (index in 1 until points.size) {
        cumulativeDistances[index] = cumulativeDistances[index - 1] + segmentLengths[index - 1]
    }
    val (ascent, descent) =
        buildRecordingElevationProfileCumulative(
            points = points.map { RecordingElevationProfilePoint(it.elevationMeters, it.startsNewSegment) },
            segmentLengths = segmentLengths,
            cumulativeDistances = cumulativeDistances,
        )
    val now = input.nowMillis
    val activeDurationMillis = state.session.elapsedMillis(now)
    val totalDurationMillis = (now - (state.session.startedAtMillis ?: now)).coerceAtLeast(0L)
    val elevationDiagnostics = input.elevationDiagnostics
    val generalSettings = input.generalSettings
    val calories =
        estimateRecordingCalories(
            points = points,
            userWeightKg = generalSettings.userWeightKg,
            backpackWeightKg = generalSettings.backpackWeightKg,
            luggageWeightKg = generalSettings.luggageWeightKg,
            bikeWeightKg = generalSettings.bikeWeightKg,
            activityProfile = profile.storageValue,
        )
    return RecordedTraceSummary(
        activityProfile = profile.storageValue,
        durationSeconds = activeDurationMillis / 1_000.0,
        totalDurationSeconds = totalDurationMillis / 1_000.0,
        distanceMeters = state.distanceMeters,
        elevationGainMeters = ascent.lastOrNull() ?: 0.0,
        elevationLossMeters = descent.lastOrNull() ?: 0.0,
        currentElevationMeters = points.lastOrNull()?.elevationMeters,
        currentSpeedMps = points.lastOrNull()?.speedMps,
        averageSpeedMps =
            (state.distanceMeters / (activeDurationMillis / 1_000.0)).takeIf { activeDurationMillis > 0L },
        fastestSpeedMps = points.fastestRecordingPointSegmentSpeedMps(),
        fastestSpeedMethod = FASTEST_SPEED_METHOD_CONTINUOUS_SEGMENT_GEOMETRY_V2,
        gpsAccuracyMeters = points.lastOrNull()?.accuracyMeters,
        pointCount = points.size,
        gpsActiveDurationSeconds = gpsActiveDurationMillis / 1_000.0,
        recordingGapCount =
            points.count { point -> point.segmentStartReason == RecordingSegmentStartReason.GPS_GAP },
        recordingMaxGapSeconds =
            points.zipWithNext().maxOfOrNull { (previous, current) ->
                if (current.segmentStartReason == RecordingSegmentStartReason.GPS_GAP) {
                    (current.timeMillis - previous.timeMillis).coerceAtLeast(0L) / 1_000.0
                } else {
                    0.0
                }
            } ?: 0.0,
        caloriesGrossKcal = calories.grossKcal,
        caloriesActiveKcal = calories.activeKcal,
        caloriesRestingKcal = calories.restingKcal,
        calorieModel = calories.model,
        cyclingMechanicalKj = calories.cyclingMechanicalKj,
        cyclingPowerSampleSegments = calories.cyclingPowerSampleSegments,
        cyclingPhysicsSegments = calories.cyclingPhysicsSegments,
        heartRateBpm = points.lastOrNull()?.heartRateBpm,
        averageHeartRateBpm = input.heartRate?.averageBpm,
        maxHeartRateBpm = input.heartRate?.maxBpm,
        heartRateCoveredSeconds = input.heartRate?.coveredMillis?.let { it / 1_000.0 },
        stepCount = sessionStepCount,
        cadenceSpm = null,
        averageCadenceSpm =
            if (profile != PhoneActivityProfile.BIKE) {
                averageWalkingCadence(sessionStepCount, activeDurationMillis)
            } else {
                null
            },
        cadenceAverageMethod = if (profile != PhoneActivityProfile.BIKE) "active_time_steps_v1" else null,
        maxCadenceSpm = null,
        powerWatts = null,
        averagePowerWatts = null,
        maxPowerWatts = null,
        barometricPressureHpa = elevationDiagnostics.pressure.lastFilteredPressureHpa,
        recordingTrackSmoothingMode = settings.smoothingMode(profile),
        recordingDistanceSource = RecordingSettings.RECORDING_SENSOR_SOURCE_PHONE_GPS,
        recordingTrackFilterVersion = com.glancemap.trailcore.recording.RECORDING_TRACK_FILTER_VERSION,
        recordingElevationFilterVersion = com.glancemap.trailcore.recording.RECORDING_ELEVATION_FILTER_VERSION,
        smartElevationPressurePointCount = elevationDiagnostics.pressureDeltaCount,
        smartElevationDemAnchorPointCount = elevationDiagnostics.demAnchorCount,
        smartElevationGpsFallbackPointCount = elevationDiagnostics.gpsAnchorCount,
    )
}
