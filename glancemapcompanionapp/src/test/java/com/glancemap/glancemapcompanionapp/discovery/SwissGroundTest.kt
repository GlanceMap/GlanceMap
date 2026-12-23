package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where the Swiss routes are asked for, and their heights. */
class SwissGroundTest {
    @Test
    fun onlyAreasThatReachSwitzerlandOrLiechtensteinAskForSwissRoutes() {
        assertTrue(swiss(46.62, 8.04)) // Grindelwald
        assertTrue(swiss(47.14, 9.52)) // Vaduz
        assertTrue(swiss(46.01, 8.96)) // Lugano
        assertTrue(swiss(46.20, 6.14)) // Geneva
        assertFalse(swiss(47.27, 11.39)) // Innsbruck
        assertFalse(swiss(45.92, 6.87)) // Chamonix
        assertFalse(swiss(45.46, 9.19)) // Milan
        assertFalse(swiss(48.14, 11.58)) // Munich
        assertFalse(swiss(-46.6, -8.0))
        // The same middle, on a map that reaches the border.
        assertTrue(swiss(45.92, 6.87, radiusMeters = 19_000))
    }

    @Test
    fun aBoxMeetsAnOutlineByACornerAnEdgeOrFromInside() {
        val triangle = listOf(0.0 to 0.0, 0.0 to 10.0, 10.0 to 0.0, 0.0 to 0.0).map { GeoPoint(it.first, it.second) }
        assertTrue(TrailBounds(-1.0, -1.0, 1.0, 1.0).touches(triangle))
        assertTrue(TrailBounds(4.0, 4.0, 6.0, 6.0).touches(triangle))
        assertTrue(TrailBounds(1.0, 1.0, 2.0, 2.0).touches(triangle))
        assertFalse(TrailBounds(6.0, 6.0, 9.0, 9.0).touches(triangle))
        assertFalse(TrailBounds(11.0, -1.0, 12.0, 1.0).touches(triangle))
    }

    @Test
    fun theSwissGridMatchesSwisstoposExample() {
        val point = GeoPoint(46 + 2 / 60.0 + 38.87 / 3600, 8 + 43 / 60.0 + 49.79 / 3600).toSwissGrid()
        assertEquals(2_700_000.0, point.east, 2.0)
        assertEquals(1_100_000.0, point.north, 2.0)
    }

    @Test
    fun heightsAreReadBetweenTheSampledPoints() {
        val line = listOf(GeoPoint(46.6, 8.0), GeoPoint(46.6009, 8.0), GeoPoint(46.60899, 8.0))
        val samples = SwissHeightSamples(line)
        assertEquals(51, samples.points.size)
        // The service may add points of its own between those sent.
        val answer =
            samples.points.flatMapIndexed { index, point ->
                listOf(point to 100.0 + index, point.copy(east = 0.0) to 9.0)
            }
        val heights = samples.heights(json(answer))

        assertEquals(3, heights.size)
        assertEquals(100.0, heights[0], 0.01)
        assertEquals(105.0, heights[1], 0.1)
        assertEquals(150.0, heights[2], 0.01)
        assertTrue(runCatching { samples.heights(json(answer.dropLast(2))) }.isFailure)
    }

    @Test
    fun aLongLineIsNotSampledMoreOften() {
        val line = listOf(GeoPoint(46.0, 8.0), GeoPoint(46.9, 8.0))
        assertEquals(600, SwissHeightSamples(line).points.size)
    }

    private fun json(answers: List<Pair<SwissPoint, Double>>) =
        answers.joinToString(",", "[", "]") { (point, height) ->
            """{"alts":{"COMB":$height},"easting":${point.east},"northing":${point.north}}"""
        }

    private fun swiss(
        latitude: Double,
        longitude: Double,
        radiusMeters: Int = 5_000,
    ): Boolean {
        val query = TrailDiscoveryQuery(GeoPoint(latitude, longitude), radiusMeters)
        return TrailOrigin.SWITZERLAND in TrailOrigin.covering(query)
    }
}
