package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeGraphTickTest {
    @Test
    fun wholeRouteUsesQuarterStepsThenTheTotal() {
        assertEquals(listOf(0.0, 2.5, 5.0, 7.5, 10.4), phoneHikeDistanceSteps(0.0, 10.4, 10.4))
    }

    @Test
    fun roundMarkTooCloseToTheEndIsDropped() {
        assertEquals(listOf(0.0, 5.0, 10.0, 17.2), phoneHikeDistanceSteps(0.0, 17.2, 17.2))
        assertEquals(listOf(0.0, 2.0, 4.0, 6.0, 8.9), phoneHikeDistanceSteps(0.0, 8.9, 8.9))
    }

    @Test
    fun zoomedInShowsRoundMarksOfTheViewWithoutTheTotal() {
        assertEquals(listOf(3.0, 3.5, 4.0, 4.5, 5.0), phoneHikeDistanceSteps(2.8, 5.1, 10.4))
    }

    @Test
    fun aViewPastTheWalkKeepsToTheRoute() {
        assertEquals(listOf(0.0, 0.25, 0.5, 0.75, 1.0, 1.2), phoneHikeDistanceSteps(-3.0, 4.0, 1.2))
        assertEquals(emptyList<Double>(), phoneHikeDistanceSteps(-3.0, -1.0, 1.2))
        assertEquals(emptyList<Double>(), phoneHikeDistanceSteps(0.0, 1.0, 0.0))
    }
}
