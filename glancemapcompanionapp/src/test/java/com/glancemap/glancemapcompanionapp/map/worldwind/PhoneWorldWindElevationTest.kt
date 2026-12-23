package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.terrain.PHONE_ONLINE_DEM_MAX_ZOOM
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneFineElevationSource
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneTerrariumTile
import com.glancemap.glancemapcompanionapp.map.terrain.phoneOnlineDemPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.DataOutputStream
import java.util.zip.GZIPOutputStream

class PhoneWorldWindElevationTest {
    @get:Rule val folder = TemporaryFolder()

    private suspend fun elevationGrid(
        bounds: PhoneWorldWindBounds,
        dimensions: Pair<Int, Int>,
        local: PhoneElevationRepository?,
        online: PhoneOnlineElevationRepository?,
        zoom: Int,
    ): ShortArray? {
        val read = online?.let { PhoneWorldWindOnlineRead(it, zoom) }
        return phoneWorldWindElevationGrid(bounds, dimensions, local, read)
    }

    @Suppress(
        "DestructuringDeclarationWithTooManyEntries",
    ) // Kept as written; this lint cleanup does not restructure it.
    @Test
    fun adaptiveZoomKeepsOnlineTileCountBoundedAtTheEquatorAndHighLatitudes() {
        for ((south, west, north, east) in listOf(
            listOf(-85.0, -180.0, 85.0, 180.0),
            listOf(45.0, 10.0, 46.0, 11.0),
            listOf(84.0, 10.0, 85.0, 11.0),
            listOf(46.0, 10.0, 46.001, 10.001),
        )) {
            val zoom = phoneWorldWindOnlineDemZoom(south, west, north, east, 64)
            val first = phoneOnlineDemPoint(PhoneMapCoordinate(north, west.coerceAtLeast(-179.999999)), zoom)!!.tile
            val last = phoneOnlineDemPoint(PhoneMapCoordinate(south, east.coerceAtMost(179.999999)), zoom)!!.tile
            assertTrue(zoom in 0..PHONE_ONLINE_DEM_MAX_ZOOM)
            assertTrue((last.x - first.x + 1) * (last.y - first.y + 1) <= 4)
        }
    }

    @Test
    fun gridSamplesCellCentersSoNeighbouringTilesDoNotRepeatTheirSharedEdge() {
        assertEquals(0.5, phoneWorldWindCellCenter(0.0, 64.0, 0, 64), 1e-9)
        assertEquals(63.5, phoneWorldWindCellCenter(0.0, 64.0, 63, 64), 1e-9)
        val lastOfFirstTile = phoneWorldWindCellCenter(0.0, 1.0, 63, 64)
        val firstOfNextTile = phoneWorldWindCellCenter(1.0, 2.0, 0, 64)
        assertEquals(1.0 / 64.0, firstOfNextTile - lastOfFirstTile, 1e-9)
        assertEquals(46.0 - 0.5 / 64.0, phoneWorldWindCellCenter(46.0, 45.0, 0, 64), 1e-9)
    }

    @Test
    fun resolutionFollowsTheActualCenterTileAndOnlineFallback() {
        assertEquals(3, phoneWorldWindDemResolutionSeconds(1200, false))
        assertEquals(1, phoneWorldWindDemResolutionSeconds(3600, false))
        assertEquals(1, phoneWorldWindDemResolutionSeconds(1200, true))
        assertEquals(1, phoneWorldWindDemResolutionSeconds(null, false))
    }

    @Test
    fun groupedGridReadsEachHgtTileOnceAndKeepsVoidSamplesMissing() =
        runBlocking {
            val root = folder.newFolder()
            DataOutputStream(root.resolve("N00E000.hgt").outputStream()).use { out ->
                repeat(4) { out.writeShort(123) }
            }
            DataOutputStream(root.resolve("N00E001.hgt").outputStream()).use { out ->
                repeat(4) { out.writeShort(Short.MIN_VALUE.toInt()) }
            }
            val local = PhoneElevationRepository(listOf(root))
            var accesses = 0
            local.onTileAccess = { _, _ -> accesses++ }
            val result =
                elevationGrid(
                    PhoneWorldWindBounds(0.1, 0.1, 0.9, 1.9),
                    8 to 8,
                    local,
                    null,
                    0,
                )
            assertEquals(2, accesses)
            assertEquals(123.toShort(), result!![0])
            assertEquals(Short.MIN_VALUE, result[7])
        }

    @Test
    fun coarseGridSkipsLocalFilesAndUsesOnlineElevation() =
        runBlocking {
            val root = folder.newFolder()
            val local = PhoneElevationRepository(listOf(root))
            var accesses = 0
            local.onTileAccess = { _, _ -> accesses++ }
            val wide = PhoneWorldWindBounds(0.1, 0.1, 2.9, 2.9)
            val offline = elevationGrid(wide, 8 to 8, local, null, 0)
            assertEquals(0, accesses)
            assertTrue(offline!!.all { it == Short.MIN_VALUE })
            val online =
                PhoneOnlineElevationRepository(
                    fetchTile = { PhoneTerrariumTile(IntArray(4) { 0xff801400.toInt() }, 2) },
                )
            assertTrue(elevationGrid(wide, 8 to 8, local, online, 5)!!.all { it == 20.toShort() })
            assertEquals(0, accesses)
            elevationGrid(PhoneWorldWindBounds(0.1, 0.1, 1.9, 1.9), 8 to 8, local, null, 0)
            assertEquals(PHONE_WORLDWIND_MAX_LOCAL_DEM_TILES, accesses)
        }

