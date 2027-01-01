package com.glancemap.glancemapwearos.presentation.features.routetools

import org.junit.Assert.assertEquals
import org.junit.Test

class RouteToolLoopDistanceTest {
    private val metric = RouteToolOptions(loopDistanceKm = 10)
    private val miles = metric.copy(isMetric = false)

    @Test
    fun kilometresAreShownSteppedAndPlannedAsBefore() {
        assertEquals(10, metric.loopDistanceInUnit())
        assertEquals(11, metric.withLoopDistanceInUnit(11).loopDistanceKm)
        assertEquals(10.0, metric.loopDistanceToPlanKm(), 0.0)
        assertEquals(9, metric.withLoopDistanceNearest(8_700).loopDistanceKm)
        assertEquals(2, metric.withLoopDistanceInUnit(1).loopDistanceKm)
        assertEquals(60, metric.withLoopDistanceInUnit(61).loopDistanceKm)
    }

    @Test
    fun everyWholeMileCanBeReachedAndStaysItself() {
        (1..37).forEach { mile ->
            assertEquals(mile, miles.withLoopDistanceInUnit(mile).loopDistanceInUnit())
        }
        assertEquals(37, miles.withLoopDistanceInUnit(38).loopDistanceInUnit())
        assertEquals(1, miles.withLoopDistanceInUnit(0).loopDistanceInUnit())
    }

    @Test
    fun aLoopInMilesIsPlannedAsLongAsItSays() {
        assertEquals(6, miles.loopDistanceInUnit())
        assertEquals(9.656, miles.loopDistanceToPlanKm(), 0.001)
        assertEquals(5, miles.withLoopDistanceNearest(8_700).loopDistanceInUnit())
    }
}
