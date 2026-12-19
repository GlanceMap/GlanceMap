package com.glancemap.glancemapcompanionapp.discovery

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException

internal const val DISCOVERY_RESULT_LIMIT = 40
internal const val DISCOVERY_POINT_LIMIT = 40000

internal fun JsonObject.trailText(key: String): String = get(key)?.trailText().orEmpty()

internal fun JsonElement.trailText(): String =
    when {
        isJsonPrimitive -> asString.trim().take(12000)
        isJsonArray ->
            asJsonArray
                .asSequence()
                .map { it.trailText() }
                .firstOrNull(String::isNotBlank)
                .orEmpty()
        isJsonObject -> {
            val preferred = listOfNotNull(asJsonObject.get("en"), asJsonObject.get("fr"))
            (preferred + asJsonObject.entrySet().map { it.value })
                .asSequence()
                .map { it.trailText() }
                .firstOrNull(String::isNotBlank)
                .orEmpty()
        }
        else -> ""
    }

internal fun trailRecords(
    json: String,
    key: String,
    limit: Int,
): List<JsonObject> {
    val root = JsonParser.parseString(json).asJsonObject
    require(!root.has("remark")) { "Incomplete route response" }
    val records = root.getAsJsonArray(key) ?: throw IOException("Invalid route response")
    return records
        .take(limit)
        .mapNotNull { it.takeIf(JsonElement::isJsonObject)?.asJsonObject }
        .also { if (records.size() > 0 && it.isEmpty()) throw IOException("Invalid route records") }
}

internal fun normalizeTrailRecords(
    records: List<JsonObject>,
    normalize: (JsonObject) -> PublishedTrail?,
): List<PublishedTrail> {
    var invalidCount = 0
    val trails =
        records.mapNotNull { record ->
            runCatching { normalize(record) }.onFailure { invalidCount++ }.getOrNull()
        }
    if (trails.isEmpty() && invalidCount > 0) throw IOException("Invalid route records")
    return trails
}
