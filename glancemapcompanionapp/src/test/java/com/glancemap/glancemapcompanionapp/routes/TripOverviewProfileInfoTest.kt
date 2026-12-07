package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripOverviewProfileInfoTest {
    private fun stage(
        id: String,
        start: Double,
        points: List<Pair<Double, Double?>>,
    ) = TripOverviewProfileStage(
        dayId = id,
        colorArgb = 0,
        startMeters = start,
        endMeters = points.last().first,
        points = points,
        dayNumber = id.removePrefix("d").toInt(),
    )

    @Test
    fun elevationRangeSpansEveryDayAndSkipsMissingElevation() {
        val profile =
            listOf(
                stage("d1", 0.0, listOf(0.0 to 700.0, 500.0 to null, 1_000.0 to 1_100.0)),
                stage("d2", 1_000.0, listOf(1_000.0 to 1_100.0, 2_000.0 to 1_300.0)),
            )

        assertEquals(700.0..1_300.0, profile.elevationRange())
    }

    @Test
    fun profileWithoutElevationHasNoRange() {
        assertNull(listOf(stage("d1", 0.0, listOf(0.0 to null, 10.0 to null))).elevationRange())
    }

    @Test
    fun highPointIsTheDaysHighestKnownElevation() {
        val day = stage("d3", 2_000.0, listOf(2_000.0 to 900.0, 2_400.0 to 1_248.0, 2_800.0 to null))

        assertEquals(2_400.0 to 1_248.0, day.highPoint())
        assertNull(stage("d4", 0.0, listOf(0.0 to null, 5.0 to null)).highPoint())
    }
}
