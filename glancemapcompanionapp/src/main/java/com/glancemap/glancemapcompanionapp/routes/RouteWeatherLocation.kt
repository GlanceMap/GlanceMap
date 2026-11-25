package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.abs

/**
 * Resolves a weather query to the selected route, never to the phone's background location.
 * During a matched active hike it uses the latest route distance; otherwise it uses route start.
 */
fun RouteLibraryRouteDetails.weatherLocationFor(
    activeHikeSnapshot: ActiveHikeSnapshot?,
    plannedStartDistanceMeters: Double = 0.0,
    phoneGuidanceDistanceMeters: Double? = null,
    phoneGuidancePositionLabel: String = "Current phone route position",
): WeatherForecastLocation? {
    val phoneDistance =
        phoneGuidanceDistanceMeters
            ?.takeIf(Double::isFinite)
            ?.takeIf { it in 0.0..profile.totalDistanceMeters }
    val activeDistance = activeHikeSnapshot?.matchedActiveDistanceFor(this)
    val targetDistanceMeters = phoneDistance ?: activeDistance ?: plannedStartDistanceMeters
    val label =
        when {
            phoneDistance != null -> phoneGuidancePositionLabel
            activeDistance != null -> "Current route position"
            plannedStartDistanceMeters > 0.0 -> "Planned day start"
            else -> "Route start"
        }
    return weatherLocationAt(targetDistanceMeters, label)
}

/** Resolves an explicit GPX distance to a weather location; no phone location is involved. */
fun RouteLibraryRouteDetails.weatherLocationAt(
    distanceFromStartMeters: Double,
    label: String,
): WeatherForecastLocation? {
    val point = profile.pointNearestToDistance(distanceFromStartMeters) ?: return null
    return WeatherForecastLocation(
        latitude = point.location.latitude,
        longitude = point.location.longitude,
        elevationMeters = point.elevationMeters,
        label = label,
    )
}

private fun ActiveHikeSnapshot.matchedActiveDistanceFor(
    routeDetails: RouteLibraryRouteDetails,
): Double? =
    distanceFromStartMeters?.takeIf {
        phase != ActiveHikePhase.IDLE &&
            phase != ActiveHikePhase.FINISHED &&
            routeDetails.matchesActiveHike(this)
    }

fun RouteLibraryRouteDetails.matchesActiveHike(snapshot: ActiveHikeSnapshot): Boolean {
    val activeFileName = snapshot.routeId?.fileNameOrNull()
    val sameTransferredFile = activeFileName == route.storedFileName
    val sameTitle =
        snapshot.routeTitle?.trim()?.let { title ->
            title.equals(route.displayName.trim(), ignoreCase = true) ||
                title.equals(route.metadataTitle?.trim(), ignoreCase = true)
        } == true
    return sameTransferredFile || sameTitle
}

@Suppress("ktlint:standard:function-expression-body")
private fun String.fileNameOrNull(): String? {
    return substringAfterLast('/').substringAfterLast('\\').takeIf(String::isNotBlank)
}

private fun TrailRouteProfile.pointNearestToDistance(targetDistanceMeters: Double) =
    points.indices
        .minByOrNull { index -> abs(cumulativeDistanceMeters[index] - targetDistanceMeters) }
        ?.let(points::get)
