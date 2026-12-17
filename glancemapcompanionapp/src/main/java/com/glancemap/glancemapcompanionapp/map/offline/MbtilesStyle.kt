package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonArray
import com.google.gson.JsonObject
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

private fun mbtilesUrl(file: File): String =
    "mbtiles://" +
        file.absoluteFile
            .toURI()
            .toASCIIString()
            .removePrefix("file:")
            .replace("&", "%26")
