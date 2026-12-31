package com.glancemap.glancemapcompanionapp.map.search

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapDistanceMeters

/** A town, its municipality and its station lie this close together; the service's order then decides. */
private const val SAME_DISTANCE_METERS = 10_000.0

/** Weather searches with this point when it has no place to search around. */
private val NO_BIAS = PhoneMapCoordinate(0.0, 0.0)

/**
 * Sorts the places whose whole name is the searched text among themselves: towns, regions and mountains before shops,
 * stops and streets, then the nearest. The online service prefers the exact spelling and hardly weighs distance, so
 * "avila" listed villages on other continents before Ávila.
 *
 * Every other result keeps the service's position: sorting all of them would put a street next to the map centre
 * before Chamonix-Mont-Blanc for "chamonix".
 */
internal fun orderPhoneMapSearchResults(
    results: List<PhoneMapSearchResult>,
    request: PhoneMapSearchRequest,
): List<PhoneMapSearchResult> {
    val name = normalizePhoneMapSearch(request.query)
    val sameName = results.filter { normalizePhoneMapSearch(it.label) == name }.toSet()
    val ordered =
        sameName
            .sortedWith(compareBy({ !it.isPlace }, { distanceStep(it, request.bias) }))
            .iterator()
    return results.map { if (it in sameName) ordered.next() else it }
}

private fun distanceStep(
    result: PhoneMapSearchResult,
    bias: PhoneMapCoordinate,
): Int = if (bias == NO_BIAS) 0 else (phoneMapDistanceMeters(bias, result.point) / SAME_DISTANCE_METERS).toInt()
