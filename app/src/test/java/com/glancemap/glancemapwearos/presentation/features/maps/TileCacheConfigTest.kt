package com.glancemap.glancemapwearos.presentation.features.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TileCacheConfigTest {
    private val mb = 1024L * 1024L
    private val argbTileBytes = 256L * 256L * 4L

    private fun config(
        tileSize: Int,
        bytesPerPixel: Int,
        heapMb: Long,
        memoryClassMb: Int,
    ): TileCacheConfig =
        computeTileCacheConfig(
            tileSize = tileSize,
            bytesPerPixel = bytesPerPixel,
            maxHeapBytes = heapMb * mb,
            memoryClassMb = memoryClassMb,
        )

    @Test
    fun lowMemoryClassGetsTheConstrainedBudgetAndShortPrewarm() {
        val config = config(tileSize = 256, bytesPerPixel = 4, heapMb = 192, memoryClassMb = 128)

        assertTrue(config.constrainedMemory)
        assertEquals(8 * mb, config.memoryBudgetBytes)
        assertEquals((8 * mb / argbTileBytes).toInt(), config.firstLevelTiles)
        assertEquals(0, config.startupPrewarmTileMargin)
        assertEquals(4_000L, config.startupPrewarmDurationMs)
    }

    @Test
    fun largeHeapGetsTheFullBudgetCappedAt32Mb() {
        val config = config(tileSize = 256, bytesPerPixel = 4, heapMb = 1024, memoryClassMb = 512)

        assertFalse(config.constrainedMemory)
        assertEquals(32 * mb, config.memoryBudgetBytes)
        assertEquals(128, config.firstLevelTiles)
        assertEquals(1, config.startupPrewarmTileMargin)
        assertEquals(8_000L, config.startupPrewarmDurationMs)
        assertEquals(2, config.startupPrewarmZoomPlus)
        assertEquals(2, config.startupPrewarmZoomMinus)
    }

    @Test
    fun unknownMemoryClassFallsBackToTheHeapLimit() {
        val config = config(tileSize = 256, bytesPerPixel = 4, heapMb = 160, memoryClassMb = 0)

        assertTrue(config.constrainedMemory)
    }

    @Test
    fun tileCountStaysWithinTheConstrainedBounds() {
        val tiny = config(tileSize = 512, bytesPerPixel = 4, heapMb = 64, memoryClassMb = 64)
        val rgb565 = config(tileSize = 128, bytesPerPixel = 2, heapMb = 128, memoryClassMb = 96)

        assertEquals(24, tiny.firstLevelTiles)
        assertEquals(80, rgb565.firstLevelTiles)
    }
}
