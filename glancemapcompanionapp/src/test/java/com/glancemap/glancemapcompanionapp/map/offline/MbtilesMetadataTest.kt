package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MbtilesMetadataTest {
    @Test
    fun acceptsImageFormatsOnly() {
        listOf("PNG", "jpg", "jpeg", "webp").forEach { assertNotNull(it, metadata("format" to it)) }
        listOf("pbf", "terrain-rgb").forEach { assertNull(it, metadata("format" to it)) }
        assertNull(metadata())
    }

    @Test
    fun recognizesVectorFiles() {
        assertTrue(isVectorMbtiles(mapOf("format" to "pbf")))
        assertTrue(isVectorMbtiles(mapOf("format" to " MVT ")))
        assertTrue(isVectorMbtiles(mapOf("json" to """{"vector_layers":[]}""")))
        assertFalse(isVectorMbtiles(mapOf("format" to "png", "json" to "{}")))
    }

    @Test
    fun rejectsInvalidNativeSourceMetadata() {
        assertNull(metadata("format" to "png", "minzoom" to "NaN"))
        assertNull(metadata("format" to "png", "minzoom" to "10", "maxzoom" to "4"))
        assertNull(metadata("format" to "png", "bounds" to "0,0,Infinity,20"))
        assertNull(metadata("format" to "png", "scale" to "0"))
    }

    @Test
    fun boundsAreOptional() {
        assertEquals(MbtilesMetadata("© Map maker"), metadata("format" to "png", "attribution" to "© Map maker"))
        assertEquals(
            MbtilesBounds(-5.0, -10.0, 5.0, 10.0),
            metadata("format" to "png", "bounds" to "-5,-10,5,10")?.bounds,
        )
    }

    @Test
    fun aMapThatDeclaresTheWholeWorldIsRecognized() {
        assertTrue(MbtilesBounds(-180.0, -85.0511, 180.0, 85.0511).isWholeWorld())
        assertFalse(MbtilesBounds(1.4, 42.4, 1.8, 42.7).isWholeWorld())
    }

    @Test
    fun aPausedDataDownloadKeepsAnMbtilesMapName() {
        assertTrue(isPhoneOfflineMapFileName("MBtiles_Andorra.mbtiles"))
        assertTrue(isPhoneOfflineMapFileName("alps.map"))
        assertFalse(isPhoneOfflineMapFileName("alps.zip"))
    }

    @Test
    fun smallTilesShowOneMapZoomEarlier() {
        assertEquals(9.0, MbtilesMetadata(null, tileSize = 256, minZoom = 10).minCameraZoom, 0.0)
        assertEquals(10.0, MbtilesMetadata(null, tileSize = 512, minZoom = 10).minCameraZoom, 0.0)
        assertEquals(0.0, MbtilesMetadata(null, tileSize = 256, minZoom = 0).minCameraZoom, 0.0)
    }

    private fun metadata(vararg values: Pair<String, String>): MbtilesMetadata? = rasterMbtilesMetadata(mapOf(*values))
}
