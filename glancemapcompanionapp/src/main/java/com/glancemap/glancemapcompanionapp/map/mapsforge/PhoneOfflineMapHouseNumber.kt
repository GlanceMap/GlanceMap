package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.comparison.closed
import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.hypot

/** A house number drawn at or beside a tap. Map files do not say which street it belongs to. */
internal data class PhoneOfflineMapHouseNumber(
    val number: String,
    val location: GeoPoint,
)

/**
 * The house number a tap meant: of the building under it, else the nearest one within
 * [toleranceMeters], at most [HOUSE_NUMBER_MAX_DISTANCE_METERS] so a tap never names a distant house.
 */
internal fun nearestPhoneOfflineMapHouseNumber(
    candidates: List<PhoneOfflineMapFeatureCandidate>,
    tap: GeoPoint,
    toleranceMeters: Double,
): PhoneOfflineMapHouseNumber? {
    if (!toleranceMeters.isFinite() || toleranceMeters <= 0.0) return null
    val reachMeters = toleranceMeters.coerceAtMost(HOUSE_NUMBER_MAX_DISTANCE_METERS)
    val projection = PhoneLocalProjection(tap)
    return candidates
        .mapNotNull { candidate ->
            val number = candidate.houseNumber()
            val distance = candidate.houseDistanceMeters(projection)
            if (number != null && distance != null && distance <= reachMeters) {
                val location = if (candidate.isPoint) candidate.rings.first().first() else tap
                PhoneOfflineMapHouseNumber(number, location) to distance
            } else {
                null
            }
        }.minByOrNull { (_, distance) -> distance }
        ?.first
}

/** Adds the nearest house number to a line or area, or makes it the feature when nothing named is there. */
internal fun PhoneOfflineMapFeature?.withNearestHouseNumber(
    candidates: List<PhoneOfflineMapFeatureCandidate>,
    tap: GeoPoint,
    toleranceMeters: Double,
): PhoneOfflineMapFeature? {
    val house = nearestPhoneOfflineMapHouseNumber(candidates, tap, toleranceMeters)
    return this?.copy(houseNumber = houseNumber ?: house?.number) ?: house?.asFeature()
}

/** Map makers reuse the house number field for motorway exits, emergency points and hiking nodes. */
internal fun PhoneOfflineMapFeatureCandidate.houseNumber(): String? =
    tags[HOUSE_NUMBER_KEY]
        ?.trim()
        ?.takeIf { number -> number.isNotEmpty() && tags.keys.none { key -> key in NOT_A_HOUSE_KEYS } }

/** The road's own number, when it is not already its title. Railways and trails number other things. */
internal fun PhoneOfflineMapFeatureCandidate.roadNumber(
    type: PhoneOfflineMapFeatureType,
    title: String,
): String? =
    tags["ref"]
        ?.trim()
        ?.takeIf { ref -> type in NUMBERED_ROAD_TYPES && ref.isNotEmpty() && ref != title }

/** Distance from the tap, zero inside a building; map files often leave a clipped building's outline open. */
private fun PhoneOfflineMapFeatureCandidate.houseDistanceMeters(projection: PhoneLocalProjection): Double? {
    val closed = if (isPoint) rings else rings.map { ring -> ring + ring.take(1) }
    val projected = closed.map { ring -> ring.map(projection::project) }
    val outer = projected.firstOrNull().orEmpty()
    return when {
        isPoint -> outer.firstOrNull()?.let { point -> hypot(point.x, point.y) }
        "building" !in tags || outer.size < 2 -> null
        containsOrigin(projected) -> 0.0
        else -> nearestOnRings(projected)?.second
    }
}

private const val HOUSE_NUMBER_KEY = "addr:housenumber"
private const val HOUSE_NUMBER_MAX_DISTANCE_METERS = 15.0
private val NOT_A_HOUSE_KEYS = setOf("highway", "hike_node", "peak_dist")
private val NUMBERED_ROAD_TYPES = setOf(PhoneOfflineMapFeatureType.ROAD, PhoneOfflineMapFeatureType.TRACK)

private fun PhoneOfflineMapHouseNumber.asFeature() =
    PhoneOfflineMapFeature(
        kind = PhoneOfflineMapFeatureKind.POINT,
        type = PhoneOfflineMapFeatureType.HOUSE,
        name = number,
        location = location,
        elevationMeters = null,
    )
