package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Which bundled style can draw a vector file. */
internal enum class MbtilesVectorScheme {
    /** OpenMapTiles layers, drawn with the bundled outdoor style. */
    OPEN_MAP_TILES,

    /** Any other layers, drawn plainly, without labels. */
    OTHER,
}

/** OpenMapTiles needs these layers; extracts may leave out others, such as `poi` or `housenumber`. */
internal fun mbtilesVectorScheme(layers: Collection<String>): MbtilesVectorScheme {
    val hasCoreLayers = layers.containsAll(OPEN_MAP_TILES_CORE_LAYERS)
    val hasLandLayer = OPEN_MAP_TILES_LAND_LAYERS.any(layers::contains)
    return if (hasCoreLayers && hasLandLayer) MbtilesVectorScheme.OPEN_MAP_TILES else MbtilesVectorScheme.OTHER
}

/**
 * The layer ids listed in the metadata's `json` `vector_layers`, without duplicates, or null when
 * there are none: a style cannot draw a layer it cannot name.
 */
internal fun mbtilesVectorLayers(json: String?): List<String>? {
    val layers =
        runCatching {
            JsonParser
                .parseString(json.orEmpty())
                .asJsonObject
                .getAsJsonArray("vector_layers")
                .mapNotNull { layer ->
                    (layer as? JsonObject)
                        ?.get("id")
                        ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
                        ?.asString
                        ?.takeIf { it.isNotBlank() && it.length <= MAX_LAYER_ID_LENGTH }
                }.distinct()
        }.getOrNull()
    return layers?.takeIf { it.isNotEmpty() }?.take(MAX_LAYERS)
}

private val OPEN_MAP_TILES_CORE_LAYERS = setOf("transportation", "water", "place")
private val OPEN_MAP_TILES_LAND_LAYERS = setOf("landcover", "landuse")

/** Each layer adds three style layers; a file with more is not one a person could read anyway. */
private const val MAX_LAYERS = 200
private const val MAX_LAYER_ID_LENGTH = 200
