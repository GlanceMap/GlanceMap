package com.glancemap.glancemapcompanionapp.refuges

import com.google.gson.JsonObject
import com.google.gson.JsonParser

internal data class OpenBetaArea(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
)

private const val OPEN_BETA_RESULT_LIMIT = 40

internal fun parseOpenBetaAreas(
    response: String,
    bounds: BBox,
): List<OpenBetaArea> {
    val data = openBetaData(response)
    val groups = requireNotNull(data.getAsJsonArray("cragsNear")) { "OpenBeta returned no area results." }
    require(groups.size() <= 1) { "OpenBeta returned unexpected area groups. Select a smaller area." }
    return groups
        .flatMap { group ->
            val result = group.asJsonObject
            val count = result.get("count")?.takeUnless { it.isJsonNull }?.asInt
            require(count != null && count in 0 until OPEN_BETA_RESULT_LIMIT) {
                "OpenBeta returned a full result page. Select a smaller area."
            }
            val crags = requireNotNull(result.getAsJsonArray("crags")) { "OpenBeta returned incomplete area results." }
            require(crags.size() == count) { "OpenBeta returned incomplete area results." }
            crags.mapNotNull { item ->
                val area = item.asJsonObject
                val metadata = area.get("metadata")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val lat = metadata.numberOrNull("lat") ?: return@mapNotNull null
                val lon = metadata.numberOrNull("lng") ?: return@mapNotNull null
                if (lat !in bounds.minLat..bounds.maxLat || lon !in bounds.minLon..bounds.maxLon) return@mapNotNull null
                val id = requireNotNull(area.stringOrNull("uuid")) { "OpenBeta returned an area without an id." }
                val name = requireNotNull(area.stringOrNull("areaName")) { "OpenBeta returned an unnamed area." }
                OpenBetaArea(id, name, lat, lon)
            }
        }.distinctBy(OpenBetaArea::id)
}

internal fun parseOpenBetaRoutes(response: String): List<String> {
    val area = requireNotNull(openBetaData(response).getAsJsonObject("area")) { "OpenBeta area is unavailable." }
    val climbs = requireNotNull(area.getAsJsonArray("climbs")) { "OpenBeta returned incomplete routes." }
    return climbs.mapNotNull { item ->
        val climb = item.asJsonObject
        val name = climb.stringOrNull("name") ?: return@mapNotNull null
        val grades = climb.get("grades")?.takeIf { it.isJsonObject }?.asJsonObject
        val grade =
            listOf("french", "yds", "vscale", "font", "uiaa", "ewbank", "wi")
                .firstNotNullOfOrNull { key -> grades?.stringOrNull(key) }
        listOfNotNull(name, grade).joinToString(" · ")
    }
}

private fun openBetaData(response: String): JsonObject {
    val root = JsonParser.parseString(response).asJsonObject
    require(root.getAsJsonArray("errors")?.size()?.let { it == 0 } != false) { "OpenBeta returned an API error." }
    return requireNotNull(root.getAsJsonObject("data")) { "OpenBeta returned no data." }
}

private fun JsonObject.stringOrNull(key: String): String? =
    get(key)
        ?.takeUnless { it.isJsonNull }
        ?.asString
        ?.trim()
        ?.takeIf(String::isNotEmpty)

private fun JsonObject.numberOrNull(key: String): Double? =
    get(key)
        ?.takeUnless { it.isJsonNull }
        ?.asDouble
        ?.takeIf(Double::isFinite)
