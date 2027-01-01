package com.glancemap.glancemapcompanionapp.refuges

import java.util.Locale

internal const val OSM_OVERPASS_API_ENDPOINT = "https://overpass-api.de/api/interpreter"
private const val OVERPASS_TIMEOUT_SECONDS = 40
private const val OVERPASS_COUNT_TIMEOUT_SECONDS = 25
private const val OVERPASS_MAXSIZE_BYTES = 64L * 1024L * 1024L

/**
 * Overpass QL queries for the POI import. The templates keep their original indentation: the
 * inserted clauses span several lines, so `trimIndent` output depends on it.
 */
internal object OsmOverpassQueries {
    /** Query returning the selected POI elements with their centers and tags. */
    fun buildOverpassQuery(
        bbox: BBox,
        selectedCategories: List<OsmPoiImportCategory>,
    ): String {
        val clauses = buildOverpassSelectionClauses(bbox, selectedCategories)
        return """
            [out:json][timeout:$OVERPASS_TIMEOUT_SECONDS][maxsize:$OVERPASS_MAXSIZE_BYTES];
            (
            $clauses
            );
            out center tags qt;
            """.trimIndent()
    }

    /** Query returning only the element count for the preflight estimate. */
    fun buildOverpassCountQuery(
        bbox: BBox,
        selectedCategories: List<OsmPoiImportCategory>,
    ): String {
        val clauses = buildOverpassSelectionClauses(bbox, selectedCategories)
        return """
            [out:json][timeout:$OVERPASS_COUNT_TIMEOUT_SECONDS][maxsize:$OVERPASS_MAXSIZE_BYTES];
            (
            $clauses
            );
            out count;
            """.trimIndent()
    }
}

internal fun overpassStatusEndpoint(): String = OSM_OVERPASS_API_ENDPOINT.substringBeforeLast('/') + "/status"

internal fun normalizeOsmOverpassFileName(input: String): String {
    val base =
        input
            .trim()
            .ifBlank { "osm-overpass.poi" }
            .replace("\\", "_")
            .replace("/", "_")
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "osm-overpass.poi" }
    return importedPoiFileName(if (base.lowercase(Locale.ROOT).endsWith(".poi")) base else "$base.poi")
}

internal fun BBox.asRefugesQueryParam(): String = "$minLon,$minLat,$maxLon,$maxLat"
