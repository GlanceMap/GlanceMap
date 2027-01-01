package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.graphics.TileBitmap
import org.mapsforge.core.model.Tile
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.queue.Job
import java.io.OutputStream

class PhoneMapsforgeTileCacheConfigTest {
    @Test
    fun denseTilesStayWithinTheRegularMemoryBudget() {
        val config = phoneMapsforgeTileCacheConfig(768, 4, 512, 512L * MEBIBYTE)

        assertFalse(config.constrainedMemory)
        assertEquals(32L * MEBIBYTE, config.memoryBudgetBytes)
        assertEquals(14, config.firstLevelTiles)
        assertTrue(config.firstLevelTiles * 768L * 768L * 4L <= config.memoryBudgetBytes)
    }

    @Test
    fun aConstrainedMemoryClassUsesTheSmallerBudget() {
        val config = phoneMapsforgeTileCacheConfig(768, 4, 128, 512L * MEBIBYTE)

        assertTrue(config.constrainedMemory)
        assertEquals(8L * MEBIBYTE, config.memoryBudgetBytes)
        assertEquals(3, config.firstLevelTiles)
    }

    @Test
    fun aSmallHeapUsesTheConstrainedBudgetEvenWithALargeMemoryClass() {
        val config = phoneMapsforgeTileCacheConfig(768, 4, 512, 160L * MEBIBYTE)

        assertTrue(config.constrainedMemory)
        assertEquals(8L * MEBIBYTE, config.memoryBudgetBytes)
        assertEquals(3, config.firstLevelTiles)
    }

    @Test
    fun tileCapacityAccountsForTheBitmapPixelFormat() {
        val rgb565 = phoneMapsforgeTileCacheConfig(768, 2, 512, 512L * MEBIBYTE)
        val argb8888 = phoneMapsforgeTileCacheConfig(768, 4, 512, 512L * MEBIBYTE)

        assertEquals(28, rgb565.firstLevelTiles)
        assertEquals(14, argb8888.firstLevelTiles)
    }

    @Test
    fun cacheDiagnosticsRetainActualConfigurationAndLabelBitmapBytesAsAnEstimate() {
        val config = phoneMapsforgeTileCacheConfig(768, 4, 128, 512L * MEBIBYTE)
        val actualCapacity = 2

        assertEquals(768, config.tileSizePx)
        assertEquals(4, config.bytesPerPixel)
        assertEquals(8L * MEBIBYTE, config.memoryBudgetBytes)
        assertEquals(4_718_592L, phoneMapsforgeEstimatedFirstLevelBitmapBytes(768, 4, actualCapacity))
        assertTrue(config.estimatedFirstLevelBitmapBytes < config.memoryBudgetBytes)
    }

    @Test
    fun smallTilesRetainTheExistingMaximumCapacities() {
        val regular = phoneMapsforgeTileCacheConfig(128, 2, 512, 512L * MEBIBYTE)
        val constrained = phoneMapsforgeTileCacheConfig(128, 2, 128, 512L * MEBIBYTE)

        assertEquals(256, regular.firstLevelTiles)
        assertEquals(80, constrained.firstLevelTiles)
    }

    @Test
    fun retainedTilePixelsFitTheBudgetAcrossDensitiesAndHeapSizes() {
        listOf(256, 512, 768, 1_024).forEach { tileSize ->
            listOf(2, 4).forEach { bytesPerPixel ->
                listOf(128, 256, 512).forEach { heapMb ->
                    val config =
                        phoneMapsforgeTileCacheConfig(
                            tileSize,
                            bytesPerPixel,
                            memoryClassMb = heapMb,
                            maxHeapBytes = heapMb * MEBIBYTE,
                            tilesPerScreen = phoneMapsforgeTilesPerScreen(1_440, 3_120, tileSize),
                        )

                    assertTrue(config.firstLevelTiles > 0)
                    assertTrue(config.memoryBudgetBytes <= 64L * MEBIBYTE)
                    assertTrue(
                        config.firstLevelTiles * tileSize.toLong() * tileSize * bytesPerPixel <=
                            config.memoryBudgetBytes,
                    )
                }
            }
        }
    }

    @Test
    fun tilesPerScreenCoverTheRotatedFrameBufferDiagonal() {
        assertEquals(16, phoneMapsforgeTilesPerScreen(720, 1_336, 512))
        assertEquals(25, phoneMapsforgeTilesPerScreen(1_080, 2_400, 672))
        assertEquals(36, phoneMapsforgeTilesPerScreen(1_344, 2_992, 768))
        assertEquals(
            phoneMapsforgeTilesPerScreen(1_080, 2_400, 672),
            phoneMapsforgeTilesPerScreen(2_400, 1_080, 672),
        )
    }

