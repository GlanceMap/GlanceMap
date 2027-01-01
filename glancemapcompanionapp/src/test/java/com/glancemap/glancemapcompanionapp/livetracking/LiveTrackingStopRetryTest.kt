package com.glancemap.glancemapcompanionapp.livetracking

import org.junit.Assert.assertEquals
import org.junit.Test

class LiveTrackingStopRetryTest {
    @Test
    fun retriesSlowDownToFiveMinutes() {
        assertEquals(
            listOf(30L, 30L, 30L, 30L, 30L, 60L, 120L, 240L, 300L, 300L),
            (1..10).map { liveTrackingStopRetryDelayMillis(it) / 1_000L },
        )
        assertEquals(300_000L, liveTrackingStopRetryDelayMillis(Int.MAX_VALUE))
    }
}
