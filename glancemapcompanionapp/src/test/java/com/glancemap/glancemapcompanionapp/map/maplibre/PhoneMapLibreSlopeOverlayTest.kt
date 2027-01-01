package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.terrain.phoneSlopeBandColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sinh
import kotlin.math.tan

class PhoneMapLibreSlopeOverlayTest {
    private val size = 8
    private val zoom = 12
    private val tileY = 1446

    /** A plane rising [degrees] to the east, sampled at the tile's own ground resolution row by row. */
    private fun eastwardPlane(degrees: Double): FloatArray {
        val heights = FloatArray(size * size)
        val tilesAcross = (1 shl zoom).toDouble()
        for (row in 0 until size) {
            val mercator = PI - 2.0 * PI * (tileY + (row + 0.5) / size) / tilesAcross
            val metersPerPixel = 40_075_016.686 * cos(atan(sinh(mercator))) / (tilesAcross * size)
            for (column in 0 until size) {
                heights[row * size + column] = (column * metersPerPixel * tan(Math.toRadians(degrees))).toFloat()
            }
        }
        return heights
    }

    @Test
    fun slopeTilesUseTheOfflineSlopeBands() {
        val pixels = phoneSlopeTilePixels(eastwardPlane(32.0), size, zoom, tileY, opacityPercent = 100)
        val inner = pixels[3 * size + 3]
        assertEquals(phoneSlopeBandColor(32.0, 100) ushr 24, inner ushr 24)
        assertEquals(148, inner ushr 24)
    }

    @Test
    fun gentleGroundAndMissingHeightsStayTransparent() {
        assertEquals(0, phoneSlopeTilePixels(eastwardPlane(10.0), size, zoom, tileY)[3 * size + 3] ushr 24)
        val holes = eastwardPlane(40.0).also { it[3 * size + 4] = Float.NaN }
        assertEquals(0, phoneSlopeTilePixels(holes, size, zoom, tileY)[3 * size + 3])
    }

    @Test
    fun onlySlopeTilePathsAreAnswered() {
        assertEquals(Triple(12, 2135, 1446), phoneSlopeTilePath("/12/2135/1446.png"))
        assertNull(phoneSlopeTilePath("/12/2135.png"))
        assertNull(phoneSlopeTilePath("/x/1/2.png"))
        assertEquals(Triple(17, 1, 2), phoneSlopeTilePath("/17/1/2.png"))
        assertNull(phoneSlopeTilePath("/18/1/2.png"))
    }
}
