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
            val prepared = prepareMbtiles(map, directory) { raster("<b>© maker</b>", 512) }
            assertNotNull(prepared)
            val style = JsonParser.parseString(requireNotNull(prepared).style.readText()).asJsonObject
            assertNotNull(style.getAsJsonObject("sources").getAsJsonObject("mbtiles"))
            assertEquals("© maker", prepared.attribution)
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
            val comparison = requireNotNull(prepareMbtiles(map, directory) { raster(null, 256) })
            assertTrue(temporaryDirectory.exists())
            comparison.close()
            prepared.close()
            assertFalse(temporaryDirectory.exists())
            assertNull(prepareMbtiles(map, directory) { MbtilesContent.Vector })
            assertNull(prepareMbtiles(map, directory) { MbtilesContent.Invalid })
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun raster(
        attribution: String?,
        tileSize: Int,
    ): MbtilesContent = MbtilesContent.Raster(MbtilesMetadata(attribution, tileSize))
}
