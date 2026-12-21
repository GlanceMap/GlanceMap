package com.glancemap.glancemapcompanionapp.map.terrain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TerrariumTilesTest {
    @Test
    fun terrariumRoundTripKeepsElevationToAFractionOfAMetre() {
        listOf(-430.5f, 0f, 1.25f, 848.7f, 4807.81f, 8848.86f).forEach { elevation ->
            val pixel = terrariumPixel(elevation)

            assertEquals(0xff, pixel ushr 24)
            // 1/256 m steps, plus float rounding near 40 000.
            assertEquals(elevation, terrariumElevation(pixel), 0.01f)
        }
    }

    @Test
    fun terrariumMatchesTheMapzenFormula() {
        // 1000 m = 33768 = 131 * 256 + 232.
        val pixel = terrariumPixel(1000f)

        assertEquals(131, pixel shr 16 and 0xff)
        assertEquals(232, pixel shr 8 and 0xff)
        assertEquals(0, pixel and 0xff)
    }

    @Test
    fun voidsTakeTheirRowNeighboursAndEmptyRowsTheNearestRow() {
        val nan = Float.NaN
        val values =
            floatArrayOf(
                nan,
                nan,
                nan,
                nan,
                5f,
                nan,
                1f,
                nan,
                3f,
            )

        fillVoids(values, 3)

        assertArrayEquals(floatArrayOf(5f, 5f, 5f, 5f, 5f, 5f, 1f, 1f, 3f), values, 0f)
    }

    @Test
    fun tileWithoutDataIsNotMade() {
        val nothing =
            object : ReliefElevations {
                override fun elevationAt(
                    latitude: Double,
                    longitude: Double,
                ) = Float.NaN

                override fun samplesPerDegree(
                    latitude: Double,
                    longitude: Double,
                ): Int? = null
            }

        assertNull(hillshadeTileElevations(ReliefTile(11, 1062, 724), nothing, size = 8))
    }

    @Test
    fun tileHalfCoveredIsFilledWithoutCliffs() {
        val tile = ReliefTile(11, 1062, 724)
        val middle = tile.longitude(0.5)
        val halfCovered =
            object : ReliefElevations {
                override fun elevationAt(
                    latitude: Double,
                    longitude: Double,
                ) = if (longitude < middle) 1200f else Float.NaN

                override fun samplesPerDegree(
                    latitude: Double,
                    longitude: Double,
                ): Int = 1200
            }

        val values = requireNotNull(hillshadeTileElevations(tile, halfCovered, size = 8))

        assertTrue(values.all { it == 1200f })
    }

    @Test
    fun tileAtFindsTheTileHoldingThePoint() {
        val tile = reliefTileAt(12, 45.832, 6.865)

        assertTrue(6.865 in tile.longitude(0.0)..tile.longitude(1.0))
        assertTrue(45.832 in tile.latitude(1.0)..tile.latitude(0.0))
        assertEquals(ReliefTile(0, 0, 0), reliefTileAt(0, 89.9, 179.9))
    }

    @Test
    fun coveringListsTheAreaAndItsRingNearestFirst() {
        val area = ReliefArea(south = 45.80, west = 6.80, north = 45.86, east = 6.90)
        val inside = reliefTilesCovering(area, 12)
        val withRing = reliefTilesCovering(area, 12, margin = 1)

        val centre = reliefTileAt(12, 45.83, 6.85)
        assertTrue(centre in inside)
        assertTrue(withRing.containsAll(inside))
        val xs = inside.map { it.x }
        val ys = inside.map { it.y }
        assertEquals((xs.max() - xs.min() + 3) * (ys.max() - ys.min() + 3), withRing.size)
        assertTrue(withRing.first() in inside)
    }

    @Test
    fun hillshadeZoomIsTheCameraZoomPlusOneWithinTheSourceLevels() {
        assertEquals(11, hillshadeTileZoom(15.2, minZoom = 9, maxZoom = 11))
        assertEquals(12, hillshadeTileZoom(11.4, minZoom = 9, maxZoom = 12))
        assertEquals(9, hillshadeTileZoom(8.0, minZoom = 9, maxZoom = 11))
        assertNull(hillshadeTileZoom(7.2, minZoom = 9, maxZoom = 11))
    }

    @Test
    fun demBilinearLeavesVoidsOutOfTheWeights() {
        // A 2x2-cell tile (3x3 samples) with one void corner.
        val samples = shortArrayOf(100, 200, 300, 100, 200, 300, Short.MIN_VALUE, 200, 300)
        val buffer = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.BIG_ENDIAN)
        samples.forEach { buffer.putShort(it) }
        buffer.flip()
        val tile = PhoneDemTile(axisLength = 2, rowLength = 3, samples = buffer.asShortBuffer())

        // North-west corner of the tile is row 0, column 0.
        assertEquals(100f, bilinearDemElevation(tile, north = 1.0, east = 0.0), 1e-3f)
        assertEquals(150f, bilinearDemElevation(tile, north = 1.0, east = 0.25), 1e-3f)
        // Half-way between the void south-west corner and 200: the void gets no weight.
        assertEquals(200f, bilinearDemElevation(tile, north = 0.0, east = 0.25), 1e-3f)
        assertTrue(bilinearDemElevation(tile, north = 0.0, east = 0.0).isNaN())
    }
}
