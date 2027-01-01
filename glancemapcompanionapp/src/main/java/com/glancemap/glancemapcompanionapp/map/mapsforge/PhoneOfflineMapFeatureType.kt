package com.glancemap.glancemapcompanionapp.map.mapsforge

import java.util.Locale

/** What a named map feature is, as shown on the identify card. */
internal enum class PhoneOfflineMapFeatureType {
    PEAK,
    PASS,
    SPRING,
    DRINKING_WATER,
    WATERFALL,
    LAKE,
    RIVER,
    STREAM,
    GLACIER,
    FOREST,
    HUT,
    SHELTER,
    CAMP,
    VIEWPOINT,
    PLACE,
    TRAIL,
    TRACK,
    ROAD,
    HOUSE,
    OTHER,
}

/** The first matching rule wins, so order expresses precedence (a waterfall before other water). */
internal fun phoneOfflineMapFeatureType(tags: Map<String, String>): PhoneOfflineMapFeatureType {
    val rule = FEATURE_TYPE_RULES.firstOrNull { (_, matches) -> matches(tags) }
    return rule?.first ?: PhoneOfflineMapFeatureType.OTHER
}

private fun Map<String, String>.value(key: String): String? = this[key]?.trim()?.lowercase(Locale.ROOT)

private val FEATURE_TYPE_RULES: List<Pair<PhoneOfflineMapFeatureType, (Map<String, String>) -> Boolean>> =
    listOf(
        PhoneOfflineMapFeatureType.PEAK to { tags -> tags.value("natural") in setOf("peak", "volcano") },
        PhoneOfflineMapFeatureType.PASS to { tags ->
            tags.value("natural") == "saddle" || tags.value("mountain_pass") == "yes"
        },
        PhoneOfflineMapFeatureType.SPRING to { tags -> tags.value("natural") == "spring" },
        PhoneOfflineMapFeatureType.DRINKING_WATER to { tags ->
            tags.value("amenity") in setOf("drinking_water", "water_point")
        },
        PhoneOfflineMapFeatureType.WATERFALL to { tags ->
            tags.value("natural") == "waterfall" || tags.value("waterway") == "waterfall"
        },
        PhoneOfflineMapFeatureType.GLACIER to { tags -> tags.value("natural") == "glacier" },
        // Map makers use custom values such as water_tiny; waterfall is matched above.
        PhoneOfflineMapFeatureType.LAKE to { tags ->
            tags.value("natural")?.startsWith("water") == true || tags.value("landuse") == "reservoir"
        },
        PhoneOfflineMapFeatureType.RIVER to { tags -> tags.value("waterway") == "river" },
        PhoneOfflineMapFeatureType.STREAM to { tags ->
            tags.value("waterway") in setOf("stream", "brook", "canal", "ditch", "drain")
        },
        PhoneOfflineMapFeatureType.FOREST to { tags ->
            tags.value("natural") == "wood" || tags.value("landuse") == "forest"
        },
        PhoneOfflineMapFeatureType.HUT to { tags ->
            tags.value("tourism") in setOf("alpine_hut", "wilderness_hut", "hut")
        },
        PhoneOfflineMapFeatureType.SHELTER to { tags -> tags.value("amenity") == "shelter" },
        PhoneOfflineMapFeatureType.CAMP to { tags -> tags.value("tourism") == "camp_site" },
        PhoneOfflineMapFeatureType.VIEWPOINT to { tags -> tags.value("tourism") == "viewpoint" },
        PhoneOfflineMapFeatureType.PLACE to { tags ->
            tags.value("place") in
                setOf("city", "town", "village", "hamlet", "isolated_dwelling", "locality", "suburb")
        },
        PhoneOfflineMapFeatureType.TRAIL to { tags ->
            tags.value("highway") in setOf("path", "footway", "bridleway", "steps", "via_ferrata", "cycleway")
        },
        PhoneOfflineMapFeatureType.TRACK to { tags -> tags.value("highway") == "track" },
        PhoneOfflineMapFeatureType.ROAD to { tags -> tags.value("highway") != null },
    )
