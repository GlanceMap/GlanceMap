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
    )

internal fun classifyOsmOverpassPoi(
    tags: Map<String, String>,
    selectedIds: Set<String>,
): String? =
    when (tags["free_flying:site"]?.lowercase(java.util.Locale.ROOT)) {
        "takeoff" -> "Free flying takeoffs".takeIf { "free_flying_takeoff" in selectedIds }
        "landing" -> "Free flying landings".takeIf { "free_flying_landing" in selectedIds }
        else -> null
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

    OSM_OUTPUT_TAG_KEYS.forEach { key ->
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
