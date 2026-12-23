package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlin.math.abs
import kotlin.math.roundToInt

/** The part of the map a search is for: its centre and half its width. */
internal data class TrailMapView(
    val center: GeoPoint,
    val radiusMeters: Double,
    /** How much ground one dp of the screen covers; 0 when it is not known. */
    val metersPerDp: Double = 0.0,
) {
    /** Too many trails to list or draw, and mostly long-distance ones. */
    val isTooLarge: Boolean
        get() = radiusMeters > MAX_VIEW_RADIUS_METERS

    /** A little more than the map shows, so a small move needs no new request. */
    fun query(): TrailDiscoveryQuery {
        val radius = (radiusMeters * SEARCH_MARGIN).roundToInt()
        return TrailDiscoveryQuery(center, radius.coerceIn(MIN_DISCOVERY_RADIUS_METERS, MAX_DISCOVERY_RADIUS_METERS))
    }

    companion object {
        const val MAX_VIEW_RADIUS_METERS = 15000.0
        private const val SEARCH_MARGIN = 1.3
    }
}

/** A search result and its simplified line. */
internal data class FoundTrail(
    val trail: PublishedTrail,
    val lines: TrailLines = emptyList(),
    /** What the simplified line tells about the trail's ends; null when they are outside the searched area. */
    val ends: TrailEnds? = null,
)

internal data class TrailSearchResult(
    val trails: List<FoundTrail> = emptyList(),
    /** False when the area has more trails than the provider lists, so another part of it needs its own search. */
    val complete: Boolean = true,
    /** Sources that were asked and did not answer. */
    val failed: Set<TrailOrigin> = emptySet(),
)

/** A trail in the list, with how far it passes from the middle of the map. */
internal data class NearbyTrail(
    val trail: PublishedTrail,
    val lines: TrailLines = emptyList(),
    val metersAway: Double? = null,
    val ends: TrailEnds? = null,
)

/** Where the trail starts and finishes: from its whole line once that was read, before that from the search. */
internal fun NearbyTrail.endsWith(summary: TrailSummary?): TrailEnds? = summary?.ends ?: ends

/** The last search, reused for every map view it can answer. */
internal class TrailSearch(
    private val view: TrailMapView,
    private val result: TrailSearchResult,
    /** The sources that have trails here, asked or not. */
    private val covering: Set<TrailOrigin> = setOf(TrailOrigin.OPEN_STREET_MAP),
    /** Those that could be downloaded for it. */
    private val offers: Set<TrailOrigin> = emptySet(),
) {
    private val query = view.query()

    fun covers(next: TrailMapView): Boolean {
        val eastWest = haversineDistanceMeters(query.center, GeoPoint(query.center.latitude, next.center.longitude))
        val northSouth = abs(next.center.latitude - query.center.latitude) * METERS_PER_LATITUDE_DEGREE
        val moved = maxOf(eastWest, northSouth)
        val inside = moved + next.radiusMeters <= query.radiusMeters
        // A crowded area only lists the trails nearest its centre, so a real move or zoom asks again.
        val near = moved <= next.radiusMeters * CROWDED_MOVE && next.radiusMeters >= view.radiusMeters * CROWDED_ZOOM
        return inside && (result.complete || near)
    }

    /** The trails the map shows: named ones first, nearest first. Without a line a trail is kept, after the others. */
    fun trailsIn(next: TrailMapView): List<NearbyTrail> =
        result.trails
            .map { NearbyTrail(it.trail, it.lines, it.lines.metersFrom(next.center), it.ends) }
            .filter { it.metersAway == null || it.metersAway <= next.radiusMeters * VISIBLE_REACH }
            .sortedWith(compareBy({ !it.trail.named }, { it.metersAway ?: Double.MAX_VALUE }))
            .take(DISCOVERY_RESULT_LIMIT)

    fun shownIn(next: TrailMapView): TrailResultsState {
        val trails = trailsIn(next)
        return TrailResultsState(
            trails,
            loading = false,
            origins = covering,
            failed = result.failed,
            offers = offers,
        )
    }

    private companion object {
        const val METERS_PER_LATITUDE_DEGREE = 111195.0
        const val CROWDED_MOVE = 0.3
        const val CROWDED_ZOOM = 0.7

        /** The map's corners are farther from its centre than its sides. */
        const val VISIBLE_REACH = 1.2
    }
}
