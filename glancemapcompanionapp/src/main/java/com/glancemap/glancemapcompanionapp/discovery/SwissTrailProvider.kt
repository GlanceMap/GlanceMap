package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint

/** The most routes asked for at once; a full answer is about 2.5 MB before compression. */
internal const val SWISS_LIST_LIMIT = 60
private const val SWISS_AREA_STEPS = 3
private const val DRAWN_LINE_ERROR_METERS = 10.0

/**
 * "Wanderland Schweiz", the signed routes of SchweizMobil, from the Swiss federal geoportal. A long route comes as its
 * stages, each a walk of its own. The search already brings whole lines, so only the heights need another request.
 */
internal class SwissTrailProvider(
    private val http: TrailDiscoveryHttp,
    /** The language of the pages that trails link to. */
    private val language: String,
) : PublishedTrailProvider {
    private val lines = SwissTrailLines()

    override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
        val first = listing(query)
        val complete = first.size < SWISS_LIST_LIMIT
        val trails = if (complete) first else withCloserLists(query, first)
        return TrailSearchResult(trails.map { it.found() }, complete)
    }

    /**
     * The routes come in the order of their numbers, so a full list misses any of them. The area is then asked again
     * closer to the centre, and those come first, as for the other source.
     */
    private suspend fun withCloserLists(
        query: TrailDiscoveryQuery,
        first: List<SwissTrail>,
    ): List<SwissTrail> {
        var latest = first
        var found = first
        var radius = query.radiusMeters / 2
        repeat(SWISS_AREA_STEPS - 1) {
            if (latest.size >= SWISS_LIST_LIMIT && radius >= MIN_DISCOVERY_RADIUS_METERS) {
                latest = optionalTrailRequest { listing(query.copy(radiusMeters = radius)) }.orEmpty()
                found = latest + found
                radius /= 2
            }
        }
        return found.distinctBy { it.trail.id }
    }

    private suspend fun listing(query: TrailDiscoveryQuery): List<SwissTrail> {
        val trails = parseSwissTrails(http.read(swissSearchRequest(query)), language)
        trails.forEach { lines[it.trail.id] = it.pieces }
        return trails
    }

    override suspend fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ): PublishedTrail {
        val pieces = lines[trail.id] ?: readPieces(trail)
        val levels = if (heights) optionalTrailRequest { heightsAlong(pieces.flatten()) } else null
        var index = 0
        val points =
            pieces.flatMapIndexed { piece, line ->
                line.mapIndexed { at, point ->
                    TrailPoint(point, levels?.get(index++), startsNewSegment = piece > 0 && at == 0)
                }
            }
        return trail.copy(
            geometry = if (levels == null) points else withoutElevationNoise(points),
            geometryComplete = true,
            hasGaps = points.hasTrailGaps(),
        )
    }

    /** Only when the search that found the trail is long gone. */
    private suspend fun readPieces(trail: PublishedTrail): TrailLines =
        parseSwissTrail(http.read(swissTrailRequest(trail.source.trailId)), language)
            .pieces
            .also { lines[trail.id] = it }

    private suspend fun heightsAlong(line: List<GeoPoint>): List<Double> {
        val sampled = SwissHeightSamples(line)
        return sampled.heights(http.read(swissHeightsRequest(sampled.points)))
    }

    private fun SwissTrail.found(): FoundTrail {
        val line = pieces.singleOrNull()
        val ends =
            line?.let {
                val length = it.zipWithNext(::haversineDistanceMeters).sum()
                TrailEnds(it.first(), it.last(), isTrailLoop(it.first(), it.last(), length))
            }
        return FoundTrail(trail, pieces.map { it.simplified(DRAWN_LINE_ERROR_METERS) }, ends)
    }
}

/** The whole lines of recent searches, packed, as they hold up to 4,000 points each. The oldest ones go first. */
private class SwissTrailLines {
    private val kept = linkedMapOf<String, List<IntArray>>()

    @Synchronized
    operator fun get(id: String): TrailLines? =
        kept[id]?.map { line ->
            List(line.size / 2) { GeoPoint(line[2 * it] / PACKED_DEGREE, line[2 * it + 1] / PACKED_DEGREE) }
        }

    @Synchronized
    operator fun set(
        id: String,
        pieces: TrailLines,
    ) {
        kept.remove(id)
        kept[id] =
            pieces.map { line ->
                IntArray(line.size * 2) { at ->
                    val point = line[at / 2]
                    Math.round((if (at % 2 == 0) point.latitude else point.longitude) * PACKED_DEGREE).toInt()
                }
            }
        if (kept.size > LIMIT) kept.remove(kept.keys.first())
    }

    private companion object {
        const val LIMIT = 200

        /** The provider gives six decimals. */
        const val PACKED_DEGREE = 1e6
    }
}
