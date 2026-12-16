package com.glancemap.glancemapcompanionapp.map.location

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapLiveDistanceMeters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPickedStartTest {
    private val picked = PhoneMapCoordinate(45.9, 6.8)
    private val gps = PhoneMapLocation(46.0, 6.9, accuracyMeters = 5f, fixElapsedRealtimeMillis = 1_000L)

    @Test
    fun aTapOnlyBecomesTheStartWhilePicking() {
        val state = PhoneMapPickedStartState()

        assertFalse(state.pickAt(picked))
        assertNull(state.point)

        state.startPicking()
        assertTrue(state.pickAt(picked))
        assertEquals(picked, state.point)
        assertFalse(state.picking)
    }

    @Test
    fun liveRoutingUsesGpsUntilAPointIsPickedAndKeepsThePointWhenGpsReturns() {
        val state = PhoneMapPickedStartState()
        assertSame(gps, state.liveRouteLocation(gps))
        assertNull(state.liveRouteLocation(null))

        state.startPicking()
        state.pickAt(picked)

        // GPS coming back does not replace the picked start.
        val fromPicked = state.liveRouteLocation(gps)
        assertEquals(picked.latitude, fromPicked!!.latitude, 0.0)
        assertEquals(picked.longitude, fromPicked.longitude, 0.0)

        state.useGps()
        assertSame(gps, state.liveRouteLocation(gps))
    }

    @Test
    fun liveDistanceIsMeasuredFromThePickedStartWithTheGuideStartingThere() {
        val screenPoint = PhoneMapScreenPoint(10f, 20f)
        val state = PhoneMapPickedStartState(picked).apply { screenPointOf = { screenPoint } }
        val target = PhoneMapCoordinate(45.91, 6.8)
        val gpsPosition =
            PhoneMapLiveMetricsPosition(
                target = target,
                userScreenPoint = PhoneMapScreenPoint(1f, 1f),
                origin = PhoneMapCoordinate(gps.latitude, gps.longitude),
            )

        val position = state.liveMetricsPosition(gpsPosition)

        assertEquals(picked, position.origin)
        assertEquals(screenPoint, position.userScreenPoint)
        assertEquals(1_112.0, phoneMapLiveDistanceMeters(position, fallbackOrigin = null)!!, 2.0)
        assertSame(gpsPosition, PhoneMapPickedStartState().liveMetricsPosition(gpsPosition))
    }

    @Test
    fun inThe3dViewThePickedStartDrawsNoFlatScreenLine() {
        val state = PhoneMapPickedStartState(picked).apply { screenPointOf = { PhoneMapScreenPoint(10f, 20f) } }
        val terrainPosition =
            PhoneMapLiveMetricsPosition(
                target = PhoneMapCoordinate(45.91, 6.8),
                userScreenPoint = null,
                drawnOnTerrain = true,
            )

        val position = state.liveMetricsPosition(terrainPosition)

        assertEquals(picked, position.origin)
        assertEquals(null, position.userScreenPoint)
    }

    @Test
    fun startControlsShowWhileGpsIsMissingAndAlwaysForAPickedStart() {
        assertEquals(PhoneMapStartControl.NONE, phoneMapStartControl(false, false, gpsAvailable = true))
        assertEquals(PhoneMapStartControl.PICK, phoneMapStartControl(false, false, gpsAvailable = false))
        assertEquals(PhoneMapStartControl.PICKING, phoneMapStartControl(true, true, gpsAvailable = true))
        assertEquals(PhoneMapStartControl.PICKED, phoneMapStartControl(true, false, gpsAvailable = true))
    }
}
