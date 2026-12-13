package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.io.File

/** A styled text layer must ship at least the basic Latin range for every fixed font stack. */
internal fun mbtilesGlyphsAvailable(
    layouts: List<JsonObject>,
    template: String,
    assets: File,
): Boolean {
    val remaining = template.replace("{fontstack}", "").replace("{range}", "")
    if ('{' in remaining || '}' in remaining) return false
    return layouts.filter { it.has("text-field") }.all { layout ->
        val fonts = layout.get("text-font")?.takeIf { it.isJsonArray }?.asJsonArray
        val stack = fonts?.let(::fixedFontStack)
        if (stack == null) {
            false
        } else {
            val name = template.replace("{fontstack}", stack).replace("{range}", "0-255")
            validMbtilesGlyphFile(mbtilesLocalAsset(assets, name))
        }
    }
}

private fun fixedFontStack(fonts: JsonArray): String? {
    val list =
        if (fonts.size() == 2 && fonts[0].isJsonPrimitive && fonts[0].asString == "literal") {
            fonts[1].takeIf { it.isJsonArray }?.asJsonArray
        } else {
            fonts
        }
    if (list == null || list.size() == 0) return null
    val names = list.map { element -> element.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString }
    return names.takeIf { values -> values.all { it != null && safeFontName(it) } }?.filterNotNull()?.joinToString(",")
}

private fun safeFontName(name: String): Boolean = name.isNotBlank() && ".." !in name && name.none { it in "/\\%:" }
