package com.glancemap.glancemapcompanionapp.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant

class HealthConnectActivityIdentityTest {
    @Test
    fun identicalRecordedPointsHaveStableIdentity() {
        val first = HealthRecordedActivity("HIKE", listOf(point(0, 1.0), point(60, 2.0)))
        val sameRoute = first.copy(profile = "BIKE")
        val differentRoute = first.copy(points = listOf(point(0, 1.0), point(60, 3.0)))
        assertEquals(healthActivityId(first), healthActivityId(sameRoute))
        assertNotEquals(healthActivityId(first), healthActivityId(differentRoute))
    }

    @Test
    fun sessionEndIsAfterTheLastRoutePoint() {
        val activity = HealthRecordedActivity("HIKE", listOf(point(0, 1.0), point(60, 2.0)))
        assertEquals(Instant.ofEpochSecond(60).plusMillis(1), healthSessionEnd(activity))
    }

    private fun point(
        seconds: Long,
        lat: Double,
    ) = HealthRoutePoint(Instant.ofEpochSecond(seconds), lat, 2.0, null)
}
