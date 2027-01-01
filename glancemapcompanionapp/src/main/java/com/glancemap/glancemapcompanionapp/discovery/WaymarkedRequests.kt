package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import kotlin.math.abs
import kotlin.math.cos

private const val WAYMARKED_API = "https://hiking.waymarkedtrails.org/api/v1/"
private const val MERCATOR_MAX_LAT = 85.0511287798066

internal fun waymarkedDiscoveryUrls(query: TrailDiscoveryQuery): List<HttpUrl> {
    val limit = WAYMARKED_LIST_LIMIT.toString()
    return waymarkedAreaUrls(query, "list/by_area") { addQueryParameter("limit", limit) }
}

internal fun waymarkedSegmentUrls(
    query: TrailDiscoveryQuery,
    trails: List<PublishedTrail>,
): List<HttpUrl> {
    val relations = trails.joinToString(",") { it.source.trailId }
    return waymarkedAreaUrls(query, "list/segments") { addQueryParameter("relations", relations) }
}

/** A searched box in the provider's Web Mercator metres. */
internal data class MercatorArea(
    val west: Double,
    val south: Double,
    val east: Double,
    val north: Double,
) {
    /** The provider cuts lines exactly at the edges, so a point there is not the end of a trail. */
    fun hasOnEdge(point: GeoPoint): Boolean {
        val x = mercatorX(point.longitude)
        val y = mercatorY(point.latitude)
        return minOf(abs(x - west), abs(x - east), abs(y - south), abs(y - north)) < EDGE_TOLERANCE_METERS
    }

    private companion object {
        const val EDGE_TOLERANCE_METERS = 2.0
    }
}

/** What a search covers: one box, or two when it crosses the date line. */
internal fun waymarkedAreas(query: TrailDiscoveryQuery): List<MercatorArea> {
    val latitudeDelta = query.radiusMeters / 111000.0
    val longitudeDelta =
        (latitudeDelta / cos(Math.toRadians(query.center.latitude)).coerceAtLeast(0.001)).coerceAtMost(180.0)
    val south = (query.center.latitude - latitudeDelta).coerceIn(-MERCATOR_MAX_LAT, MERCATOR_MAX_LAT)
    val north = (query.center.latitude + latitudeDelta).coerceIn(-MERCATOR_MAX_LAT, MERCATOR_MAX_LAT)
    val west = query.center.longitude - longitudeDelta
    val east = query.center.longitude + longitudeDelta
    val longitudeRanges =
        when {
            west < -180.0 -> listOf(-180.0 to east, west + 360.0 to 180.0)
            east > 180.0 -> listOf(west to 180.0, -180.0 to east - 360.0)
            else -> listOf(west to east)
        }
    return longitudeRanges.map { (left, right) ->
        MercatorArea(mercatorX(left), mercatorY(south), mercatorX(right), mercatorY(north))
    }
}

private fun waymarkedAreaUrls(
    query: TrailDiscoveryQuery,
    path: String,
    parameters: HttpUrl.Builder.() -> Unit,
): List<HttpUrl> =
    waymarkedAreas(query).map { area ->
        WAYMARKED_API
            .toHttpUrl()
            .newBuilder()
            .addPathSegments(path)
            .addQueryParameter("bbox", "${area.west},${area.south},${area.east},${area.north}")
            .apply(parameters)
            .build()
    }

internal fun waymarkedDetailRequest(id: String): Request = waymarkedRelationRequest(id, "")

/** Heights about every 20 m, enough for a climb and a graph. */
internal fun waymarkedElevationRequest(id: String): Request = waymarkedRelationRequest(id, "/way-elevation?simplify=20")

private fun waymarkedRelationRequest(
    id: String,
    suffix: String,
): Request {
    require(id.toLongOrNull()?.let { it > 0 } == true)
    val url = "${WAYMARKED_API}details/relation/$id$suffix".toHttpUrl()
    return Request.Builder().url(url).build()
}
