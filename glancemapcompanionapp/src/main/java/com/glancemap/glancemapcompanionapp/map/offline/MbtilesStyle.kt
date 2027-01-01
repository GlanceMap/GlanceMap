package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

/** The small MapLibre style that shows one local raster file. */
internal fun mbtilesRasterStyle(
    file: File,
    tileSize: Int = 256,
): String {
    val source =
        JsonObject().apply {
            addProperty("type", "raster")
            addProperty("url", mbtilesUrl(file))
            addProperty("tileSize", tileSize)
        }
    val layer =
        JsonObject().apply {
            addProperty("id", "mbtiles")
            addProperty("type", "raster")
            addProperty("source", "mbtiles")
        }
    return JsonObject()
        .apply {
            addProperty("version", 8)
            add("sources", JsonObject().apply { add("mbtiles", source) })
            add("layers", JsonArray().apply { add(layer) })
        }.toString()
}

/** The bundled OpenMapTiles style (`assets/mbtiles-vector/style.json`), pointed at [file]. */
internal fun mbtilesOpenMapTilesStyle(
    file: File,
    template: String,
): String {
    val style = JsonParser.parseString(template).asJsonObject
    style.getAsJsonObject("sources").getAsJsonObject(OPEN_MAP_TILES_SOURCE).addProperty("url", mbtilesUrl(file))
    return style.toString()
}

/**
 * Draws vector layers that no bundled style knows in neutral colours: areas, then lines, then
 * points. It has no labels, so it needs no glyphs or sprite.
 */
internal fun mbtilesPlainVectorStyle(
    file: File,
    layers: List<String>,
): String {
    val source =
        JsonObject().apply {
            addProperty("type", "vector")
            addProperty("url", mbtilesUrl(file))
        }
    val styleLayers =
        JsonArray().apply {
            add(
                JsonObject().apply {
                    addProperty("id", "background")
                    addProperty("type", "background")
                    add("paint", paint("background-color" to PLAIN_BACKGROUND))
                },
            )
            PlainVectorLayer.entries.forEach { kind ->
                layers.forEachIndexed { index, layer -> add(kind.styleLayer(index, layer)) }
            }
        }
    return JsonObject()
        .apply {
            addProperty("version", 8)
            add("sources", JsonObject().apply { add(PLAIN_VECTOR_SOURCE, source) })
            add("layers", styleLayers)
        }.toString()
}

private enum class PlainVectorLayer(
    val type: String,
    val geometry: String,
    val paint: JsonObject,
) {
    AREA(
        "fill",
        "Polygon",
        paint("fill-color" to "#cfc8bc", "fill-opacity" to 0.45, "fill-outline-color" to "#a39a8c"),
    ),
    LINE("line", "LineString", paint("line-color" to "#7d7468", "line-width" to 1.0)),
    POINT(
        "circle",
        "Point",
        paint(
            "circle-color" to "#5f574c",
            "circle-radius" to 2.5,
            "circle-stroke-color" to "#ffffff",
            "circle-stroke-width" to 0.5,
        ),
    ),
    ;

    fun styleLayer(
        index: Int,
        layer: String,
    ) = JsonObject().apply {
        addProperty("id", "${name.lowercase()}-$index")
        addProperty("type", type)
        addProperty("source", PLAIN_VECTOR_SOURCE)
        addProperty("source-layer", layer)
        add(
            "filter",
            JsonArray().apply {
                add("==")
                add("\$type")
                add(geometry)
            },
        )
        add("paint", paint.deepCopy())
    }
}

private fun paint(vararg values: Pair<String, Any>) =
    JsonObject().apply {
        values.forEach { (name, value) ->
            when (value) {
                is Number -> addProperty(name, value)
                else -> addProperty(name, value.toString())
            }
        }
    }

private fun mbtilesUrl(file: File): String =
    "mbtiles://" +
        file.absoluteFile
            .toURI()
            .toASCIIString()
            .removePrefix("file:")
            .replace("&", "%26")

private const val OPEN_MAP_TILES_SOURCE = "openmaptiles"
private const val PLAIN_VECTOR_SOURCE = "mbtiles"
private const val PLAIN_BACKGROUND = "#f4f1ec"
