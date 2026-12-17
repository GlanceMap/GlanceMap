package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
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
}
