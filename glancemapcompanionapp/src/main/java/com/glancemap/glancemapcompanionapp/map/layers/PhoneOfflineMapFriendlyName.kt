package com.glancemap.glancemapcompanionapp.map.layers

/** Offline file names without the extension and OpenAndroMaps suffix: "CapeVerde_oam.osm.map" → "Cape Verde". */
internal fun phoneOfflineMapFriendlyName(fileName: String): String {
    var name = fileName
    OFFLINE_MAP_NAME_SUFFIXES.forEach { suffix -> name = name.removeSuffix(suffix, ignoreCase = true) }
    val friendly =
        name
            .replace('_', ' ')
            .replace(CAMEL_CASE_BOUNDARY, "$1 $2")
            .replace(REPEATED_SPACES, " ")
            .trim()
    return friendly.ifBlank { fileName }
}

private fun String.removeSuffix(
    suffix: String,
    ignoreCase: Boolean,
): String = if (endsWith(suffix, ignoreCase)) dropLast(suffix.length) else this

private val OFFLINE_MAP_NAME_SUFFIXES = listOf(".map", ".mbtiles", ".osm", "_oam", "-oam", ".oam")
private val CAMEL_CASE_BOUNDARY = Regex("([a-z])([A-Z])")
private val REPEATED_SPACES = Regex("\\s+")
