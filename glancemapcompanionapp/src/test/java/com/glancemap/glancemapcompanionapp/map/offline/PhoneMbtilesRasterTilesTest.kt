package com.glancemap.glancemapcompanionapp.map.offline

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream

class PhoneMbtilesRasterTilesTest {
    @Test
    fun tmsRowsAreFlippedFromXyzAndBack() {
        assertEquals(0, phoneMbtilesTmsRow(0, 0))
        assertEquals(3, phoneMbtilesTmsRow(2, 0))
        assertEquals(0, phoneMbtilesTmsRow(2, 3))
        assertEquals(1, phoneMbtilesTmsRow(2, 2))
        assertEquals(5_000, phoneMbtilesTmsRow(14, phoneMbtilesTmsRow(14, 5_000)))
    }

    @Test
    fun onlyTilesInsideTheFileZoomsAndTheGridAreRead() {
        val zooms = 10..14
        assertEquals(phoneMbtilesTmsRow(12, 1_400), phoneMbtilesStoredRow(zooms, 12, 2_100, 1_400))
        assertEquals(phoneMbtilesTmsRow(14, 0), phoneMbtilesStoredRow(zooms, 14, 0, 0))
        // Below the lowest zoom stays empty; past the highest, WorldWind magnifies the last tiles instead.
        assertNull(phoneMbtilesStoredRow(zooms, 9, 0, 0))
        assertNull(phoneMbtilesStoredRow(zooms, 15, 0, 0))
        assertNull(phoneMbtilesStoredRow(zooms, 12, 4_096, 0))
        assertNull(phoneMbtilesStoredRow(zooms, 12, 0, -1))
        assertNull(phoneMbtilesStoredRow(0..40, 31, 0, 0))
    }

    @Test
    fun zoomsComeFromTheMetadataElseFromTheTiles() {
        assertEquals(3..15, phoneMbtilesZooms("3", "15", { error("unused") }, { error("unused") }))
        assertEquals(6..12, phoneMbtilesZooms(null, "12", { 6 }, { error("unused") }))
        assertEquals(0..9, phoneMbtilesZooms("0", null, { error("unused") }, { 9 }))
        assertNull(phoneMbtilesZooms(null, null, { null }, { 4 }))
        assertNull(phoneMbtilesZooms("12", "3", { 0 }, { 20 }))
        assertNull(phoneMbtilesZooms("x", "3", { 0 }, { 20 }))
        assertNull(phoneMbtilesZooms(null, "3", { 8 }, { 20 }))
    }

    @Test
    fun gzippedTilesAreUnzippedAndPlainOnesKept() {
        val image = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2, 3)
        val zipped = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(image) } }.toByteArray()
        assertArrayEquals(image, phoneMbtilesImageBytes(image))
        assertArrayEquals(image, phoneMbtilesImageBytes(zipped))
    }

    @Test
    fun rasterAndVectorFilesAreToldApartFromTheirMetadata() {
        assertEquals(PhoneMbtilesKind.RASTER, phoneMbtilesKind(mapOf("format" to "png")))
        assertEquals(PhoneMbtilesKind.RASTER, phoneMbtilesKind(mapOf("format" to "webp", "maxzoom" to "16")))
        assertEquals(PhoneMbtilesKind.PLAIN_VECTOR, phoneMbtilesKind(mapOf("format" to "pbf")))
        assertEquals(PhoneMbtilesKind.PLAIN_VECTOR, phoneMbtilesKind(mapOf("json" to "{\"vector_layers\":[]}")))
        val layers = listOf("water", "transportation", "place", "landuse").joinToString(",") { "{\"id\":\"$it\"}" }
        val openMapTiles = mapOf("format" to "pbf", "json" to "{\"vector_layers\":[$layers]}")
        assertEquals(PhoneMbtilesKind.VECTOR, phoneMbtilesKind(openMapTiles))
        assertEquals(PhoneMbtilesKind.INVALID, phoneMbtilesKind(mapOf("format" to "tiff")))
        assertEquals(PhoneMbtilesKind.INVALID, phoneMbtilesKind(emptyMap()))
    }

    @Test
    fun onlyVectorMbtilesStayIn2d() {
        assertTrue(phoneMbtilesSupports3d(PhoneMbtilesKind.RASTER))
        assertTrue(phoneMbtilesSupports3d(null))
        assertFalse(phoneMbtilesSupports3d(PhoneMbtilesKind.VECTOR))
        assertFalse(phoneMbtilesSupports3d(PhoneMbtilesKind.PLAIN_VECTOR))

        val vector = PhoneOfflineMap(File("kind-vector.mbtiles"))
        val raster = PhoneOfflineMap(File("kind-raster.mbtiles"))
        PhoneMbtilesKinds.record(vector.file, PhoneMbtilesKind.VECTOR)
        PhoneMbtilesKinds.record(raster.file, PhoneMbtilesKind.RASTER)
        assertFalse(vector.supportsTerrain3d())
        assertTrue(raster.supportsTerrain3d())
        assertTrue(PhoneOfflineMap(File("kind.map")).supportsTerrain3d())
    }
}
