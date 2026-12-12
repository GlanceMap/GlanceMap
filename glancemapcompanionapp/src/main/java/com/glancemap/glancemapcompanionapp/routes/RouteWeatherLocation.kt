package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.weather.WeatherForecastLocation
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlin.math.abs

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

private fun TrailRouteProfile.pointNearestToDistance(targetDistanceMeters: Double) =
    points.indices
        .minByOrNull { index -> abs(cumulativeDistanceMeters[index] - targetDistanceMeters) }
        ?.let(points::get)
