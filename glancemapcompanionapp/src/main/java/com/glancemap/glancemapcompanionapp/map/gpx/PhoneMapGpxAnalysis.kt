package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.profile.buildTrailRouteProfile

internal data class PhoneMapGpxElevationSample(
    val distanceMeters: Double,
    val elevationMeters: Double,
    val cumulativeAscentMeters: Double,
    val cumulativeDescentMeters: Double,
    val cumulativeDurationSeconds: Double,
    val segmentIndex: Int = 0,
    val startsNewSegment: Boolean = false,
)

internal data class PhoneMapGpxAnalysis(
    val pointCount: Int,
    val totalDistanceMeters: Double,
    val totalAscentMeters: Double,
    val totalDescentMeters: Double,
    val estimatedDurationSeconds: Double,
    val flatSpeedMetersPerSecond: Double,
    val samples: List<PhoneMapGpxElevationSample>,
    val minElevationMeters: Double?,
    val maxElevationMeters: Double?,
)

internal fun buildPhoneMapGpxAnalysis(
    item: PhoneMapGpxItem,
    settings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
    maxSamples: Int = MAX_PHONE_MAP_GPX_ANALYSIS_SAMPLES,
): PhoneMapGpxAnalysis {
    require(maxSamples > 0) { "The elevation profile sample limit must be positive." }

    val points = item.track.points
    val pacing = settings.toTrailPacingConfig(points, generalSettings)
    val profile = buildTrailRouteProfile(points, pacing)
    var segmentIndex = 0
    val rawSamples =
        profile.points.mapIndexedNotNull { index, point ->
            if (index > 0 && point.startsNewSegment) segmentIndex += 1
            val elevation = point.elevationMeters ?: return@mapIndexedNotNull null
            PhoneMapGpxElevationSample(
                distanceMeters = profile.cumulativeDistanceMeters[index],
                elevationMeters = elevation,
                cumulativeAscentMeters = profile.cumulativeAscentMeters[index],
                cumulativeDescentMeters = profile.cumulativeDescentMeters[index],
                cumulativeDurationSeconds = profile.cumulativeEstimatedDurationSeconds[index],
                segmentIndex = segmentIndex,
            )
        }
    val sampled = rawSamples.downsamplePhoneMapGpxAnalysis(maxSamples)
    val samples =
        sampled.mapIndexed { index, sample ->
            sample.copy(startsNewSegment = index > 0 && sample.segmentIndex != sampled[index - 1].segmentIndex)
        }
    return PhoneMapGpxAnalysis(
        pointCount = points.size,
        totalDistanceMeters = profile.totalDistanceMeters,
        totalAscentMeters = profile.totalAscentMeters,
        totalDescentMeters = profile.totalDescentMeters,
        estimatedDurationSeconds = profile.estimatedDurationSeconds,
        flatSpeedMetersPerSecond = pacing.flatSpeedMetersPerSecond,
        samples = samples,
        minElevationMeters = samples.minOfOrNull(PhoneMapGpxElevationSample::elevationMeters),
        maxElevationMeters = samples.maxOfOrNull(PhoneMapGpxElevationSample::elevationMeters),
    )
}

private fun List<PhoneMapGpxElevationSample>.downsamplePhoneMapGpxAnalysis(
    maxSamples: Int,
): List<PhoneMapGpxElevationSample> =
    when {
        size <= maxSamples -> this
        maxSamples == 1 -> listOf(first())
        else -> {
            val step = lastIndex.toDouble() / (maxSamples - 1).toDouble()
            List(maxSamples) { index -> this[(index * step).toInt().coerceIn(0, lastIndex)] }
        }
    }

private const val MAX_PHONE_MAP_GPX_ANALYSIS_SAMPLES = 120
