package com.glancemap.glancemapcompanionapp.refuges

import java.util.Locale

internal fun interpolatePhase(
    start: Double,
    end: Double,
    fraction: Double,
): Double {
    val clamped = fraction.coerceIn(0.0, 1.0)
    return start + ((end - start) * clamped)
}

internal fun buildTileLabel(
    tileIndex: Int,
    totalTiles: Int,
): String =
    if (totalTiles > 1) {
        "OpenStreetMap area $tileIndex/$totalTiles"
    } else {
        "OpenStreetMap"
    }

internal fun buildTileSplitStatus(tileLabel: String): String = "Trying smaller requests for $tileLabel…"

internal fun buildTileParseStatus(
    tileLabel: String,
    processed: Int,
    total: Int,
): String =
    if (total > 0) {
        "Parsing $tileLabel… ${formatCount(processed)}/${formatCount(total)}"
    } else {
        "Parsing $tileLabel…"
    }

internal fun buildTileCompletedStatus(
    tileIndex: Int,
    totalTiles: Int,
    importedCount: Int,
): String =
    if (totalTiles > 1) {
        "Imported OpenStreetMap area $tileIndex/$totalTiles… ${formatCount(importedCount)} POI so far"
    } else {
        "OpenStreetMap data received… ${formatCount(importedCount)} POI"
    }

internal fun buildPoiCountTooLargeMessage(total: Long): String =
    "About ${formatCount(total)} POIs found. " +
        "Too many, choose a smaller area or select fewer POI categories."

internal fun buildPoiCountPreflightMessage(total: Long): String {
    val sizeLabel =
        if (total > OSM_OVERPASS_PREFLIGHT_WARNING_POI_COUNT) {
            "Large import, trying anyway."
        } else {
            "Importing now."
        }
    return "About ${formatCount(total)} POIs found. $sizeLabel"
}

internal fun formatCount(value: Int): String = formatCount(value.toLong())

internal fun formatCount(value: Long): String = String.format(Locale.US, "%,d", value)
