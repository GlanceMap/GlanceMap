package com.glancemap.glancemapcompanionapp.activehike

import com.glancemap.shared.transfer.ActiveHikePhase
import com.glancemap.shared.transfer.ActiveHikeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchRecMetricsTest {
    @Test
    fun averageSpeedUsesReportedDistanceAndActiveTime() {
        assertEquals(1.5, snapshot(distance = 5_400.0, activeSeconds = 3_600L).averageSpeedMps()!!, 1e-9)
    }

    @Test
    fun averageSpeedIsAbsentWithoutBothValues() {
        assertNull(snapshot(distance = null, activeSeconds = 60L).averageSpeedMps())
        assertNull(snapshot(distance = 10.0, activeSeconds = null).averageSpeedMps())
        assertNull(snapshot(distance = 10.0, activeSeconds = 0L).averageSpeedMps())
    }

    private fun snapshot(
        distance: Double?,
        activeSeconds: Long?,
    ) = ActiveHikeSnapshot(
        phase = ActiveHikePhase.RECORDING,
        routeId = null,
        routeTitle = null,
        distanceFromStartMeters = distance,
        distanceRemainingMeters = null,
        progressFraction = null,
        estimatedRemainingSeconds = null,
        remainingAscentMeters = null,
        remainingDescentMeters = null,
        activeDurationSeconds = activeSeconds,
        offRoute = false,
        recordedAtEpochMillis = 0L,
    )
}
