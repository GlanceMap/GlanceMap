package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MbtilesStyleTest {
    @Test
    fun rasterStyleReadsTheLocalDatabase() {
        val json = mbtilesRasterStyle(File("/maps/Alps & snow.mbtiles"), tileSize = 512)
        val style = JsonParser.parseString(json).asJsonObject
        val source = style.getAsJsonObject("sources").getAsJsonObject("mbtiles")
        assertEquals("raster", source.get("type").asString)
        assertEquals(512, source.get("tileSize").asInt)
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
    fun openMapTilesStyleKeepsTheBundledLayersAndReadsTheFile() {
        val template =
            """{"version":8,"glyphs":"asset://g/{fontstack}/{range}.pbf",""" +
                """"sources":{"openmaptiles":{"type":"vector","url":"mbtiles://placeholder"}},""" +
                """"layers":[{"id":"water","type":"fill","source":"openmaptiles","source-layer":"water"}]}"""
        val json = mbtilesOpenMapTilesStyle(File("/maps/andorra.mbtiles"), template)
        val style = JsonParser.parseString(json).asJsonObject
        val source = style.getAsJsonObject("sources").getAsJsonObject("openmaptiles")
        assertEquals("mbtiles:///maps/andorra.mbtiles", source.get("url").asString)
        assertEquals("asset://g/{fontstack}/{range}.pbf", style.get("glyphs").asString)
        assertEquals(1, style.getAsJsonArray("layers").size())
    }

    @Test
    fun plainVectorStyleDrawsEveryLayerWithoutLabels() {
        val json = mbtilesPlainVectorStyle(File("/maps/other.mbtiles"), listOf("roads", "lakes"))
        val style = JsonParser.parseString(json).asJsonObject
        assertFalse(style.has("glyphs"))
        assertFalse(style.has("sprite"))
        val layers = style.getAsJsonArray("layers").map { it.asJsonObject }
        assertEquals("background", layers.first().get("type").asString)
        assertEquals(
            listOf("fill", "fill", "line", "line", "circle", "circle"),
            layers.drop(1).map { it.get("type").asString },
        )
        assertEquals(listOf("roads", "lakes"), layers.drop(1).take(2).map { it.get("source-layer").asString })
        assertEquals("Polygon", layers[1].getAsJsonArray("filter")[2].asString)
        assertTrue(layers.none { it.get("type").asString == "symbol" })
    }
}
