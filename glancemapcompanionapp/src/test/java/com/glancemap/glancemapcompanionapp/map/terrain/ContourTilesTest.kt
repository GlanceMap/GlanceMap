package com.glancemap.glancemapcompanionapp.map.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import kotlin.math.hypot

class ContourTilesTest {
    @Test
    fun intervalFollowsZoom() {
        assertNull(contourIntervalMeters(11))
        assertEquals(50, contourIntervalMeters(12))
        assertEquals(50, contourIntervalMeters(13))
        assertEquals(20, contourIntervalMeters(14))
        assertEquals(10, contourIntervalMeters(15))
        assertEquals(10, contourIntervalMeters(18))
    }

    @Test
    fun indexLinesAreEveryHundredMetresOrEveryFifthLine() {
        assertEquals(100, contourIndexIntervalMeters(10))
        assertEquals(100, contourIndexIntervalMeters(20))
        assertEquals(250, contourIndexIntervalMeters(50))
        assertTrue(isIndexContour(1500, 20))
        assertFalse(isIndexContour(1520, 20))
        assertTrue(isIndexContour(-200, 10))
        assertTrue(isIndexContour(1250, 50))
        assertFalse(isIndexContour(1300, 50))
    }

    @Test
    fun levelsAreTheMultiplesInsideTheRange() {
        assertEquals(listOf(1000, 1050, 1100), contourLevels(987f, 1100f, 50))
        assertEquals(listOf(-10, 0, 10), contourLevels(-12.5f, 19f, 10))
        assertTrue(contourLevels(1001f, 1009f, 10).isEmpty())
        assertTrue(contourLevels(Float.NaN, 10f, 10).isEmpty())
    }

    @Test
    fun gridFollowsTheDemResolutionWithinBounds() {
        val z12 = ReliefTile(12, 2130, 1450)
        val z15 = ReliefTile(15, 17040, 11600)

        // 3" data has 1200 samples per degree; a zoom 12 tile is 0.088 degrees wide.
        assertEquals(107, contourGridSize(z12, 1200))
        assertEquals(257, contourGridSize(z12, 3600))
        assertEquals(33, contourGridSize(z15, 1200))
        assertEquals(41, contourGridSize(z15, 3600))
    }

    @Test
    fun tileKeysDifferByTileIntervalAndData() {
        val tile = ReliefTile(14, 8520, 5800)
        val key = ContourTileKey(tile, 20, "abc")

        assertEquals(key, ContourTileKey(ReliefTile(14, 8520, 5800), 20, "abc"))
        assertNotEquals(key, ContourTileKey(tile, 10, "abc"))
        assertNotEquals(key, ContourTileKey(tile, 20, "def"))
        assertNotEquals(key, ContourTileKey(ReliefTile(14, 8521, 5800), 20, "abc"))
        assertEquals("14/8520/5800", tile.path)
    }

    @Test
    fun cacheDropsTheLeastRecentlyUsedTilesBeyondItsPointBudget() {
        val cache = ContourTileCache(maxPoints = 25)
        val first = key(1)
        val second = key(2)
        val third = key(3)
        val firstLines = listOf(line(points = 9))
        cache.put(first, firstLines)
        cache.put(second, listOf(line(points = 9)))
        assertSame(firstLines, cache.get(first))

        cache.put(third, listOf(line(points = 9)))

        assertEquals(2, cache.size)
        assertSame(firstLines, cache.get(first))
        assertNull(cache.get(second))
    }

    @Test
    fun cacheKeepsATileLargerThanTheBudget() {
        val cache = ContourTileCache(maxPoints = 5)
        cache.put(key(1), listOf(line(points = 50)))

        assertEquals(1, cache.size)
    }

    @Test
    fun hillOnATileGivesClosedLinesInsideTheTile() {
        val tile = reliefTileAt(14, 45.9, 6.9)
        val centreLatitude = tile.latitude(0.5)
        val centreLongitude = tile.longitude(0.5)
        val hill =
            syntheticElevations { latitude, longitude ->
                // 300 m high at the centre, falling 100 m per 0.002 degree.
                300f - 50_000f * hypot(latitude - centreLatitude, longitude - centreLongitude).toFloat()
            }

        val lines = contourTileLines(tile, 20, hill)

        assertTrue(lines.isNotEmpty())
        val closed = lines.filter { line -> line.coordinates.first() == line.coordinates[line.coordinates.size - 2] }
        assertTrue(closed.map { it.elevation }.containsAll(listOf(200, 240, 280)))
        assertTrue(lines.single { it.elevation == 200 }.index)
        assertFalse(lines.single { it.elevation == 220 }.index)
        lines.forEach { line ->
            line.coordinates.asList().chunked(2).forEach { (longitude, latitude) ->
                assertTrue(longitude in tile.longitude(0.0)..tile.longitude(1.0))
                assertTrue(latitude in tile.latitude(1.0)..tile.latitude(0.0))
            }
        }
    }

