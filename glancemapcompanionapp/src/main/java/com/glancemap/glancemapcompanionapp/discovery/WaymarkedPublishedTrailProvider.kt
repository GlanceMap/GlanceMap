package com.glancemap.glancemapcompanionapp.discovery

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request

/** The most trails the provider lists for one area, most important networks first. */
internal const val WAYMARKED_LIST_LIMIT = 100
private const val WAYMARKED_AREA_STEPS = 3
private const val OPTIONAL_REQUEST_TIMEOUT_MILLIS = 10_000L

internal class WaymarkedPublishedTrailProvider(
    private val http: TrailDiscoveryHttp,
) : PublishedTrailProvider {
    override val provider = TrailProvider.WAYMARKED_TRAILS

    /** Named trails first, nearest first. Lines without a name are mostly loose sections of a larger network. */
    override suspend fun discover(query: TrailDiscoveryQuery): List<PublishedTrail> {
        val found = listed(query)
        val distances = if (found.size > 1) distances(query, found) else emptyMap()
        return found
            .sortedWith(compareBy({ it.isUnnamedWaymarkedTrail() }, { distances[it.id] ?: Double.MAX_VALUE }))
            .take(DISCOVERY_RESULT_LIMIT)
    }

    /**
     * A full list has dropped its least important trails, which are the local ones, so a busy area is listed again
     * closer to the centre. Closer lists go first: their trails are the ones to keep.
     */
    private suspend fun listed(query: TrailDiscoveryQuery): List<PublishedTrail> {
        var latest = listing(query)
        var found = latest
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
        waymarkedDiscoveryUrls(query).flatMap { url ->
            parseWaymarkedListing(http.read(Request.Builder().url(url).build()))
        }

    /** Without the lines the trails keep the provider's order, which is better than no results. */
    private suspend fun distances(
        query: TrailDiscoveryQuery,
        trails: List<PublishedTrail>,
    ): Map<String, Double> =
        optionalTrailRequest {
            waymarkedSegmentUrls(query, trails)
                .flatMap { url ->
                    waymarkedTrailDistances(http.read(Request.Builder().url(url).build()), query.center).toList()
                }.groupBy({ it.first }, { it.second })
                .mapValues { (_, distances) -> distances.min() }
        }.orEmpty()

    override suspend fun detail(trail: PublishedTrail): PublishedTrail {
        val id = trail.sources.first { it.provider == provider }.providerTrailId
        val detail = http.read(waymarkedDetailRequest(id))
        val elevations = optionalTrailRequest { http.read(waymarkedElevationRequest(id)) }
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

private fun unnamedWaymarkedTitle(relationId: String) = "Hiking route $relationId"

private fun PublishedTrail.isUnnamedWaymarkedTrail() = title == unnamedWaymarkedTitle(sources.first().providerTrailId)

/** Trails without a name are listed by the places they link. */
private fun JsonObject.waymarkedItinerary(): String {
    val itinerary = get("itinerary")?.takeIf { it.isJsonArray } ?: return trailText("itinerary")
    return itinerary.asJsonArray
        .map { it.trailText() }
        .filter(String::isNotBlank)
        .joinToString(" – ")
}

internal fun parseWaymarkedListing(json: String): List<PublishedTrail> =
    normalizeTrailRecords(trailRecords(json, "results", WAYMARKED_LIST_LIMIT)) { record ->
        if (record.trailText("type") != "relation") return@normalizeTrailRecords null
        val id = record.trailText("id").also { require(it.toLong() > 0) }
        PublishedTrail(
            id = waymarkedTrailId(id),
            title =
                record
                    .trailText("name")
                    .ifBlank { record.waymarkedItinerary() }
                    .ifBlank { record.trailText("ref") }
                    .ifBlank { unnamedWaymarkedTitle(id) }
                    .take(200),
            sources =
                listOf(
                    TrailSource(
                        provider = TrailProvider.WAYMARKED_TRAILS,
                        providerTrailId = id,
                        sourceUrl = "https://www.openstreetmap.org/relation/$id",
                        attribution = "© OpenStreetMap contributors",
                        license = "ODbL 1.0 — https://www.openstreetmap.org/copyright",
                    ),
                ),
        )
    }

internal fun parseWaymarkedDetail(
    json: String,
    trail: PublishedTrail,
    elevationJson: String? = null,
): PublishedTrail {
    val root = JsonParser.parseString(json).asJsonObject
    val id = trail.sources.first { it.provider == TrailProvider.WAYMARKED_TRAILS }.providerTrailId
    require(root.trailText("type") == "relation" && root.trailText("id") == id)
    val elevations = elevationJson?.let(::parseWaymarkedElevations).orEmpty()
    val route =
        runCatching { WaymarkedGeometry(elevations).parse(root.getAsJsonObject("route")) }
            .onFailure { if (it is TrailDiscoveryException) throw it }
            .getOrNull()
    val points = route?.points.orEmpty()
    return trail.copy(
        description = root.trailText("description").ifBlank { trail.description },
        geometry = points,
        geometryComplete = points.size >= 2,
        transport = route?.transport.orEmpty(),
        hasGaps = route?.hasGaps == true,
        startLocation = points.firstOrNull()?.location,
        sources =
            trail.sources.map { source ->
                if (source.provider == TrailProvider.WAYMARKED_TRAILS) {
                    source.copy(publisherName = root.trailText("operator").ifBlank { null })
                } else {
                    source
                }
            },
    )
}
