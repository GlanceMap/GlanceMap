package com.glancemap.glancemapcompanionapp.weather

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject

/** Asked for alongside a chosen model so its missing hours, days and values can be filled. */
internal const val OPEN_METEO_FALLBACK_MODEL = "best_match"

private val MERGED_BLOCKS = listOf("minutely_15", "hourly", "daily")

/**
 * With two models, Open-Meteo suffixes each 15-minute, hourly and daily series with its model, such as
 * `temperature_2m_meteofrance_seamless` and `temperature_2m_best_match`, while `current` comes once from the
 * chosen model. This rewrites those blocks in place to the usual unsuffixed series: the chosen model's value
 * wherever it has one, else Automatic's. So a short-range model still gives ten days, and a value the chosen
 * model never provides, such as rain chance or the freezing level, comes from Automatic.
 */
internal fun mergeOpenMeteoModels(
    root: JsonObject,
    chosenModel: String,
    fallbackModel: String = OPEN_METEO_FALLBACK_MODEL,
) {
    MERGED_BLOCKS.forEach { name ->
        val block = root.get(name)?.takeIf(JsonElement::isJsonObject)?.asJsonObject ?: return@forEach
        root.add(name, block.mergedSeries("_$chosenModel", "_$fallbackModel"))
    }
}

private fun JsonObject.mergedSeries(
    chosenSuffix: String,
    fallbackSuffix: String,
): JsonObject {
    val merged = JsonObject()
    entrySet().forEach { (key, value) ->
        when {
            key.endsWith(chosenSuffix) -> {
                val series = key.removeSuffix(chosenSuffix)
                merged.add(series, value.filledFrom(get(series + fallbackSuffix)))
            }
            key.endsWith(fallbackSuffix) && has(key.removeSuffix(fallbackSuffix) + chosenSuffix) -> Unit
            key.endsWith(fallbackSuffix) -> merged.add(key.removeSuffix(fallbackSuffix), value)
            else -> merged.add(key, value)
        }
    }
    return merged
}

private fun JsonElement.filledFrom(fallback: JsonElement?): JsonElement {
    val primary = takeIf { it.isJsonArray }?.asJsonArray
    val secondary = fallback?.takeIf { it.isJsonArray }?.asJsonArray
    if (primary == null || secondary == null) return this
    val filled = JsonArray(primary.size())
    primary.forEachIndexed { index, value ->
        val replacement = if (index < secondary.size()) secondary[index] else JsonNull.INSTANCE
        filled.add(if (value.isJsonNull) replacement else value)
    }
    return filled
}
