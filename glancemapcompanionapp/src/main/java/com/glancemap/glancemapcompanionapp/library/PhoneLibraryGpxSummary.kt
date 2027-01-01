package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.toTrailPacingConfig
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.trailcore.profile.buildTrailRouteProfile

internal data class PhoneLibraryGpxSummary(
    val distanceMeters: Double,
    val ascentMeters: Double?,
    val descentMeters: Double?,
    val durationSeconds: Double?,
    val estimated: Boolean,
    /** What a recording was recorded as (`gmap:activityProfile`); null for a planned GPX. */
    val activityProfile: String? = null,
)

internal fun phoneLibraryGpxSummary(
    parsed: ParsedCompanionRoute,
    settings: PhoneMapGpxSettings,
    activity: PhoneActivityProfile,
): PhoneLibraryGpxSummary {
    val points = parsed.points
    val profile = buildTrailRouteProfile(points, settings.toTrailPacingConfig(points, activity))
    val hasElevation =
        points.zipWithNext().any { (from, to) ->
            !to.startsNewSegment && from.elevationMeters != null && to.elevationMeters != null
        }
    val recording = parsed.activityStatistics
    val duration =
        if (recording == null) {
            profile.estimatedDurationSeconds
        } else {
            recording.durationSeconds ?: recording.totalDurationSeconds
        }
    return PhoneLibraryGpxSummary(
        distanceMeters = profile.totalDistanceMeters,
        ascentMeters = profile.totalAscentMeters.takeIf { hasElevation },
        descentMeters = profile.totalDescentMeters.takeIf { hasElevation },
        durationSeconds = duration?.takeIf { it > 0.0 },
        estimated = recording == null,
        activityProfile = recording?.activityProfile,
    )
}

/** The pacing a Library Hike | Bike stands for. */
internal fun PhoneLibraryActivity.pacing(): PhoneActivityProfile =
    when (this) {
        PhoneLibraryActivity.HIKE -> PhoneActivityProfile.HIKE
        PhoneLibraryActivity.BIKE -> PhoneActivityProfile.BIKE
    }

/** The Library Hike | Bike a route made with this pacing is saved under. */
internal fun PhoneActivityProfile.libraryActivity(): PhoneLibraryActivity =
    when (this) {
        PhoneActivityProfile.HIKE -> PhoneLibraryActivity.HIKE
        PhoneActivityProfile.BIKE -> PhoneLibraryActivity.BIKE
    }