    @Test
    fun unknownViewOrTileSizeHasNoScreenTileCount() {
        assertEquals(0, phoneMapsforgeTilesPerScreen(0, 2_400, 672))
        assertEquals(0, phoneMapsforgeTilesPerScreen(1_080, 0, 672))
        assertEquals(0, phoneMapsforgeTilesPerScreen(1_080, 2_400, 0))
    }

    @Test
    fun aRegularPhoneWithDenseTilesRetainsTwoScreens() {
        // 1080x2400 at 672 px tiles: the 16 MiB heap budget alone holds 18 tiles, less than one screen.
        val config = phoneMapsforgeTileCacheConfig(672, 2, 256, 256L * MEBIBYTE, tilesPerScreen = 25)

        assertFalse(config.constrainedMemory)
        assertEquals(50, config.firstLevelTiles)
        assertEquals(25, config.tilesPerScreen)
        assertEquals(config.estimatedFirstLevelBitmapBytes, config.memoryBudgetBytes)
    }

    @Test
    fun theScreenFloorStaysWithinItsPixelCap() {
        val config = phoneMapsforgeTileCacheConfig(896, 4, 512, 512L * MEBIBYTE, tilesPerScreen = 36)

        assertEquals(20, config.firstLevelTiles)
        assertTrue(config.estimatedFirstLevelBitmapBytes <= 64L * MEBIBYTE)
        assertTrue(config.estimatedFirstLevelBitmapBytes <= config.memoryBudgetBytes)
    }

    @Test
    fun constrainedMemoryIgnoresTheScreenFloor() {
        val config = phoneMapsforgeTileCacheConfig(768, 4, 128, 512L * MEBIBYTE, tilesPerScreen = 25)

        assertTrue(config.constrainedMemory)
        assertEquals(8L * MEBIBYTE, config.memoryBudgetBytes)
        assertEquals(3, config.firstLevelTiles)
    }

    @Test
    fun theScreenFloorNeverLowersTheHeapBasedCapacity() {
        val config = phoneMapsforgeTileCacheConfig(256, 2, 512, 512L * MEBIBYTE, tilesPerScreen = 9)

        assertEquals(256, config.firstLevelTiles)
        assertEquals(32L * MEBIBYTE, config.memoryBudgetBytes)
    }

