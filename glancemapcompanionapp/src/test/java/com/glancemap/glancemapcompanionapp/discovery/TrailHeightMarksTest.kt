package com.glancemap.glancemapcompanionapp.discovery

import org.junit.Assert.assertEquals
import org.junit.Test

class TrailHeightMarksTest {
    @Test
    fun roundHeightsHoldTheWholeTrail() {
        assertEquals(listOf(0.0, 250.0, 500.0, 750.0), trailHeightMarks(60.0, 740.0, isMetric = true))
        assertEquals(listOf(1_000.0, 2_000.0, 3_000.0), trailHeightMarks(1_010.0, 2_650.0, isMetric = true))
        assertEquals(listOf(-25.0, 0.0, 25.0), trailHeightMarks(-3.0, 12.0, isMetric = true))
    }

    @Test
    fun aFlatTrailStillHasTwoHeights() {
        assertEquals(listOf(100.0, 125.0), trailHeightMarks(100.0, 100.0, isMetric = true))
    }

    @Test
    fun feetAreRoundInFeet() {
        val feet = trailHeightMarks(100.0, 700.0, isMetric = false).map { Math.round(it / 0.3048) }
        assertEquals(listOf(0L, 1_000L, 2_000L, 3_000L), feet)
    }
}
