package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.glancemapcompanionapp.brouter.PhoneBRouterNoRouteException
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint

/** Legs asked in one request, about 8 km of recording: the hosted server is free and run by volunteers. */
internal const val PHONE_SNAP_ONLINE_LEGS_PER_REQUEST = 40

/** Requests for one recording; legs left after them are kept as recorded. */
internal const val PHONE_SNAP_ONLINE_MAX_REQUESTS = 30

/**
 * Routes the legs between [vias] with few requests: one request carries many via-points, and its line is cut at them
 * again. A request the server has no route for is asked in halves, down to the one leg that cannot be routed, which
 * stays null. Requests follow each other, never side by side. Any other failure, such as no internet, is thrown.
 */
internal suspend fun phoneSnapOnlineLegs(
    vias: List<GeoPoint>,
    recordedLegMeters: List<Double>,
    onDone: (Int) -> Unit,
    route: suspend (List<GeoPoint>) -> List<TrailPoint>,
): List<List<TrailPoint>?> {
    val legs = arrayOfNulls<List<TrailPoint>>(vias.size - 1)
    val open = ArrayDeque(legs.indices.chunked(PHONE_SNAP_ONLINE_LEGS_PER_REQUEST) { it.first()..it.last() })
    var requests = 0
    while (open.isNotEmpty() && requests < PHONE_SNAP_ONLINE_MAX_REQUESTS) {
        val range = open.removeFirst()
        onDone(range.first)
        requests++
        val stops = vias.subList(range.first, range.last + 2)
        val line =
            try {
                route(stops)
            } catch (_: PhoneBRouterNoRouteException) {
                null
            }
        if (line != null) {
            val cut = phoneSnapCutAtVias(line, stops, recordedLegMeters.slice(range))
            range.forEachIndexed { index, leg -> legs[leg] = cut[index] }
        } else if (range.first < range.last) {
            val middle = (range.first + range.last) / 2
            open.addFirst(middle + 1..range.last)
            open.addFirst(range.first..middle)
        }
    }
    return legs.toList()
}

/**
 * Cuts one routed [line] through [vias] into its legs. A via is looked for only as far ahead as the recorded leg may
 * reach, so a path walked out and back is not cut at its return. A leg without length is null.
 */
internal fun phoneSnapCutAtVias(
    line: List<TrailPoint>,
    vias: List<GeoPoint>,
    recordedLegMeters: List<Double>,
): List<List<TrailPoint>?> {
    var start = 0
    return recordedLegMeters.mapIndexed { leg, meters ->
        val isLast = leg == recordedLegMeters.lastIndex
        val end = if (isLast) line.lastIndex else line.nearestAhead(start, vias[leg + 1], meters)
        val cut = if (end > start) line.subList(start, end + 1) else null
        start = maxOf(start, end)
        cut
    }
}

private fun List<TrailPoint>.nearestAhead(
    start: Int,
    via: GeoPoint,
    recordedMeters: Double,
): Int {
    val reach =
        recordedMeters * PhoneSnapTrailsThresholds.MAX_LENGTH_RATIO +
            PhoneSnapTrailsThresholds.LENGTH_SLACK_METERS + 2 * PhoneSnapTrailsThresholds.MAX_DEVIATION_METERS
    var along = 0.0
    var best = start
    var bestMeters = Double.MAX_VALUE
    for (index in start until size) {
        if (index > start) along += haversineDistanceMeters(this[index - 1].location, this[index].location)
        val away = haversineDistanceMeters(this[index].location, via)
        if (away < bestMeters) {
            best = index
            bestMeters = away
        }
        if (along > reach) break
    }
    return best
}