    @Test
    fun onlyCloseGridsReadFineWhereAnHgtFileCanServeAWideOne() =
        runBlocking {
            val root = folder.newFolder()
            // N00E000 is flat at 500 m, N00E001 has no heights and N00E002 has no HGT file at all.
            listOf("N00E000" to 500, "N00E001" to Short.MIN_VALUE.toInt()).forEach { (name, height) ->
                DataOutputStream(root.resolve("$name.hgt").outputStream()).use { out ->
                    repeat(4) { out.writeShort(height) }
                }
            }
            var fineReads = 0
            val fine = flatFine(1_000.0) { fineReads++ }
            val local = PhoneElevationRepository({ listOf(root) }, false, fine = fine)

            val close = PhoneWorldWindBounds(0.5, 0.5, 0.51, 0.51)
            assertTrue(phoneWorldWindGridReadsFine(close, 8))
            assertTrue(elevationGrid(close, 8 to 8, local, null, 0)!!.all { it == 1_000.toShort() })
            assertEquals(64, fineReads)

            fineReads = 0
            val wide = PhoneWorldWindBounds(0.1, 0.1, 0.9, 0.9)
            assertFalse(phoneWorldWindGridReadsFine(wide, 8))
            assertTrue(elevationGrid(wide, 8 to 8, local, null, 0)!!.all { it == 500.toShort() })
            assertEquals(0, fineReads)

            // Fine still answers where the HGT file is empty or absent.
            for (west in listOf(1.1, 2.1)) {
                val gap = PhoneWorldWindBounds(0.1, west, 0.9, west + 0.8)
                assertTrue(elevationGrid(gap, 8 to 8, local, null, 0)!!.all { it == 1_000.toShort() })
            }
        }

    @Test
    fun wideGridsUnpackAFineTilesHgtFileAhead() {
        val root = folder.newFolder()
        DataOutputStream(GZIPOutputStream(root.resolve("N00E000.hgt.gz").outputStream())).use { out ->
            repeat(9) { out.writeShort(500) }
        }
        val local = PhoneElevationRepository({ listOf(root) }, false, folder.newFolder(), fine = flatFine(1_000.0))
        assertFalse(local.prepareTile(0, 0))
        assertTrue(local.prepareTile(0, 0, allowFine = false))
        assertFalse(local.prepareTile(0, 0, allowFine = false))
    }

    /** Fine data of one height everywhere. */
    private fun flatFine(
        height: Double,
        onRead: () -> Unit = {},
    ) = object : PhoneFineElevationSource {
        override fun coversTile(
            latitudeTile: Int,
            longitudeTile: Int,
        ) = true

        override fun elevationAt(
            latitude: Double,
            longitude: Double,
        ): Double {
            onRead()
            return height
        }

        override fun invalidate() = Unit
    }

