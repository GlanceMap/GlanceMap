package com.glancemap.glancemapcompanionapp.map.offline

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PreparedMbtilesTest {
    @Test
    fun preparesRasterStyleAndCleansUpTemporaryFiles() {
        val directory =
            kotlin.io.path
                .createTempDirectory("mbtiles-prepare")
                .toFile()
        try {
            val map = File(directory, "source.mbtiles").apply { writeText("tile data") }
            val prepared = prepareMbtiles(map, directory, ::unusedTemplate) { raster("<b>© maker</b>", 512) }
            assertNotNull(prepared)
            val style = JsonParser.parseString(requireNotNull(prepared).style.readText()).asJsonObject
            assertNotNull(style.getAsJsonObject("sources").getAsJsonObject("mbtiles"))
            assertEquals("© maker", prepared.attribution)
            assertNull(prepared.styleCredit)
            assertFalse(prepared.drawsRelief)
            assertEquals(
                512,
                style
                    .getAsJsonObject("sources")
                    .getAsJsonObject("mbtiles")
                    .get("tileSize")
                    .asInt,
            )
            val temporaryDirectory = requireNotNull(prepared.style.parentFile)
            temporaryDirectory.setLastModified(0L)
            val comparison = requireNotNull(prepareMbtiles(map, directory, ::unusedTemplate) { raster(null, 256) })
            assertTrue(temporaryDirectory.exists())
            comparison.close()
            prepared.close()
            assertFalse(temporaryDirectory.exists())
            assertNull(prepareMbtiles(map, directory, ::unusedTemplate) { MbtilesContent.Invalid })
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun picksTheBundledStyleForOpenMapTilesAndAPlainOneOtherwise() {
        val directory =
            kotlin.io.path
                .createTempDirectory("mbtiles-vector")
                .toFile()
        try {
            val map = File(directory, "andorra.mbtiles").apply { writeText("tile data") }
            val template = """{"version":8,"sources":{"openmaptiles":{"type":"vector","url":"x"}},"layers":[]}"""
            val openMapTiles =
                requireNotNull(prepareMbtiles(map, directory, { template }) { vector(OPEN_MAP_TILES_LAYERS) })
            val source =
                JsonParser
                    .parseString(openMapTiles.style.readText())
                    .asJsonObject
                    .getAsJsonObject("sources")
                    .getAsJsonObject("openmaptiles")
            assertTrue(source.get("url").asString.startsWith("mbtiles://"))
            assertTrue(requireNotNull(openMapTiles.styleCredit).contains("OpenMapTiles"))
            assertTrue(openMapTiles.drawsRelief)
            assertEquals(12.0, openMapTiles.minCameraZoom, 0.0)
            openMapTiles.close()

            val plain = requireNotNull(prepareMbtiles(map, directory, ::unusedTemplate) { vector(listOf("roads")) })
            val style = JsonParser.parseString(plain.style.readText()).asJsonObject
            assertEquals(
                "vector",
                style
                    .getAsJsonObject("sources")
                    .getAsJsonObject("mbtiles")
                    .get("type")
                    .asString,
            )
            assertFalse(style.has("glyphs"))
            assertNull(plain.styleCredit)
            assertFalse(plain.drawsRelief)
            plain.close()
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun unusedTemplate(): String = error("Only OpenMapTiles files read the bundled style")

    private fun vector(layers: List<String>): MbtilesContent {
        val metadata = MbtilesMetadata("© OpenStreetMap", tileSize = 512, minZoom = 12)
        return MbtilesContent.Vector(metadata, layers)
    }

    private fun raster(
        attribution: String?,
        tileSize: Int,
    ): MbtilesContent = MbtilesContent.Raster(MbtilesMetadata(attribution, tileSize))

    private companion object {
        val OPEN_MAP_TILES_LAYERS = listOf("water", "landcover", "landuse", "transportation", "place", "mountain_peak")
    }
}
