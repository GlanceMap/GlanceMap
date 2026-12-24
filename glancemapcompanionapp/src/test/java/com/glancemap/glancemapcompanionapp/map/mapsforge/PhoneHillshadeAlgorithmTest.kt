package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.map.layer.hills.AdaptiveClasyHillShading
import org.mapsforge.map.layer.hills.DemFile
import org.mapsforge.map.layer.hills.HgtFileInfo
import java.io.ByteArrayInputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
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

    @Test
    fun aShadingStoppedHalfwayIsNotHandedBackAsBlankGround() {
        val reading = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        val algorithm = phoneHillshadeAlgorithm()
        val dem =
            MemoryDemFile(slope()) { stream ->
                object : FilterInputStream(stream) {
                    override fun read(): Int {
                        reading.countDown()
                        stopped.await()
                        return super.read()
                    }

                    override fun read(
                        buffer: ByteArray,
                        offset: Int,
                        length: Int,
                    ): Int {
                        reading.countDown()
                        stopped.await()
                        return super.read(buffer, offset, length)
                    }
                }
            }
        val drawing = Executors.newSingleThreadExecutor()
        try {
            val shades = drawing.submit(Callable { runCatching { algorithm.shades(dem) } })
            assertTrue(reading.await(5, TimeUnit.SECONDS))
            algorithm.interruptAndDestroy()
            stopped.countDown()

            val result = shades.get(5, TimeUnit.SECONDS)
            assertTrue("shades ${result.getOrNull()?.max()}", result.isFailure)
        } finally {
            drawing.shutdownNow()
        }
    }

    @Test
    fun elevationThatCannotBeReadIsNotHandedBackAsBlankGround() {
        val algorithm = phoneHillshadeAlgorithm()
        val broken =
            MemoryDemFile(slope()) {
                object : InputStream() {
                    override fun read(): Int = throw IOException("card removed")
                }
            }
        try {
            val result = runCatching { algorithm.shades(broken) }
            assertTrue("shades ${result.getOrNull()?.max()}", result.isFailure)
            assertTrue(algorithm.shades(MemoryDemFile(slope())).min() > 0)
        } finally {
            algorithm.interruptAndDestroy()
        }
    }

    private fun ridgePosition(index: Int): Int = (index / AXIS + index % AXIS) % RIDGE_PERIOD

    private fun shade(height: (row: Int, column: Int) -> Int): List<Int> {
        val algorithm = phoneHillshadeAlgorithm()
        try {
            return algorithm.shades(MemoryDemFile(elevation(height)))
        } finally {
            algorithm.interruptAndDestroy()
        }
    }

    private fun AdaptiveClasyHillShading.shades(dem: DemFile): List<Int> {
        val tile = object : HgtFileInfo(dem, 47.0, 11.0, 48.0, 12.0, dem.size) {}
        val result = transformToByteBuffer(tile, 0, 14, PIXELS_PER_DEGREE, PIXELS_PER_DEGREE)
        assertEquals(AXIS, result.width)
        return result.bytes.map { it.toInt() and 0xff }
    }

    /** Ground falling to the south-east, away from the light. */
    private fun slope(): ByteArray = elevation { row, column -> 200 * (2 * AXIS - row - column) / 2 }

    private fun elevation(height: (row: Int, column: Int) -> Int): ByteArray {
        val samples = ByteBuffer.allocate((AXIS + 1) * (AXIS + 1) * 2)
        for (row in 0..AXIS) {
            for (column in 0..AXIS) samples.putShort(height(row, column).toShort())
        }
        return samples.array()
    }

    private class MemoryDemFile(
        private val bytes: ByteArray,
        private val wrap: (InputStream) -> InputStream = { it },
    ) : DemFile {
        override fun getName(): String = "N47E011.hgt"

        override fun getSize(): Long = bytes.size.toLong()

        override fun openInputStream(bufferSize: Int): InputStream = wrap(ByteArrayInputStream(bytes))

        override fun asStream(): InputStream = wrap(ByteArrayInputStream(bytes))

        override fun asRawStream(): InputStream = wrap(ByteArrayInputStream(bytes))
    }

    private companion object {
        const val AXIS = 120
        const val RIDGE_PERIOD = 40
        const val PIXELS_PER_DEGREE = 20_000.0
    }
}
