package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneHikeStopsProgressTest {
    private fun position(
        meters: Double,
        ascent: Double?,
        descent: Double?,
    ) = PhoneHikePosition(0, 0.0, GeoPoint(45.0, 6.0), meters, meters, null, ascent, descent)

    private fun stop(
        kind: PhoneHikeStopKind,
        meters: Double,
        ascent: Double?,
        descent: Double?,
    ) = PhoneHikeRouteWeatherStop(kind, null, meters, meters, null, null, position = position(meters, ascent, descent))

    private val stops =
        listOf(
            stop(PhoneHikeStopKind.START, 0.0, 0.0, 0.0),
            stop(PhoneHikeStopKind.CHECKPOINT, 2_000.0, 100.0, 35.0),
            stop(PhoneHikeStopKind.FINISH, 2_200.0, 105.0, 65.0),
        )

    @Test
    fun theYouRowGoesBeforeTheFirstStopAheadAndAfterTheFinishOnceItIsReached() {
        assertEquals(1, stops.indexAhead(1_500.0))
        assertEquals(1, stops.indexAhead(0.0))
        // A stop within a metre counts as reached, like the old "Next:" line.
        assertEquals(2, stops.indexAhead(1_999.5))
        assertEquals(3, stops.indexAhead(2_200.0))
    }

    @Test
    fun eachRowClimbsFromTheRowAboveWithTheUserPositionInBetween() {
        val you = position(1_500.0, 60.0, 25.0)

        val climbs = phoneHikeStopClimbs(stops, you)

        assertNull(climbs[0])
        assertEquals(PhoneHikeClimb(40.0, 10.0), climbs[1])
        assertEquals(PhoneHikeClimb(5.0, 30.0), climbs[2])
        assertEquals(PhoneHikeClimb(60.0, 25.0), phoneHikeClimb(stops[0].position, you))
    }

    @Test
    fun withoutAPositionRowsClimbFromThePreviousStop() {
        assertEquals(PhoneHikeClimb(100.0, 35.0), phoneHikeStopClimbs(stops, null)[1])
    }

    @Test
    fun missingElevationTotalsGiveNoClimb() {
        assertNull(phoneHikeClimb(position(0.0, null, 0.0), position(10.0, 5.0, 0.0)))
        assertNull(phoneHikeClimb(null, position(10.0, 5.0, 0.0)))
    }
}
