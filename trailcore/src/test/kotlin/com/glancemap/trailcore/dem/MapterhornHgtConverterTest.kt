package com.glancemap.trailcore.dem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

class MapterhornHgtConverterTest {
    private val size = MAPTERHORN_TILE_SIZE

    @Test
    fun tileNamesParseBothHemispheres() {
        assertEquals(HgtTileId(45, 6), HgtTileId.parse("N45E006"))
        assertEquals(HgtTileId(-1, -1), HgtTileId.parse("s01w001"))
        assertEquals("S01W001", HgtTileId(-1, -1).name)
        assertEquals("N00E000", HgtTileId(0, 0).name)
        assertNull(HgtTileId.parse("N45E06"))
        assertNull(HgtTileId.parse("N90E000"))
    }

    @Test
    fun planCoversTheTileWithItsBilinearNeighbours() {
        val standard = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD)
        val detailed = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.DETAILED)

        // 6°E..7°E at zoom 10 spans x 529.07..531.91; 45°N..46°N spans y 364.3..368.4.
        assertEquals(529..531, standard.tileXRange)
        assertEquals(364..368, standard.tileYRange)
        assertEquals(15, standard.tiles.size)
        assertEquals(MapterhornTileId(10, 529, 364), standard.tiles.first())
        assertTrue(detailed.tiles.size in 40..80)
        assertTrue(
            standard.rowPixels
                .toList()
                .zipWithNext()
                .all { (north, south) -> south > north },
        )
        // The west and east edges of neighbouring tiles fall on the same pixel position.
        val east = MapterhornHgtPlan(HgtTileId(45, 7), HgtResolution.STANDARD)
        assertEquals(standard.columnPixels.last(), east.columnPixels.first(), 1e-9)
    }

    @Test
    fun linearTerrainIsReproducedExactlyAndEachTileIsReadOnce() {
        val plan = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD)
        val reads = mutableMapOf<MapterhornTileId, Int>()
        val converter =
            MapterhornHgtConverter(plan) { id ->
                reads.merge(id, 1, Int::plus)
                linearTile(id)
            }

        val output = ByteArrayOutputStream()
        val stats = converter.write(output)
        val samples = ByteBuffer.wrap(output.toByteArray())

        assertEquals(1201 * 1201 * 2, output.size())
        assertEquals(plan.tiles.toSet(), reads.keys)
        assertTrue(reads.values.all { it == 1 })
        assertEquals(0, stats.voidSamples)
        assertTrue(stats.hasLand)
        for (row in listOf(0, 1, 300, 600, 1199, 1200)) {
            for (column in listOf(0, 1, 455, 600, 1199, 1200)) {
                val expected = linearHeight(plan.columnPixels[column], plan.rowPixels[row]).roundToInt()
                assertEquals("row $row column $column", expected, samples.getShort((row * 1201 + column) * 2).toInt())
            }
        }
    }

    @Test
    fun missingTileLeavesVoidOnlyWhereNoNeighbourHasData() {
        val plan = MapterhornHgtPlan(HgtTileId(45, 6), HgtResolution.STANDARD)
        val missing = MapterhornTileId(10, 530, 364)
        val output = ByteArrayOutputStream()
        val stats = MapterhornHgtConverter(plan) { id -> if (id == missing) null else flatTile(1500f) }.write(output)
        val samples = ByteBuffer.wrap(output.toByteArray())

        assertTrue(stats.voidSamples > 0)
        val values = (0 until 1201 * 1201).map { samples.getShort(it * 2) }
        // Samples beside the hole interpolate from the data they have, so nothing but 1500 m and void appears.
        assertEquals(setOf<Short>(1500, HGT_VOID), values.toSet())
        assertEquals(stats.voidSamples, values.count { it == HGT_VOID })
    }

    @Test
    fun seaOnlyTileHasNoLand() {
        val plan = MapterhornHgtPlan(HgtTileId(40, -30), HgtResolution.STANDARD)
        val stats = MapterhornHgtConverter(plan) { flatTile(0f) }.write(ByteArrayOutputStream())

        assertFalse(stats.hasLand)
        assertEquals(0, stats.voidSamples)
    }

    @Test
    fun allTilesMissingIsAllVoid() {
        val plan = MapterhornHgtPlan(HgtTileId(40, -30), HgtResolution.STANDARD)
        val stats = MapterhornHgtConverter(plan) { null }.write(ByteArrayOutputStream())

        assertFalse(stats.hasLand)
        assertEquals(stats.samples, stats.voidSamples)
    }

    @Test
    fun bilinearSkipsCornersWithoutData() {
        assertEquals(100, bilinear(floatArrayOf(100f, Float.NaN, 100f, Float.NaN), 0.5, 0.5))
        assertEquals(150, bilinear(floatArrayOf(100f, 200f, 100f, 200f), 0.5, 0.25))
        assertEquals(HGT_VOID.toInt(), bilinear(FloatArray(4) { Float.NaN }, 0.5, 0.5))
        assertEquals(-12, bilinear(FloatArray(4) { -12f }, 0.0, 0.0))
    }

    @Test
    fun terrariumDecodingMatchesTheEncoding() {
        // 1000 m: 33768 = 131 * 256 + 232.
        assertEquals(1000f, terrariumHeight(0xff83e800.toInt()), 0.001f)
        assertEquals(0f, terrariumHeight(0xff800000.toInt()), 0.001f)
        assertTrue(terrariumHeight(0x00000000).isNaN())
        assertTrue(terrariumHeight(0xff000000.toInt()).isNaN())
    }

    private fun linearHeight(
        x: Double,
        y: Double,
    ): Double = 200.0 + 0.004 * x + 0.002 * y

    private fun linearTile(id: MapterhornTileId): FloatArray =
        FloatArray(size * size) { index ->
            linearHeight((id.x * size + index % size).toDouble(), (id.y * size + index / size).toDouble()).toFloat()
        }

    private fun flatTile(height: Float): FloatArray = FloatArray(size * size) { height }
}
