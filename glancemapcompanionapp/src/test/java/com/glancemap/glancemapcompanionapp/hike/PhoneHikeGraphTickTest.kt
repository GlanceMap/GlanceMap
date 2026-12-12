package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeGraphTickTest {
    @Test
    fun shortRouteUsesHalfUnitsThenTheTotal() {
        assertEquals(listOf(0.5, 1.0, 1.5, 2.0), phoneHikeDistanceSteps(2.0))
    }

    @Test
    fun roundMarkTooCloseToTheEndIsDropped() {
        assertEquals(listOf(5.0, 10.0, 17.2), phoneHikeDistanceSteps(17.2))
        assertEquals(listOf(2.0, 4.0, 6.0, 8.9), phoneHikeDistanceSteps(8.9))
    }

    @Test
    fun veryShortRouteShowsOnlyTheTotal() {
        assertEquals(listOf(0.3), phoneHikeDistanceSteps(0.3))
        assertEquals(emptyList<Double>(), phoneHikeDistanceSteps(0.0))
    }
}
