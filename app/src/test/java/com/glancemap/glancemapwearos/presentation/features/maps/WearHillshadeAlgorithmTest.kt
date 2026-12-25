package com.glancemap.glancemapwearos.presentation.features.maps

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

/** Runs Mapsforge's shading with the watch's settings; a shade is 0 (clear) to 255 (darkest). */
class WearHillshadeAlgorithmTest {
    private val algorithm = createWearHillShadingAlgorithm()

    @Test
    fun aShadingStoppedHalfwayIsNotHandedBackAsBlankGround() {
        val reading = CountDownLatch(1)
        val stopped = CountDownLatch(1)
        val dem =
            MemoryDemFile { stream ->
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

        // The watch keeps the same shading for the next layer.
        assertTrue(algorithm.shades(MemoryDemFile()).min() > 0)
        algorithm.interruptAndDestroy()
    }

    @Test
    fun elevationThatCannotBeReadIsNotHandedBackAsBlankGround() {
        val broken =
            MemoryDemFile {
                object : InputStream() {
                    override fun read(): Int = throw IOException("unreadable")
                }
            }
        try {
            val result = runCatching { algorithm.shades(broken) }
            assertTrue("shades ${result.getOrNull()?.max()}", result.isFailure)
            assertTrue(algorithm.shades(MemoryDemFile()).min() > 0)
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
    private class MemoryDemFile(
        private val wrap: (InputStream) -> InputStream = { it },
    ) : DemFile {
        private val bytes =
            ByteBuffer
                .allocate((AXIS + 1) * (AXIS + 1) * 2)
                .apply {
                    for (row in 0..AXIS) {
                        for (column in 0..AXIS) putShort((100 * (2 * AXIS - row - column)).toShort())
                    }
                }.array()

        override fun getName(): String = "N47E011.hgt"

        override fun getSize(): Long = bytes.size.toLong()

        override fun openInputStream(bufferSize: Int): InputStream = wrap(ByteArrayInputStream(bytes))

        override fun asStream(): InputStream = wrap(ByteArrayInputStream(bytes))

        override fun asRawStream(): InputStream = wrap(ByteArrayInputStream(bytes))
    }

    private companion object {
        const val AXIS = 120
        const val PIXELS_PER_DEGREE = 20_000.0
    }
}
