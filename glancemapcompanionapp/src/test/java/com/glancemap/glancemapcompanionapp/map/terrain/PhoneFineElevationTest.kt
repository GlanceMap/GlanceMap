package com.glancemap.glancemapcompanionapp.map.terrain

import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.trailcore.dem.MAPTERHORN_FINE_ZOOM
import com.glancemap.trailcore.dem.MAPTERHORN_TILE_SIZE
import com.glancemap.trailcore.dem.MapterhornTileId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.tan

class PhoneFineElevationTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val size = MAPTERHORN_TILE_SIZE
    private val world = size shl MAPTERHORN_FINE_ZOOM

    /** A tile whose height is the global pixel column, so bilinear reads reproduce x exactly. */
    private fun columnTile(tile: MapterhornTileId) = FloatArray(size * size) { (tile.x * size + it % size).toFloat() }

    private fun longitudeOfPixelCentre(pixel: Int) = (pixel + 0.5) / world * 360.0 - 180.0

    @Test
    fun finePointsInterpolateBetweenPixelCentresAcrossTileEdges() {
        val requested = mutableSetOf<MapterhornTileId>()
        val heights = { tile: MapterhornTileId ->
            requested += tile
            columnTile(tile)
        }
        // Halfway between the last pixel of one tile and the first of the next.
        val edgePixel = 2_168 * size - 1
        val longitude = (longitudeOfPixelCentre(edgePixel) + longitudeOfPixelCentre(edgePixel + 1)) / 2.0
        val elevation = phoneFineElevationAt(45.3, longitude, heights)!!
        assertEquals(edgePixel + 0.5, elevation, 0.01)
        assertEquals(setOf(2_167, 2_168), requested.map { it.x }.toSet())
        assertTrue(requested.all { it.zoom == MAPTERHORN_FINE_ZOOM })
    }

    @Test
    fun missingTilesAndVoidPixelsAreLeftOutAndNothingValidIsNull() {
        val edgePixel = 2_168 * size - 1
        val longitude = (longitudeOfPixelCentre(edgePixel) + longitudeOfPixelCentre(edgePixel + 1)) / 2.0
        // Only the eastern tile is stored: its pixels alone give the height.
        val east = phoneFineElevationAt(45.3, longitude) { tile -> columnTile(tile).takeIf { tile.x == 2_168 } }
        assertEquals((edgePixel + 1).toDouble(), east!!, 0.01)
        assertNull(phoneFineElevationAt(45.3, longitude) { null })
        assertNull(phoneFineElevationAt(45.3, longitude) { FloatArray(size * size) { Float.NaN } })
        assertNull(phoneFineElevationAt(86.0, longitude) { columnTile(it) })
        assertNull(phoneFineElevationAt(Double.NaN, longitude) { columnTile(it) })
    }

    @Test
    fun fineRowsFollowWebMercator() {
        val row = 1_500_000
        val latitudeOfRowCentre = { pixel: Int ->
            val n = PI - 2.0 * PI * (pixel + 0.5) / world
            Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(n)))
        }
        val rowTile = { tile: MapterhornTileId -> FloatArray(size * size) { (tile.y * size + it / size).toFloat() } }
        assertEquals(row.toDouble(), phoneFineElevationAt(latitudeOfRowCentre(row), 6.5, rowTile)!!, 0.01)
        // Sanity check of the helper against the forward projection.
        val y = (1.0 - ln(tan(PI / 4.0 + Math.toRadians(latitudeOfRowCentre(row)) / 2.0)) / PI) / 2.0 * world
        assertEquals(row + 0.5, y, 1e-6)
    }

    private class FakeFine(
        private val tiles: Set<Pair<Int, Int>>,
        private val height: (Double, Double) -> Double?,
    ) : PhoneFineElevationSource {
        var invalidated = 0

        override fun coversTile(
            latitudeTile: Int,
            longitudeTile: Int,
        ) = (latitudeTile to longitudeTile) in tiles

        override fun elevationAt(
            latitude: Double,
            longitude: Double,
        ): Double? =
            if ((kotlin.math.floor(latitude).toInt() to kotlin.math.floor(longitude).toInt()) in tiles) {
                height(latitude, longitude)
            } else {
                null
            }

        override fun invalidate() {
            invalidated += 1
        }
    }

    /** Flat 500 m HGT tiles for N45E006 and N45E007. */
    private fun hgtFolder(): File {
        val folder = temporaryFolder.newFolder()
        listOf("N45E006", "N45E007").forEach { name ->
            DataOutputStream(folder.resolve("$name.hgt").outputStream()).use { output ->
                repeat(9) { output.writeShort(500) }
            }
        }
        return folder
    }

    @Test
    fun fineDataWinsWhereItCoversAPointAndHgtFillsItsGapsAndOtherTiles() {
        val folder = hgtFolder()
        // Fine covers N45E006 only, with no data west of 6.5°.
        val fine = FakeFine(setOf(45 to 6)) { _, longitude -> 1_000.0.takeIf { longitude >= 6.5 } }
        val withFine = PhoneElevationRepository({ listOf(folder) }, fine = fine)
        val hgtOnly = PhoneElevationRepository(listOf(folder))

        assertEquals(500.0, hgtOnly.elevationAt(45.5, 6.7)!!, 0.0)
        assertEquals(1_000.0, withFine.elevationAt(45.5, 6.7)!!, 0.0)
        assertEquals(PHONE_FINE_DEM_AXIS, withFine.elevationSampleAt(45.5, 6.7)!!.axisLen)
        assertEquals(500.0, withFine.elevationAt(45.5, 6.2)!!, 0.0)
        assertEquals(2, withFine.elevationSampleAt(45.5, 6.2)!!.axisLen)
        assertEquals(500.0, withFine.elevationAt(45.5, 7.5)!!, 0.0)

        // Grid readers (3D, slope) get the Fine marker tile and read through it, with the same fallback.
        val tile = withFine.loadTile(45, 6)!!
        assertSame(PHONE_FINE_DEM_TILE, tile)
        assertEquals(PHONE_FINE_DEM_AXIS, tile.axisLength)
        assertEquals(1_000.0, withFine.elevationAtUsingTile(tile, 45, 6, 45.5, 6.7)!!, 0.0)
        assertEquals(500.0, withFine.elevationAtUsingTile(tile, 45, 6, 45.5, 6.2)!!, 0.0)
        assertEquals(2, withFine.loadTile(45, 7)!!.axisLength)
        assertEquals(2, hgtOnly.loadTile(45, 6)!!.axisLength)

        withFine.invalidate()
        assertEquals(1, fine.invalidated)
    }

    @Test
    fun fineAloneCountsAsLocalCoverage() {
        val empty = temporaryFolder.newFolder()
        val fine = FakeFine(setOf(45 to 6)) { _, _ -> 1_234.0 }
        val repository = PhoneElevationRepository({ listOf(empty) }, fine = fine)
        assertTrue(repository.hasTile(45, 6))
        assertFalse(repository.hasTile(45, 7))
        assertEquals(1_234.0, repository.elevationAt(45.5, 6.5)!!, 0.0)
        assertNull(repository.elevationAt(45.5, 7.5))
    }

    @Test
    fun preparingUnpacksOnlyTilesFineDoesNotCover() {
        val folder = temporaryFolder.newFolder()
        listOf("N45E006", "N45E007").forEach { name ->
            DataOutputStream(GZIPOutputStream(folder.resolve("$name.hgt.gz").outputStream())).use { output ->
                repeat(9) { output.writeShort(500) }
            }
        }
        val unpacked = temporaryFolder.newFolder()
        // Fine covers N45E006 only, with no data west of 6.5°.
        val fine = FakeFine(setOf(45 to 6)) { _, longitude -> 1_000.0.takeIf { longitude >= 6.5 } }
        val repository = PhoneElevationRepository({ listOf(folder) }, false, unpacked, fine = fine)

        assertFalse(repository.prepareTile(45, 6))
        assertEquals(1_000.0, repository.elevationAt(45.5, 6.7)!!, 0.0)
        assertEquals(0, unpacked.list()!!.size)
        assertTrue(repository.prepareTile(45, 7))
        assertEquals(1, unpacked.list()!!.size)

        // A gap in the Fine data still reads the packed file.
        assertEquals(500.0, repository.elevationAt(45.5, 6.2)!!, 0.0)
        assertEquals(2, unpacked.list()!!.size)
    }

    @Test
    fun fineFilesAreRecognisedOnlyInTheirOwnFolder() {
        val root = temporaryFolder.newFolder()
        val fineFile = File(File(File(root, PhoneOfflineDemSource.FINE.id), "N45"), "N45E006.mbtiles")
        assertTrue(fineFile.isPhoneFineDemFile())
        assertFalse(File(File(File(root, "maps"), "N45"), "N45E006.mbtiles").isPhoneFineDemFile())
        assertFalse(File(fineFile.parentFile, "N45E006.hgt.zip").isPhoneFineDemFile())
    }
}
