package com.glancemap.glancemapwearos.presentation.features.maps.terrain3d

import earth.worldwind.geom.Angle
import earth.worldwind.geom.Sector
import earth.worldwind.globe.Globe
import earth.worldwind.globe.elevation.coverage.AbstractElevationCoverage
import earth.worldwind.globe.elevation.coverage.ElevationCoverage
import earth.worldwind.globe.geoid.Geoid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Terrain tiles rebuild when elevation changed under them, and only then. */
class WorldWindTerrainTilesTest {
    private val geoid = TestGeoid()
    private val coverage = TestCoverage()
    private val globe = Globe(geoid = geoid).apply { elevationModel.addCoverage(coverage) }

    /** WorldWind stamps changes in milliseconds, so the first one must not fall in the same one as the set-up. */
    @Before
    fun waitForTheNextMillisecond() {
        while (System.currentTimeMillis() <= globe.elevationModel.timestamp) Thread.sleep(1)
    }

    @Test
    fun aTileWithItsHeightsLoadedIsLeftAloneWhileOtherGroundLoads() {
        coverage.load(HERE, 500f)
        val tile = tile(HERE)
        tile.frame()
        val reads = coverage.reads
        coverage.load(ELSEWHERE, 900f)
        tile.frame()

        assertEquals("elevation elsewhere must not rebuild this tile", reads, coverage.reads)
        assertEquals(550f, tile.height(), 0.5f)
    }

    @Test
    fun aTileFollowsElevationThatChangesUnderIt() {
        coverage.load(HERE, 500f)
        val tile = tile(HERE)
        tile.frame()
        coverage.load(HERE, 700f)
        tile.frame()

        assertEquals(750f, tile.height(), 0.5f)
    }

    @Test
    fun aTileStillWaitingForItsHeightsAsksAgainOnEveryChange() {
        val tile = tile(HERE)
        tile.frame()
        val reads = coverage.reads
        coverage.load(ELSEWHERE, 900f)
        tile.frame()

        assertTrue("a grid refused while others loaded has to be asked for again", coverage.reads > reads)
    }

    @Test
    fun clearedElevationRebuildsATileThatHadItsHeights() {
        coverage.load(HERE, 500f)
        val tile = tile(HERE)
        tile.frame()
        globe.elevationModel.invalidate()
        tile.frame()

        assertEquals(50f, tile.height(), 0.5f)
    }

    @Test
    fun heightsReadBeforeTheGeoidLoadedAreReadAgain() {
        geoid.loaded = false
        coverage.load(HERE, 500f)
        val tile = tile(HERE)
        tile.frame()
        geoid.loaded = true
        coverage.load(ELSEWHERE, 900f)
        tile.frame()

        assertEquals(550f, tile.height(), 0.5f)
    }

    private fun tile(longitude: Int) = TestTile(Sector.fromDegrees(LATITUDE, longitude.toDouble(), 1.0, 1.0))

    /** Reads its heights as WorldWind's tiles do; a real frame needs Android's drawing classes. */
    private inner class TestTile(
        private val sector: Sector,
    ) {
        private val state = WorldWindTileHeights(sector, coverage::missedReads)
        private val heights = FloatArray(4)
        private var readAt = 0L

        fun frame() {
            val timestamp = globe.elevationModel.timestamp
            if (timestamp != readAt && !state.areCurrent(globe, readAt)) {
                state.read(globe) {
                    heights.fill(0f)
                    globe.getElevationGrid(sector, 2, 2, heights)
                }
            }
            readAt = timestamp
        }

        fun height(): Float = heights[0]
    }

    private class TestGeoid : Geoid {
        var loaded = true
        override val displayName = "Test"
        override val isLoaded: Boolean get() = loaded

        override fun getOffset(
            latitude: Angle,
            longitude: Angle,
        ): Float = if (loaded) GEOID_OFFSET else 0f
    }

    /** One height per whole degree of longitude, once it has loaded; the globe adds the geoid's offset. */
    private class TestCoverage : AbstractElevationCoverage() {
        private val heights = mutableMapOf<Int, Float>()
        var reads = 0
        var missedReads = 0L

        fun load(
            longitude: Int,
            height: Float,
        ) {
            heights[longitude] = height
            updateTimestamp(Sector.fromDegrees(LATITUDE, longitude.toDouble(), 1.0, 1.0))
        }

        override fun clear() {
            heights.clear()
            updateTimestamp()
        }

        override fun doGetElevation(
            latitude: Angle,
            longitude: Angle,
            retrieve: Boolean,
        ): Float = ElevationCoverage.MISSING_DATA

        override fun doGetElevationGrid(
            gridSector: Sector,
            gridWidth: Int,
            gridHeight: Int,
            result: FloatArray,
        ) {
            reads++
            val height = heights[gridSector.minLongitude.inDegrees.toInt()]
            if (height == null) missedReads++ else result.fill(height)
        }

        override fun doGetElevationLimits(
            sector: Sector,
            result: FloatArray,
        ) = Unit
    }

    private companion object {
        const val LATITUDE = 46.0
        const val HERE = 10
        const val ELSEWHERE = 12
        const val GEOID_OFFSET = 50f
    }
}
