package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MbtilesStyleTest {
    @Test
    fun rasterStyleUsesLocalDatabaseAndRetainsAttribution() {
        val json = mbtilesRasterStyle(File("/maps/Alps & snow.mbtiles"), "© maker")
        val style = JsonParser.parseString(json).asJsonObject
        val source = style.getAsJsonObject("sources").getAsJsonObject("mbtiles")
        assertEquals("raster", source.get("type").asString)
        assertEquals("© maker", source.get("attribution").asString)
        assertTrue(source.get("url").asString.startsWith("mbtiles:///maps/Alps%20%26%20snow.mbtiles"))
        assertEquals(
            "mbtiles",
            style
                .getAsJsonArray("layers")[0]
                .asJsonObject
                .get("source")
                .asString,
        )
    }

    @Test
    fun vectorStyleReplacesSourceAndUsesLocalAssets() {
        val directory =
            kotlin.io.path
                .createTempDirectory("mbtiles-style")
                .toFile()
        try {
            File(directory, "fonts").mkdirs()
            File(directory, "sprite.json").writeText("{}")
            val png =
                java.util.Base64
                    .getDecoder()
                    .decode(TINY_PNG)
            File(directory, "sprite.png").writeBytes(png)
            File(directory, "sprite@2x.json").writeText("{}")
            File(directory, "sprite@2x.png").writeBytes(png)
            val input =
                """
                {"version":8,"glyphs":"fonts/{fontstack}/{range}.pbf","sprite":"sprite",
                 "sources":{"map":{"type":"vector","url":"https://example.invalid/tiles"}},"layers":[]}
                """.trimIndent()
            val result = requireNotNull(mbtilesVectorStyle(File(directory, "map.mbtiles"), input, directory))
            val style = JsonParser.parseString(result).asJsonObject
            assertTrue(style.get("glyphs").asString.startsWith("file:"))
            assertTrue(style.get("glyphs").asString.contains("{fontstack}/{range}.pbf"))
            val url =
                style
                    .getAsJsonObject("sources")
                    .getAsJsonObject("map")
                    .get("url")
                    .asString
            assertTrue(url.startsWith("mbtiles:///"))
            val credited = result.replace("\"type\":\"vector\"", "\"attribution\":\"© maker\",\"type\":\"vector\"")
            assertEquals("© maker", mbtilesStyleAttribution(credited))

            fun rejected(value: String) = mbtilesVectorStyle(File(directory, "map.mbtiles"), value, directory)
            assertNull(rejected(input.replace("fonts/", "../")))
            assertNull(rejected(input.replace("fonts/", "https://example.invalid/")))
            assertNull(rejected(input.replace("\"sprite\":\"sprite\"", "\"sprite\":\"missing\"")))
            File(directory, "sprite.png").writeBytes(byteArrayOf(1))
            assertNull(rejected(input))
            File(directory, "sprite.png").writeBytes(png)
            File(directory, "sprite.json").writeText("invalid")
            assertNull(rejected(input))
            File(directory, "sprite.json").writeText("{}")
            assertNull(rejected(input.replace("\"layers\":[]", "\"imports\":[],\"layers\":[]")))
            val collision = """"layers":[{"id":"companion-poi-circle","type":"background"}]"""
            assertNull(rejected(input.replace("\"layers\":[]", collision)))
            checkGlyphValidation(directory, input)
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun checkGlyphValidation(
        directory: File,
        input: String,
    ) {
        val textLayer = """"layers":[{"id":"labels","type":"symbol","source":"map",
            "source-layer":"place","layout":{"text-field":"{name}","text-font":["Noto Sans Regular"]}}]"""
        val textStyle = input.replace("\"layers\":[]", textLayer)

        fun result() = mbtilesVectorStyle(File(directory, "map.mbtiles"), textStyle, directory)

        assertNull(result())
        File(directory, "fonts/Noto Sans Regular").mkdirs()
        val glyphFile = File(directory, "fonts/Noto Sans Regular/0-255.pbf")
        glyphFile.writeBytes(byteArrayOf(1))
        assertNull(result())
        val glyph =
            byteArrayOf(0x0a, 65, 0x1a, 63, 0x08, 65, 0x12, 49) +
                ByteArray(49) { 0xff.toByte() } +
                byteArrayOf(0x18, 1, 0x20, 1, 0x28, 0, 0x30, 0, 0x38, 8)
        glyphFile.writeBytes(glyph)
        assertTrue(result() != null)
    }

    private companion object {
        const val TINY_PNG =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aZ1QAAAAASUVORK5CYII="
    }
}