    @Test
    fun aMapIsTracedOnlyFromTheHgtFileOfItsOwnArea() {
        val folder = Files.createTempDirectory("contours").toFile()
        try {
            val andorra = reliefTileAt(12, 42.55, 1.55)
            writeSlope(File(folder, "N47E011.hgt"))
            val elsewhere = DemReliefElevations(PhoneElevationRepository(listOf(folder)))
            assertTrue(contourTileLines(andorra, 50, elsewhere).isEmpty())

            writeSlope(File(folder, "N42E001.hgt"))
            val covered = DemReliefElevations(PhoneElevationRepository(listOf(folder)))
            assertTrue(contourTileLines(andorra, 50, covered).isNotEmpty())
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun neighbouringTilesMeetAtTheSamePoints() {
        val west = reliefTileAt(14, 45.9, 6.9)
        val east = west.copy(x = west.x + 1)
        val northSouth = syntheticElevations { latitude, _ -> (latitude * 10_000).toFloat() }

        val westEnds = endsOnEdge(contourTileLines(west, 10, northSouth), west.longitude(1.0))
        val eastEnds = endsOnEdge(contourTileLines(east, 10, northSouth), east.longitude(0.0))

        assertTrue(westEnds.isNotEmpty())
        assertEquals(westEnds, eastEnds)
    }

    @Test
    fun noDataGivesNoLines() {
        val nothing = syntheticElevations(samplesPerDegree = null) { _, _ -> Float.NaN }

        assertTrue(contourTileLines(ReliefTile(14, 8520, 5800), 20, nothing).isEmpty())
    }

    @Test
    fun voidPatchCutsLinesWithoutPointsInsideIt() {
        val tile = reliefTileAt(14, 45.9, 6.9)
        val voidWest = tile.longitude(0.4)
        val voidEast = tile.longitude(0.6)
        val ramp =
            syntheticElevations { latitude, longitude ->
                if (longitude in voidWest..voidEast) Float.NaN else (latitude * 10_000).toFloat()
            }

        val lines = contourTileLines(tile, 10, ramp)

        assertTrue(lines.isNotEmpty())
        lines.forEach { line ->
            line.coordinates.asList().chunked(2).forEach { (longitude, _) ->
                assertFalse(longitude > voidWest + 1e-4 && longitude < voidEast - 1e-4)
            }
        }
    }

    /** A 3" tile that climbs 2 m per column. */
    private fun writeSlope(file: File) {
        val samples = ByteBuffer.allocate(1201 * 1201 * 2)
        repeat(1201) { repeat(1201) { column -> samples.putShort((column * 2).toShort()) } }
        file.writeBytes(samples.array())
    }

    private fun endsOnEdge(
        lines: List<ContourTileLine>,
        longitude: Double,
    ): Set<Pair<Int, Long>> =
        lines
            .flatMap { line ->
                val c = line.coordinates
                listOf(c[0] to c[1], c[c.size - 2] to c[c.size - 1]).map { line.elevation to it }
            }.filter { (_, point) -> kotlin.math.abs(point.first - longitude) < 1e-9 }
            .map { (elevation, point) -> elevation to Math.round(point.second * 1e9) }
            .toSet()

    private fun key(x: Int) = ContourTileKey(ReliefTile(14, x, 0), 20, "data")

    private fun line(points: Int) = ContourTileLine(100, false, DoubleArray(points * 2))

    private fun syntheticElevations(
        samplesPerDegree: Int? = 1200,
        value: (Double, Double) -> Float,
    ) = object : ReliefElevations {
        override fun elevationAt(
            latitude: Double,
            longitude: Double,
        ): Float = value(latitude, longitude)

        override fun samplesPerDegree(
            latitude: Double,
            longitude: Double,
        ): Int? = samplesPerDegree
    }
}
