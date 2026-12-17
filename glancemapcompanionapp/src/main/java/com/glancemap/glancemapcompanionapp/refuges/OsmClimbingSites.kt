package com.glancemap.glancemapcompanionapp.refuges

import java.util.Locale

internal const val OSM_CLIMBING_CATEGORY_NAME = "Climbing areas"

/**
 * Values of `climbing` that name a place to climb. Single routes (`route`, `route_bottom`,
 * `route_top`) are left out: a busy area has hundreds of them.
 */
private val CLIMBING_SITE_KINDS = setOf("crag", "area", "boulder", "sector")
private val INDOOR_LEISURE = setOf("sports_centre", "fitness_centre", "pitch", "playground")
private val LODGING_TOURISM =
    setOf("alpine_hut", "wilderness_hut", "hut", "hostel", "guest_house", "camp_site", "caravan_site")

/** Gyms, climbing walls and shops, and huts or cafés that only mention climbing. */
private val OSM_CLIMBING_EXCLUSIONS =
    "[!\"building\"][!\"shop\"][!\"amenity\"][!\"addr:housenumber\"][\"indoor\"!=\"yes\"]" +
        "[\"leisure\"!~\"^(${INDOOR_LEISURE.joinToString("|")})$\"]" +
        "[\"tourism\"!~\"^(${LODGING_TOURISM.joinToString("|")})$\"]"

/** Overpass filters for outdoor climbing places, many of which are only tagged `sport=climbing`. */
internal val OSM_CLIMBING_OVERPASS_FILTERS =
    listOf(
        "[\"climbing\"~\"^(${CLIMBING_SITE_KINDS.joinToString("|")})$\"]$OSM_CLIMBING_EXCLUSIONS",
        "[\"sport\"~\"(^|;) *climbing *(;|$)\"][!\"climbing\"]$OSM_CLIMBING_EXCLUSIONS",
    )

/** Whether an OpenStreetMap element is an outdoor climbing place, by the same rules as the query. */
internal fun isOsmClimbingSite(tags: Map<String, String>): Boolean {
    fun value(key: String) = tags[key]?.trim()?.lowercase(Locale.ROOT)
    val kind = value("climbing")
    val sports = value("sport").orEmpty().split(';').map(String::trim)
    val place = if (kind == null) "climbing" in sports else kind in CLIMBING_SITE_KINDS
    val builtPlace = listOf("building", "shop", "amenity", "addr:housenumber").any { it in tags }
    val indoor = value("indoor") == "yes" || value("leisure") in INDOOR_LEISURE
    return place && !builtPlace && !indoor && value("tourism") !in LODGING_TOURISM
}
