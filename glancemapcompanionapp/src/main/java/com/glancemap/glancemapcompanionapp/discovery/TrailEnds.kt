package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters

/** Where a trail starts and finishes, as far as it is known. */
internal data class TrailEnds(
    val start: GeoPoint,
    /** Null when it lies outside the area that was read. */
    val finish: GeoPoint?,
    /** Null when it cannot be told: the finish is not known, or a piece or a ride is left out. */
    val isLoop: Boolean?,
)

/**
 * The one rule for a loop: the walk ends near its start, also compared with its length. A path of 130 m with its ends
 * 120 m apart is not a loop.
 */
internal fun isTrailLoop(
    start: GeoPoint,
    finish: GeoPoint,
    lengthMeters: Double,
): Boolean {
    val apart = haversineDistanceMeters(start, finish)
    return apart <= LOOP_END_METERS && apart <= lengthMeters * LOOP_END_SHARE
}

/**
 * The ends of a search result from its line, which the provider cuts at the edges of the searched [areas]. Null when
 * the start is not on it: the trail is in several pieces, or it enters the area from outside.
 */
internal fun TrailLines.endsWithin(areas: List<MercatorArea>): TrailEnds? {
    val line = singleOrNull() ?: return null

    fun GeoPoint.isCut() = areas.any { it.hasOnEdge(this) }
    val start = line.first()
    val finish = line.last().takeUnless { it.isCut() }
    val length = line.zipWithNext(::haversineDistanceMeters).sum()
    return if (start.isCut()) null else TrailEnds(start, finish, finish?.let { isTrailLoop(start, it, length) })
}

private const val LOOP_END_METERS = 200.0
private const val LOOP_END_SHARE = 0.1
