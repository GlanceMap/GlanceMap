package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.toTrailPacingConfig
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.profile.durationSeconds

/** The planned time of a saved route with the present settings, from its saved totals: its GPX is not read again. */
internal fun RouteLibrarySummary.estimateSeconds(
    settings: PhoneMapGpxSettings,
    activity: PhoneActivityProfile,
): Double =
    settings
        .toTrailPacingConfig(distanceMeters, activity)
        .durationSeconds(distanceMeters, elevationGainMeters, elevationLossMeters)

/** Replaces the times routes were saved with, which the speed settings may have changed since. */
internal fun List<RouteLibraryRoute>.timedWith(
    settings: PhoneMapGpxSettings,
    /** Each route's own Hike | Bike. */
    activityOf: (RouteLibraryRoute) -> PhoneActivityProfile,
): List<RouteLibraryRoute> =
    map { route ->
        if (route.isRecording) return@map route
        val seconds = route.summary.estimateSeconds(settings, activityOf(route))
        route.copy(summary = route.summary.copy(estimatedDurationSeconds = seconds))
    }
