package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapterhornMissingTiles
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineDemTileId
import com.glancemap.glancemapcompanionapp.map.terrain.phoneTerrariumElevation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapterhornFallbackTilesTest {
    @Test
    fun onlyMapterhornElevationTilesAreRecognised() {
        assertEquals(
            PhoneOnlineDemTileId(15, 17000, 11800),
            phoneMapterhornTilePath("tiles.mapterhorn.com", "/15/17000/11800.webp"),
        )
        assertNull(phoneMapterhornTilePath("tiles.example.org", "/15/17000/11800.webp"))
        assertNull(phoneMapterhornTilePath("tiles.mapterhorn.com", "/15/17000/11800.png"))
        assertNull(phoneMapterhornTilePath("tiles.mapterhorn.com", "/attribution.json"))
    }

    @Test
    fun aChildTileIsItsQuarterOfTheParentResampledBetweenPixelCentres() {
        val size = 4
        // Heights rise 10 m per parent pixel eastwards and 100 m southwards.
        val parent = FloatArray(size * size) { (it % size) * 10f + (it / size) * 100f }
        val child = phoneMapterhornChildHeights(parent, size, levels = 1, childX = 1, childY = 0)
        // Child pixel 0 sits at parent x 1.75, y -0.25 (clamped to the top row).
        assertEquals(17.5f, child[0], 0.0001f)
        // Child pixel (1, 1) sits at parent x 2.25, y 0.25.
        assertEquals(22.5f + 25f, child[size + 1], 0.0001f)
        // The east edge repeats the parent's last column.
        assertEquals(30f, child[size - 1], 0.0001f)
        // Zero levels is the parent itself.
        assertEquals(parent.toList(), phoneMapterhornChildHeights(parent, size, 0, 0, 0).toList())
    }

    @Test
    fun voidParentPixelsStayOutOfTheWeightingAndAllVoidStaysVoid() {
        val parent = floatArrayOf(100f, Float.NaN, Float.NaN, Float.NaN)
        val child = phoneMapterhornChildHeights(parent, 2, levels = 1, childX = 0, childY = 0)
        child.forEach { assertEquals(100f, it, 0.0001f) }
        val empty = phoneMapterhornChildHeights(FloatArray(4) { Float.NaN }, 2, 1, 1, 1)
        assertTrue(empty.all { it.isNaN() })
    }

    @Test
    fun terrariumPixelsDecodeBackToTheirHeights() {
        val heights = floatArrayOf(0f, 2523.265625f, -12.5f, 4808.7f, Float.NaN)
        val pixels = phoneTerrariumPixels(heights)
        heights.take(4).forEachIndexed { index, height ->
            assertEquals(height.toDouble(), phoneTerrariumElevation(pixels[index])!!, 1.0 / 256.0)
        }
        assertNull(phoneTerrariumElevation(pixels[4]))
    }

    @Test
    fun requestsUnderAMissingTileStartAtItsParent() {
        val missing = PhoneMapterhornMissingTiles()
        val fine = PhoneOnlineDemTileId(17, 68000, 47200)
        assertEquals(fine, missing.startTile(fine))
        val zoom14 = PhoneOnlineDemTileId(14, 68000 shr 3, 47200 shr 3)
        missing.markMissing(zoom14)
        assertEquals(zoom14.parent(), missing.startTile(fine))
        assertTrue(missing.isMissing(zoom14))
        assertFalse(missing.isMissing(fine))
        // A coarser missing ancestor wins.
        missing.markMissing(zoom14.parent()!!)
        assertEquals(PhoneOnlineDemTileId(12, 68000 shr 5, 47200 shr 5), missing.startTile(fine))
    }
}
