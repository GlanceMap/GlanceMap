package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeGraphAxisTest {
    /** 1 km in 1000 s, a 600 s stop at 1 km, then 1 km more in 500 s (a fast descent). */
    private val axis =
        PhoneHikeGraphAxis.of(
            listOf(
                PhoneHikeProfilePoint(1_000.0, 100.0, false, 1_000.0),
                PhoneHikeProfilePoint(1_600.0, 100.0, false, 1_000.0),
            ),
            totalSeconds = 2_100.0,
            totalMeters = 2_000.0,
        )

    @Test
    fun timeMapsToTheDistanceReachedThen() {
        assertEquals(500.0, axis.metersAt(500.0), 1e-6)
        assertEquals(1_000.0, axis.metersAt(1_300.0), 1e-6)
        assertEquals(1_500.0, axis.metersAt(1_850.0), 1e-6)
        assertEquals(2_000.0, axis.metersAt(2_100.0), 1e-6)
    }

    @Test
    fun aStopTakesNoWidthAndItsDistanceReadsAsTheArrival() {
        assertEquals(1_000.0, axis.secondsAt(1_000.0), 1e-6)
        assertEquals(1_850.0, axis.secondsAt(1_500.0), 1e-6)
    }

    @Test
    fun beforeAndAfterTheWalkTheAxisGoesOnAtTheAverageSpeed() {
        val speed = 2_000.0 / 2_100.0
        assertEquals(speed, axis.metersPerSecond, 1e-9)
        assertEquals(-3_600.0 * speed, axis.metersAt(-3_600.0), 1e-6)
        assertEquals(2_000.0 + 3_600.0 * speed, axis.metersAt(2_100.0 + 3_600.0), 1e-6)
        assertEquals(-3_600.0, axis.secondsAt(axis.metersAt(-3_600.0)), 1e-6)
        assertEquals(5_700.0, axis.secondsAt(axis.metersAt(5_700.0)), 1e-6)
    }

    @Test
    fun hikeAndBikeShareTheDistanceAxis() {
        val hike = PhoneHikeGraphAxis.linear(10_000.0, 10_000.0)
        val bike = PhoneHikeGraphAxis.linear(2_500.0, 10_000.0)
        assertEquals(hike.totalMeters, bike.totalMeters, 0.0)
        assertEquals(5_000.0, hike.metersAt(hike.secondsAt(5_000.0)), 1e-6)
        assertEquals(5_000.0, bike.metersAt(bike.secondsAt(5_000.0)), 1e-6)
    }
}
