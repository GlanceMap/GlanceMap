package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File

internal fun mbtilesRasterStyle(
    file: File,
    attribution: String?,
    tileSize: Int = 256,
): String {
    val source =
        JsonObject().apply {
            addProperty("type", "raster")
            addProperty("url", mbtilesUrl(file))
            addProperty("tileSize", tileSize)
            attribution?.let { addProperty("attribution", it) }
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

internal fun mbtilesVectorStyle(
    file: File,
    styleJson: String,
    assets: File,
): String? =
    runCatching {
        val style = JsonParser.parseString(styleJson).asJsonObject
        require(style.get("version")?.asInt == 8 && !style.has("imports"))
        val sources = style.getAsJsonObject("sources")
        require(sources.size() == 1)
        val sourceEntry = sources.entrySet().single()
        require(!isReservedMbtilesStyleId(sourceEntry.key))
        val source = sourceEntry.value.asJsonObject
        require(source.get("type")?.asString == "vector")
        source.remove("tiles")
        source.addProperty("url", mbtilesUrl(file))
        val layers = style.getAsJsonArray("layers")
        require(layers.none { isReservedMbtilesStyleId(it.asJsonObject.get("id").asString) })
        require(
            layers.all { layer ->
                layer.asJsonObject
                    .get("source")
                    ?.asString
                    .let { it == null || it == sourceEntry.key }
            },
        )
        val layouts = layers.mapNotNull { it.asJsonObject.getAsJsonObject("layout") }
        require(style.has("glyphs") || layouts.none { it.has("text-field") })
        require(style.has("sprite") || layouts.none { it.has("icon-image") })
        style.get("glyphs")?.let { glyphs ->
            val name = glyphs.asString
            require(name.contains("{fontstack}") && name.contains("{range}"))
            val fontRoot = name.substringBefore('{').substringBeforeLast('/', "")
            require(fontRoot.isNotEmpty() && mbtilesLocalAsset(assets, fontRoot).isDirectory)
            require(mbtilesGlyphsAvailable(layouts, name, assets))
            style.addProperty("glyphs", assetUrl(mbtilesLocalAsset(assets, name)))
        }
        style.get("sprite")?.let { sprite ->
            val name = sprite.asString
            require(validMbtilesSprites(assets, name))
            style.addProperty("sprite", assetUrl(mbtilesLocalAsset(assets, name)))
        }
        style.toString()
    }.getOrNull()

private fun isReservedMbtilesStyleId(id: String): Boolean =
    listOf("companion-", "online-terrain-", "online-provider-credits", "mapbox-location-", "maplibre-location-")
        .any(id::startsWith)

internal fun mbtilesStyleAttribution(styleJson: String): String? =
    runCatching {
        JsonParser
            .parseString(styleJson)
            .asJsonObject
            .getAsJsonObject("sources")
            .entrySet()
            .mapNotNull {
                it.value.asJsonObject
                    .get("attribution")
                    ?.asString
                    ?.takeIf(String::isNotBlank)
            }.distinct()
            .joinToString(" | ")
            .takeIf(String::isNotBlank)
    }.getOrNull()

internal fun mbtilesLocalAsset(
    root: File,
    name: String,
): File {
    require(name.isNotEmpty() && !name.startsWith('/') && ':' !in name && '\\' !in name && '%' !in name)
    require(name.split('/').none { it == "." || it == ".." || it.isEmpty() })
    val base = root.canonicalFile
    val file = File(base, name).canonicalFile
    require(file.path.startsWith(base.path + File.separator))
    return file
}

private fun assetUrl(file: File): String =
    ("file://" + file.toURI().toASCIIString().removePrefix("file:"))
        .replace("%7B", "{")
        .replace("%7D", "}")

private fun mbtilesUrl(file: File): String =
    "mbtiles://" +
        file.absoluteFile
            .toURI()
            .toASCIIString()
            .removePrefix("file:")
            .replace("&", "%26")