    @Test
    fun localTilesToPrepareMatchTheGridAndSkipCoarseGrids() {
        assertEquals(
            listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1),
            phoneWorldWindGridLocalDemTiles(PhoneWorldWindBounds(0.1, 0.1, 1.9, 1.9), 8 to 8, false)
                .sortedBy { it.first * 10 + it.second },
        )
        val southWest = PhoneWorldWindBounds(-0.9, -0.9, -0.1, -0.1)
        assertEquals(listOf(-1 to -1), phoneWorldWindGridLocalDemTiles(southWest, 8 to 8, false))
        assertTrue(phoneWorldWindGridLocalDemTiles(PhoneWorldWindBounds(0.1, 0.1, 2.9, 2.9), 8 to 8, false).isEmpty())
    }

    @Test
    fun coarseGridsUseOnlineElevationWhenAvailableButOfflineMapsKeepLocalFiles() {
        val fine = PhoneWorldWindBounds(47.0, 11.0, 47.1, 11.1)
        val coarse = PhoneWorldWindBounds(47.0, 11.0, 47.9, 11.9)
        assertTrue(phoneWorldWindGridUsesLocalDem(fine, 64, 1, onlineAvailable = true))
        assertFalse(phoneWorldWindGridUsesLocalDem(coarse, 64, 1, onlineAvailable = true))
        assertTrue(phoneWorldWindGridUsesLocalDem(coarse, 64, 1, onlineAvailable = false))
        assertFalse(phoneWorldWindGridUsesLocalDem(coarse, 64, 5, onlineAvailable = false))
        assertTrue(phoneWorldWindGridLocalDemTiles(coarse, 64 to 64, onlineAvailable = true).isEmpty())
        assertEquals(listOf(47 to 11), phoneWorldWindGridLocalDemTiles(coarse, 64 to 64, onlineAvailable = false))
    }

    @Test
    fun coarseOnlineGridSamplesOnlineInsteadOfLocalFiles() =
        runBlocking {
            val root = folder.newFolder()
            DataOutputStream(root.resolve("N00E000.hgt").outputStream()).use { out ->
                repeat(4) { out.writeShort(123) }
            }
            val local = PhoneElevationRepository(listOf(root))
            val twentyMeters = PhoneTerrariumTile(IntArray(4) { 0xff801400.toInt() }, 2)
            val online = PhoneOnlineElevationRepository(fetchTile = { twentyMeters })
            val coarseBounds = PhoneWorldWindBounds(0.1, 0.1, 0.9, 0.9)
            val coarse = elevationGrid(coarseBounds, 8 to 8, local, online, 5)
            assertTrue(coarse!!.all { it == 20.toShort() })
            val fineBounds = PhoneWorldWindBounds(0.1, 0.1, 0.11, 0.11)
            val fine = elevationGrid(fineBounds, 8 to 8, local, online, 5)
            assertTrue(fine!!.all { it == 123.toShort() })
        }

    @Test
    fun onlineTilesToPreloadCoverEveryCellCentreTheGridSamples() {
        for (bounds in listOf(
            PhoneWorldWindBounds(47.0, 11.0, 47.5, 11.5),
            PhoneWorldWindBounds(-0.2, -0.2, 0.2, 0.2),
            PhoneWorldWindBounds(45.0, 10.0, 46.0, 11.0),
        )) {
            val zoom = phoneWorldWindOnlineDemZoom(bounds.south, bounds.west, bounds.north, bounds.east, 64)
            val preloaded = phoneWorldWindGridOnlineDemTiles(bounds, zoom).toSet()
            assertTrue(preloaded.size in 1..4)
            for (y in 0 until 64) {
                for (x in 0 until 64) {
                    val latitude = phoneWorldWindCellCenter(bounds.north, bounds.south, y, 64)
                    val longitude = phoneWorldWindCellCenter(bounds.west, bounds.east, x, 64)
                    assertTrue(phoneOnlineDemPoint(PhoneMapCoordinate(latitude, longitude), zoom)!!.tile in preloaded)
                }
            }
        }
    }

    private val gridBounds = PhoneWorldWindBounds(0.1, 0.1, 0.9, 0.9)

    @Test
    fun failedOnlineTileRejectsTheGridSoWorldWindRetriesIt() =
        runBlocking {
            val online = PhoneOnlineElevationRepository(fetchTile = { null })
            assertNull(elevationGrid(gridBounds, 4 to 4, null, online, 5))
        }

    @Test
    fun loadedOnlineTileWithoutDataKeepsItsGrid() =
        runBlocking {
            val online = PhoneOnlineElevationRepository(fetchTile = { PhoneTerrariumTile(IntArray(4), 2) })
            val heights = elevationGrid(gridBounds, 4 to 4, null, online, 5)
            assertTrue(heights!!.all { it == Short.MIN_VALUE })
        }

    @Test
    fun absentLocalTileKeepsItsGridButExhaustedMemoryDoesNot() =
        runBlocking {
            val root = folder.newFolder()
            val absent = PhoneElevationRepository(listOf(root))
            assertTrue(elevationGrid(gridBounds, 4 to 4, absent, null, 0) != null)

            var fail = true
            val local =
                PhoneElevationRepository(
                    {
                        if (fail) throw OutOfMemoryError()
                        listOf(root)
                    },
                    false,
                )
            assertNull(elevationGrid(gridBounds, 4 to 4, local, null, 0))
            assertTrue(local.tileExceededMemory(0, 0))
            fail = false
            assertTrue(elevationGrid(gridBounds, 4 to 4, local, null, 0) != null)
            assertFalse(local.tileExceededMemory(0, 0))
        }

    @Test
    fun localSamplesWinAndOnlineIsUsedOnlyWhenEnabled() =
        runBlocking {
            val root = folder.newFolder()
            DataOutputStream(root.resolve("N00E000.hgt").outputStream()).use { out ->
                repeat(4) { out.writeShort(123) }
            }
            val local = PhoneElevationRepository(listOf(root))
            var loads = 0
            val online =
                PhoneOnlineElevationRepository(fetchTile = {
                    loads++
                    PhoneTerrariumTile(IntArray(4) { 0xff801400.toInt() }, 2)
                })
            assertEquals(123.0, phoneWorldWindElevationAt(0.25, 0.25, local, online, 5)!!, 0.0)
            assertEquals(0, loads)
            assertNull(phoneWorldWindElevationAt(1.25, 0.25, local, null, 5))
            assertEquals(0, loads)
            assertEquals(20.0, phoneWorldWindElevationAt(1.25, 0.25, local, online, 5)!!, 0.0)
            assertEquals(1, loads)
            assertEquals(20.0, phoneWorldWindElevationAt(1.25, 0.25, null, online, 5)!!, 0.0)
            assertEquals(1, loads)
        }
}
