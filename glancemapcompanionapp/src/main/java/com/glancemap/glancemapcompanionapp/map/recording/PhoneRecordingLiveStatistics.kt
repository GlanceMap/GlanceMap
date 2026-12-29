package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.restingKcal
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import com.glancemap.trailcore.recording.RecordingElevationProfilePoint
import com.glancemap.trailcore.recording.averageWalkingCadence
import com.glancemap.trailcore.recording.buildRecordingElevationProfileCumulative
import com.glancemap.trailcore.recording.estimateRecordingCalories

internal fun phoneRecordingTrackStatistics(
    recording: PhoneRecordingUiState,
    settings: PhoneGeneralSettings,
    cache: PhoneRecordingStatisticsCache? = null,
): RecordedActivityStatistics {
    val points = recording.points
    val profile = if (recording.session.isActive) recording.activityProfile else settings.recordingActivity
    val geometry = (cache ?: PhoneRecordingStatisticsCache()).geometry(recording)
    val segmentLengths = geometry.segmentLengths
    val cumulativeDistances = geometry.cumulativeDistances
    val elevation =
        if (points.any { it.elevationMeters != null }) {
            buildRecordingElevationProfileCumulative(
                points.map { RecordingElevationProfilePoint(it.elevationMeters, it.startsNewSegment) },
                segmentLengths,
                cumulativeDistances,
            )
        } else {
            null
        }
    val calories =
        if (points.size >= 2) {
            estimateRecordingCalories(
                points = points,
                userWeightKg = settings.userWeightKg,
                backpackWeightKg = settings.backpackWeightKg,
                luggageWeightKg = settings.luggageWeightKg,
                bikeWeightKg = settings.bikeWeightKg,
                activityProfile = profile.storageValue,
            )
        } else {
            null
        }
    return RecordedActivityStatistics(
        activityProfile = profile.storageValue,
        pointCount = points.size,
        elevationGainMeters = elevation?.first?.lastOrNull(),
        elevationLossMeters = elevation?.second?.lastOrNull(),
        fastestSpeedMps = geometry.fastestSpeedMps,
        caloriesGrossKcal = calories?.grossKcal,
        caloriesActiveKcal = calories?.activeKcal,
        caloriesRestingKcal = calories?.restingKcal,
    )
}

internal fun phoneRecordingLiveStatistics(
    recording: PhoneRecordingUiState,
    track: RecordedActivityStatistics,
    nowMillis: Long,
    stepCount: Int? = null,
    heartRate: PhoneRecordingLiveHeartRate = PhoneExternalHeartRate.live.value,
): RecordedActivityStatistics {
    val strap = heartRate.takeIf { it.generation == recording.session.generation }
    val start = recording.session.startedAtMillis ?: return track
    val activeSeconds = recording.session.elapsedMillis(nowMillis) / 1_000.0
    return track.copy(
        distanceMeters = recording.distanceMeters,
        durationSeconds = activeSeconds,
        totalDurationSeconds = (nowMillis - start).coerceAtLeast(0L) / 1_000.0,
        averageSpeedMps = activeSeconds.takeIf { it > 0.0 }?.let { recording.distanceMeters / it },
        stepCount = stepCount,
        averageCadenceSpm =
            if (recording.activityProfile == PhoneActivityProfile.HIKE) {
                averageWalkingCadence(stepCount, recording.session.elapsedMillis(nowMillis))
            } else {
                null
            },
        averageHeartRateBpm = strap?.averageBpm,
        maxHeartRateBpm = strap?.maxBpm,
    )
}
