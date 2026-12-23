package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile

/** Who publishes a trail, and the credit its data needs. */
internal data class TrailSource(
    val name: String,
    val trailId: String,
    val url: String,
    val attribution: String,
    val license: String,
    val publisherName: String? = null,
    val origin: TrailOrigin = TrailOrigin.OPEN_STREET_MAP,
)

/**
 * One published trail. A search result has no [geometry] yet; it comes with the details, where segment boundaries
 * survive the map, the analysis and the saved GPX.
 */
internal data class PublishedTrail(
    val id: String,
    val title: String,
    val source: TrailSource,
    /** False for a line its mappers gave no name, number or places; [title] then only says so. */
    val named: Boolean = true,
    /** An international or national trail: far longer than a walk, so its length is not worth a large download. */
    val longDistance: Boolean = false,
    /** One of the walks a longer signed route is made of. */
    val isStage: Boolean = false,
    val sign: TrailSign? = null,
    val signDescription: String = "",
    val description: String = "",
    val geometry: List<TrailPoint> = emptyList(),
    val geometryComplete: Boolean = false,
    val difficulty: TrailDifficulty? = null,
    val surfaces: List<TrailSurfaceShare> = emptyList(),
    /** Rides the published trail includes; [geometry] holds only what is walked. */
    val transport: Set<TrailTransport> = emptySet(),
    /** Part of the trail is missing from [geometry], other than a ride in [transport]. */
    val hasGaps: Boolean = geometry.hasTrailGaps(),
    /** Its length where that was measured on a finer line than [geometry]. */
    val measuredMeters: Double? = null,
) {
    val profile = geometry.takeIf { geometryComplete && it.size >= 2 }?.let { buildTrailRouteProfile(it) }
    val canSave: Boolean
        get() = profile != null && profile.totalDistanceMeters > 0.0
    val distanceMeters: Double?
        get() = profile?.let { measuredMeters ?: it.totalDistanceMeters }
    val hasElevation: Boolean
        get() = geometry.isNotEmpty() && geometry.all { it.elevationMeters != null }

    /** Walking time depends on the climb, so both are shown together or not at all. */
    val hasReliableClimb: Boolean
        get() = canSave && hasElevation && !hasGaps

    /** Null before the whole line is known. */
    val ends: TrailEnds?
        get() {
            val length = distanceMeters?.takeIf { canSave } ?: return null
            val start = geometry.first().location
            val finish = geometry.last().location
            val whole = !hasGaps && transport.isEmpty()
            return TrailEnds(start, finish, if (whole) isTrailLoop(start, finish, length) else null)
        }

    /** The walk ends where it starts; null when a missing part or a ride leaves that open. */
    val isLoop: Boolean?
        get() = ends?.isLoop
}

internal const val MIN_DISCOVERY_RADIUS_METERS = 1000
internal const val MAX_DISCOVERY_RADIUS_METERS = 25000

internal data class TrailDiscoveryQuery(
    val center: GeoPoint,
    val radiusMeters: Int = 10000,
    /** The sources to ask; the same area with other sources is another search. */
    val origins: Set<TrailOrigin> = setOf(TrailOrigin.OPEN_STREET_MAP),
) {
    init {
        require(radiusMeters in MIN_DISCOVERY_RADIUS_METERS..MAX_DISCOVERY_RADIUS_METERS)
    }
}
