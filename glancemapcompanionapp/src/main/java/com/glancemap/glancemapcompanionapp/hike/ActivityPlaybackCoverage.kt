package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint

/** How many places along the track are checked against a map's area, start and end included. */
private const val COVERAGE_SAMPLES = 64

/** The rectangle an offline map's header says it covers. */
internal data class ActivityPlaybackMapArea(
    val minLatitude: Double,
    val minLongitude: Double,
    val maxLatitude: Double,
    val maxLongitude: Double,
) {
    fun contains(point: GeoPoint): Boolean {
        val inLatitude = point.latitude in minLatitude..maxLatitude
        return inLatitude && point.longitude in minLongitude..maxLongitude
    }
}

/**
 * False when no part of the track lies inside [area], so a 3D view on that map would draw nothing at all. A track that
 * only partly crosses the map is still flown there. The check samples the track, so a track that only clips a corner
 * of the map between two samples counts as outside.
 */
internal fun ActivityPlaybackTimeline.passesThrough(area: ActivityPlaybackMapArea): Boolean =
    (0..COVERAGE_SAMPLES).any { sample ->
        locationAt(totalDistanceMeters * sample / COVERAGE_SAMPLES)?.let(area::contains) == true
    }
