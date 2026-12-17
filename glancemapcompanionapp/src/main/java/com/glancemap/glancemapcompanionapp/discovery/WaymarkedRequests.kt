package com.glancemap.glancemapcompanionapp.discovery

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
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
    val relations = trails.joinToString(",") { it.sources.first().providerTrailId }
    return waymarkedAreaUrls(query, "list/segments") { addQueryParameter("relations", relations) }
}

private fun waymarkedAreaUrls(
    query: TrailDiscoveryQuery,
    path: String,
    parameters: HttpUrl.Builder.() -> Unit,
): List<HttpUrl> {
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
        WAYMARKED_API
            .toHttpUrl()
            .newBuilder()
            .addPathSegments(path)
            .addQueryParameter(
                "bbox",
                "${mercatorX(left)},${mercatorY(south)},${mercatorX(right)},${mercatorY(north)}",
            ).apply(parameters)
            .build()
    }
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
