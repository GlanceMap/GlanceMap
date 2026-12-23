package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.map.layer.hills.DemFile
import org.mapsforge.map.layer.hills.HgtFileInfo
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import kotlin.math.abs

/** Runs Mapsforge's shading with the phone's settings; a shade is 0 (clear) to 255 (darkest). */
class PhoneHillshadeAlgorithmTest {
    @Test
    fun flatGroundGetsNoShade() {
        val shades = shade { _, _ -> 700 }

        assertEquals(0, shades.max())
    }

    @Test
    fun slopesFacingTheLightStayClearWhileOppositeSlopesDarken() {
        // Ridges running south-west to north-east, about 60% steep on both sides.
        val shades = shade { row, column -> 393 * abs((row + column) % RIDGE_PERIOD - RIDGE_PERIOD / 2) }

        // Away from the crests and valley bottoms, where one cell spans both sides.
        val southEast = shades.filterIndexed { index, _ -> ridgePosition(index) in 2..16 }
        val northWest = shades.filterIndexed { index, _ -> ridgePosition(index) in 22..36 }

        assertTrue("lit slope shade ${northWest.max()}", northWest.max() <= 5)
        assertTrue("shaded slope shade ${southEast.min()}", southEast.min() >= 180)
    }

    private fun ridgePosition(index: Int): Int = (index / AXIS + index % AXIS) % RIDGE_PERIOD

    private fun shade(height: (row: Int, column: Int) -> Int): List<Int> {
        val samples = ByteBuffer.allocate((AXIS + 1) * (AXIS + 1) * 2)
        for (row in 0..AXIS) {
            for (column in 0..AXIS) samples.putShort(height(row, column).toShort())
        }
        val dem = MemoryDemFile(samples.array())
        val tile = object : HgtFileInfo(dem, 47.0, 11.0, 48.0, 12.0, dem.size) {}
        val algorithm = phoneHillshadeAlgorithm()
        try {
            val result = algorithm.transformToByteBuffer(tile, 0, 14, PIXELS_PER_DEGREE, PIXELS_PER_DEGREE)
            assertEquals(AXIS, result.width)
            return result.bytes.map { it.toInt() and 0xff }
        } finally {
            algorithm.interruptAndDestroy()
        }
    }

    private class MemoryDemFile(
        private val bytes: ByteArray,
    ) : DemFile {
        override fun getName(): String = "N47E011.hgt"

        override fun getSize(): Long = bytes.size.toLong()

        override fun openInputStream(bufferSize: Int): InputStream = ByteArrayInputStream(bytes)

        override fun asStream(): InputStream = ByteArrayInputStream(bytes)

        override fun asRawStream(): InputStream = ByteArrayInputStream(bytes)
    }

    private companion object {
        const val AXIS = 120
        const val RIDGE_PERIOD = 40
        const val PIXELS_PER_DEGREE = 20_000.0
    }
}
