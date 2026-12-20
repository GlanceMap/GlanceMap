package com.glancemap.glancemapcompanionapp.refuges

private val OSM_OUTPUT_TAG_KEYS =
    listOf(
        "amenity",
        "tourism",
        "natural",
        "highway",
        "public_transport",
        "railway",
        "leisure",
        "place",
        "historic",
        "man_made",
        "shop",
        "ele",
        "capacity",
        "free_flying:site",
        "free_flying:paragliding",
        "free_flying:official",
        "access",
        "sport",
        "climbing",
        "climbing:routes",
        "climbing:boulder",
        "climbing:sport",
        "climbing:trad",
        "climbing:multipitch",
    )

private const val CLIMBING_GRADE_PREFIX = "climbing:grade:"
internal const val OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME = "Free flying takeoffs"
internal const val OSM_FREE_FLYING_LANDING_CATEGORY_NAME = "Free flying landings"

internal fun classifyOsmOverpassPoi(
    tags: Map<String, String>,
    selectedIds: Set<String>,
): String? =
    when (tags["free_flying:site"]?.lowercase(java.util.Locale.ROOT)) {
        "takeoff" -> OSM_FREE_FLYING_TAKEOFF_CATEGORY_NAME.takeIf { "free_flying_takeoff" in selectedIds }
        "landing" -> OSM_FREE_FLYING_LANDING_CATEGORY_NAME.takeIf { "free_flying_landing" in selectedIds }
        else -> OSM_CLIMBING_CATEGORY_NAME.takeIf { isImportedClimbingSite(tags, selectedIds) }
    }

/** A climbed summit stays with the peaks when those are imported too. */
private fun isImportedClimbingSite(
    tags: Map<String, String>,
    selectedIds: Set<String>,
): Boolean {
    val keptAsPeak = "peaks" in selectedIds && tags["natural"] in setOf("peak", "volcano")
    return "climbing" in selectedIds && !keptAsPeak && isOsmClimbingSite(tags)
}

/** Tags written to the POI file: name, whitelisted OSM keys, website, description, source and OSM id. */
internal fun buildOsmOverpassOutputTags(
    rawTags: Map<String, String>,
    categoryName: String,
    elementType: String,
    elementId: Long?,
): Map<String, String> {
    val out = linkedMapOf<String, String>()
    val name = rawTags["name"]?.trim().orEmpty()
    out["name"] = if (name.isNotBlank()) name else "OSM $categoryName"

    val climbingGrades = rawTags.keys.filter { it.startsWith(CLIMBING_GRADE_PREFIX) }.sorted()
    (OSM_OUTPUT_TAG_KEYS + climbingGrades).forEach { key ->
        rawTags[key]?.trim()?.takeIf { it.isNotBlank() }?.let { out[key] = it }
    }

    val website =
        listOf("website", "contact:website", "url")
            .asSequence()
            .mapNotNull { rawTags[it]?.trim() }
            .firstOrNull { it.isNotBlank() }
    if (!website.isNullOrBlank()) {
        out["website"] = website
    }

    rawTags["description"]?.trim()?.takeIf { it.isNotBlank() }?.let {
        out["description"] = it.take(420)
    }

    out["source"] = "openstreetmap"
    if (!elementType.isBlank() && elementId != null) {
        out["osm:id"] = "$elementType/$elementId"
    }

    return out
}
