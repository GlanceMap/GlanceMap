package com.glancemap.glancemapcompanionapp.discovery

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request

/** The most trails the provider lists for one area, most important networks first. */
internal const val WAYMARKED_LIST_LIMIT = 100
internal const val WAYMARKED_NAME = "Waymarked Trails"
private const val WAYMARKED_AREA_STEPS = 3
private const val OPTIONAL_REQUEST_TIMEOUT_MILLIS = 10_000L

internal class WaymarkedPublishedTrailProvider(
    private val http: TrailDiscoveryHttp,
    /** What a trail without any name is called, in the app's language. */
    private val unnamedTitle: String,
) : PublishedTrailProvider {
    /** The trails of an area with their lines. Without the lines the trails are still worth listing. */
    override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
        val first = listing(query)
        val complete = first.size < WAYMARKED_LIST_LIMIT
        val trails = if (complete) first else withCloserLists(query, first)
        val lines = if (trails.isEmpty()) emptyMap() else optionalTrailRequest { lines(query, trails) }.orEmpty()
        val areas = waymarkedAreas(query)
        val found =
            trails.map { trail ->
                val line = lines[trail.id].orEmpty()
                FoundTrail(trail, line, line.endsWithin(areas))
            }
        return TrailSearchResult(found, complete)
    }

    /**
     * A full list has dropped its least important trails, which are the local ones, so a busy area is listed again
     * closer to the centre. Closer lists go first: their trails are the ones to keep.
     */
    private suspend fun withCloserLists(
        query: TrailDiscoveryQuery,
        first: List<PublishedTrail>,
    ): List<PublishedTrail> {
        var latest = first
        var found = first
        var radius = query.radiusMeters / 2
        repeat(WAYMARKED_AREA_STEPS - 1) {
            if (latest.size >= WAYMARKED_LIST_LIMIT && radius >= MIN_DISCOVERY_RADIUS_METERS) {
                latest = optionalTrailRequest { listing(query.copy(radiusMeters = radius)) }.orEmpty()
                found = latest + found
                radius /= 2
            }
        }
        return found.distinctBy(PublishedTrail::id).take(WAYMARKED_LIST_LIMIT)
    }

    private suspend fun listing(query: TrailDiscoveryQuery): List<PublishedTrail> =
        waymarkedDiscoveryUrls(query)
            .flatMap { url -> parseWaymarkedListing(http.read(Request.Builder().url(url).build()), unnamedTitle) }
            .distinctBy(PublishedTrail::id)

    private suspend fun lines(
        query: TrailDiscoveryQuery,
        trails: List<PublishedTrail>,
    ): Map<String, TrailLines> =
        waymarkedSegmentUrls(query, trails)
            .flatMap { url -> parseWaymarkedLines(http.read(Request.Builder().url(url).build())).toList() }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, pieces) -> pieces.flatten() }

    override suspend fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ): PublishedTrail {
        val id = trail.source.trailId
        val detail = http.read(waymarkedDetailRequest(id))
        val elevations = if (heights) optionalTrailRequest { http.read(waymarkedElevationRequest(id)) } else null
        return parseWaymarkedDetail(detail, trail, elevations)
    }
}

/** For requests that only improve a result: a failure or a slow answer gives null instead of failing the trail. */
@Suppress("TooGenericExceptionCaught") // Any provider failure means the same here; cancellation always propagates.
private suspend fun <T> optionalTrailRequest(request: suspend () -> T): T? =
    withTimeoutOrNull(OPTIONAL_REQUEST_TIMEOUT_MILLIS) {
        try {
            request()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

internal fun waymarkedTrailId(relationId: String) = "osm:$relationId"

/** Trails without a name are listed by the places they link. */
private fun JsonObject.waymarkedItinerary(): String {
    val itinerary = get("itinerary")?.takeIf { it.isJsonArray } ?: return trailText("itinerary")
    return itinerary.asJsonArray
        .map { it.trailText() }
        .filter(String::isNotBlank)
        .joinToString(" – ")
}

private val longDistanceNetworks = setOf("INT", "NAT")

internal fun parseWaymarkedListing(
    json: String,
    unnamedTitle: String,
): List<PublishedTrail> =
    normalizeTrailRecords(trailRecords(json, "results", WAYMARKED_LIST_LIMIT)) { record ->
        if (record.trailText("type") != "relation") return@normalizeTrailRecords null
        val id = record.trailText("id").also { require(it.toLong() > 0) }
        val name =
            record
                .trailText("name")
                .ifBlank { record.waymarkedItinerary() }
                .ifBlank { record.trailText("ref") }
                .take(200)
        PublishedTrail(
            id = waymarkedTrailId(id),
            title = name.ifBlank { unnamedTitle },
            named = name.isNotBlank(),
            longDistance = record.trailText("group") in longDistanceNetworks,
            sign = record.waymarkedSign(),
            source =
                TrailSource(
                    name = WAYMARKED_NAME,
                    trailId = id,
                    url = "https://www.openstreetmap.org/relation/$id",
                    attribution = "© OpenStreetMap contributors",
                    license = "ODbL 1.0 — https://www.openstreetmap.org/copyright",
                ),
        )
    }

internal fun parseWaymarkedDetail(
    json: String,
    trail: PublishedTrail,
    elevationJson: String? = null,
): PublishedTrail {
    val root = JsonParser.parseString(json).asJsonObject
    require(root.trailText("type") == "relation" && root.trailText("id") == trail.source.trailId)
    val elevations = elevationJson?.let(::parseWaymarkedElevations).orEmpty()
    val route =
        runCatching { WaymarkedGeometry(elevations).parse(root.getAsJsonObject("route")) }
            .onFailure { if (it is TrailDiscoveryException) throw it }
            .getOrNull()
    val points = route?.points.orEmpty()
    return trail.copy(
        description = root.trailText("description").ifBlank { trail.description },
        signDescription = root.trailText("symbol_description"),
        geometry = points,
        geometryComplete = points.size >= 2,
        transport = route?.transport.orEmpty(),
        hasGaps = route?.hasGaps == true,
        difficulty = route?.difficulty,
        surfaces = route?.surfaces.orEmpty(),
        source = trail.source.copy(publisherName = root.trailText("operator").ifBlank { null }),
    )
}