    @Test
    fun aNegativeScreenTileCountIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            phoneMapsforgeTileCacheConfig(512, 2, 512, 512L * MEBIBYTE, tilesPerScreen = -1)
        }
    }

    @Test
    fun invalidTileDimensionsAndPixelFormatsAreRejected() {
        listOf(0 to 4, -256 to 4, 256 to 0, 256 to -2).forEach { (tileSize, bytesPerPixel) ->
            assertThrows(IllegalArgumentException::class.java) {
                phoneMapsforgeTileCacheConfig(tileSize, bytesPerPixel, 512, 512L * MEBIBYTE)
            }
        }
    }

    @Test
    fun aTileLargerThanTheBudgetIsRejectedInsteadOfExceedingIt() {
        assertThrows(IllegalArgumentException::class.java) {
            phoneMapsforgeTileCacheConfig(4_096, 4, 128, 128L * MEBIBYTE)
        }
    }

    @Test
    fun visibleTilesRemainReadableAfterEvictionFromTheFirstLevel() {
        val memory = InMemoryTileCache(1)
        val backing = InMemoryTileCache(3)
        val cache = PhoneMapsforgeTileCache(memory, backing)
        val tiles = (0..2).associate { Job(Tile(it, 0, 12, 256), false) to TestTileBitmap() }
        try {
            cache.setWorkingSet(tiles.keys)
            tiles.forEach { (job, bitmap) -> cache.put(job, bitmap) }
            assertFalse(memory.containsKey(tiles.keys.first()))
            cache.setWorkingSet(tiles.keys)
            tiles.forEach { (job, bitmap) ->
                val retrieved = cache.getImmediately(job)
                try {
                    assertSame(bitmap, retrieved)
                    assertEquals(1, cache.capacityFirstLevel)
                } finally {
                    retrieved?.decrementRefCount()
                }
            }
            assertNull(cache.getImmediately(Job(Tile(3, 0, 12, 256), false)))
        } finally {
            cache.destroy()
        }
    }

    @Test
    fun withTotalRamKnownAGalaxyS8ActiveRetainsSixScreensAndFallsBackToTwo() {
        // 1440x2960 at 512 px RGB565 tiles, 256 MiB heap, 4 GB RAM: the capture held 50 tiles.
        val config =
            phoneMapsforgeTileCacheConfig(
                512,
                2,
                PhoneMapsforgeDeviceMemory(192, 256L * MEBIBYTE, 4L * GIBIBYTE),
                tilesPerScreen = 25,
            )

        assertFalse(config.constrainedMemory)
        assertEquals(150, config.firstLevelTiles)
        assertEquals(50, config.pressureFirstLevelTiles)
        assertEquals(75L * MEBIBYTE, config.memoryBudgetBytes)
    }

    @Test
    fun theRamBasedCapacityStaysWithinItsPixelCap() {
        val dense =
            phoneMapsforgeTileCacheConfig(
                672,
                2,
                PhoneMapsforgeDeviceMemory(256, 256L * MEBIBYTE, 8L * GIBIBYTE),
                tilesPerScreen = 25,
            )
        val twoGigabytes =
            phoneMapsforgeTileCacheConfig(
                512,
                2,
                PhoneMapsforgeDeviceMemory(192, 256L * MEBIBYTE, 2L * GIBIBYTE),
                tilesPerScreen = 25,
            )

        assertEquals(111, dense.firstLevelTiles)
        assertTrue(dense.estimatedFirstLevelBitmapBytes <= 96L * MEBIBYTE)
        assertEquals(50, dense.pressureFirstLevelTiles)
        assertEquals(128, twoGigabytes.firstLevelTiles)
        assertTrue(twoGigabytes.estimatedFirstLevelBitmapBytes <= 64L * MEBIBYTE)
    }

    @Test
    fun theRamBasedCapacityKeepsTheTileMaximum() {
        val config =
            phoneMapsforgeTileCacheConfig(
                256,
                2,
                PhoneMapsforgeDeviceMemory(512, 512L * MEBIBYTE, 12L * GIBIBYTE),
                tilesPerScreen = 64,
            )

        assertEquals(256, config.firstLevelTiles)
        assertEquals(256, config.pressureFirstLevelTiles)
    }

    @Test
    fun constrainedMemoryAndUnknownRamKeepTheirEarlierCapacity() {
        val constrained =
            phoneMapsforgeTileCacheConfig(
                768,
                4,
                PhoneMapsforgeDeviceMemory(128, 512L * MEBIBYTE, 4L * GIBIBYTE),
                tilesPerScreen = 25,
            )
        val unknownRam = phoneMapsforgeTileCacheConfig(672, 2, 256, 256L * MEBIBYTE, tilesPerScreen = 25)

        assertEquals(3, constrained.firstLevelTiles)
        assertEquals(3, constrained.pressureFirstLevelTiles)
        assertEquals(50, unknownRam.firstLevelTiles)
        assertEquals(50, unknownRam.pressureFirstLevelTiles)
    }

    @Test
    fun shrinkingEvictsTheOldestTilesFromMemoryAndTheDiskLevelStillServesThem() {
        val memory = InMemoryTileCache(4)
        val backing = InMemoryTileCache(8)
        val cache = PhoneMapsforgeTileCache(memory, backing)
        val jobs = (0..3).map { Job(Tile(it, 0, 12, 256), false) }
        try {
            cache.setWorkingSet(jobs.toSet())
            jobs.forEach { cache.put(it, TestTileBitmap()) }
            cache.setWorkingSet(emptySet())

            assertEquals(4, cache.shrinkFirstLevel(2))
            assertNull(cache.shrinkFirstLevel(2))

            assertEquals(2, cache.capacityFirstLevel)
            assertFalse(memory.containsKey(jobs[0]))
            assertTrue(memory.containsKey(jobs[3]))
            val reread = cache.get(jobs[0])
            assertTrue(reread != null)
            reread?.decrementRefCount()
        } finally {
            cache.destroy()
        }
        assertNull(cache.shrinkFirstLevel(1))
    }

    @Test
    fun memoryPressureShrinksWhenRunningLowOrInTheBackgroundButNotWhenOnlyHidden() {
        val shrinks = listOf(5, 10, 15, 20, 40, 60, 80).filter(::phoneMapsforgeTileCacheShrinksAt)

        assertEquals(listOf(10, 15, 40, 60, 80), shrinks)
    }

    private class TestTileBitmap : TileBitmap {
        private var references = 1
        private var timestamp = 0L

        override fun getMutex(): Any = this

        override fun incrementRefCount() {
            references++
        }

        override fun decrementRefCount() {
            references--
        }

        override fun isDestroyed(): Boolean = references == 0

        override fun getWidth(): Int = 256

        override fun getHeight(): Int = 256

        override fun getTimestamp(): Long = timestamp

        override fun setTimestamp(timestamp: Long) {
            this.timestamp = timestamp
        }

        override fun isExpired(): Boolean = false

        override fun setExpiration(expiration: Long) = Unit

        override fun compress(outputStream: OutputStream): Unit = error("Rendering is outside this cache test.")

        override fun scaleTo(
            width: Int,
            height: Int,
        ): Unit = error("Rendering is outside this cache test.")

        override fun setBackgroundColor(color: Int): Unit = error("Rendering is outside this cache test.")
    }

    private companion object {
        const val MEBIBYTE = 1024L * 1024L
        const val GIBIBYTE = 1024L * MEBIBYTE
    }
}
