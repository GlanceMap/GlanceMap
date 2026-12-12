package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapLongPressActions
import com.glancemap.glancemapcompanionapp.map.gestures.handlePhoneMapLongPress
import com.glancemap.glancemapcompanionapp.map.gestures.handlePhoneMapTripLongPress
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLongPressRoutingTest {
    private val point = PhoneMapCoordinate(46.0, 6.0)
    private val events = mutableListOf<String>()

    @Test
    fun tripHitUsesTheCameraResolutionAndCheckpointTolerance() {
        var observed: Pair<PhoneMapCoordinate, Double>? = null
        val result =
            handlePhoneMapTripLongPress(
                point = point,
                camera = defaultPhoneMapCamera.copy(groundResolutionMetersPerPixel = 2.5),
                tolerancePx = 28f,
                tripAvailable = true,
            ) { selected, reach ->
                observed = selected to reach
                true
            }

        assertTrue(result)
        assertEquals(point to 70.0, observed)
    }

    @Test
    fun tripHitSkipsMissingResolutionAndUnavailableTrip() {
        var calls = 0
        assertFalse(
            handlePhoneMapTripLongPress(
                point,
                defaultPhoneMapCamera.copy(groundResolutionMetersPerPixel = null),
                28f,
                tripAvailable = true,
            ) { _, _ ->
                calls++
                true
            },
        )
        assertFalse(
            handlePhoneMapTripLongPress(
                point,
                defaultPhoneMapCamera.copy(groundResolutionMetersPerPixel = 2.0),
                28f,
                tripAvailable = false,
            ) { _, _ ->
                calls++
                true
            },
        )
        assertEquals(0, calls)
    }

    @Test
    fun weatherHasPriorityOverPointPickingAndTrip() {
        val actions = actions().copy(weatherSelection = { true }, checkpointPicking = { true })

        handlePhoneMapLongPress(point, actions)

        assertEquals(listOf("weather"), events)
    }

    @Test
    fun checkpointAndDiscoveryPickingPreventTripHitTesting() {
        handlePhoneMapLongPress(point, actions().copy(checkpointPicking = { true }, discoveryPicking = { true }))
        handlePhoneMapLongPress(point, actions().copy(discoveryPicking = { true }))

        assertEquals(listOf("checkpoint", "discovery"), events)
    }

    @Test
    fun tripConsumesPressBeforeRouteAnalysis() {
        handlePhoneMapLongPress(
            point,
            actions().copy(
                tripTakesPress = {
                    events.add("trip")
                    true
                },
            ),
        )

        assertEquals(listOf("trip"), events)
    }

    @Test
    fun tripSideEffectCanStartDiscoveryPickingBeforeTheHandledPressReturns() {
        var picking = false
        val actions =
            actions().copy(
                discoveryPicking = { picking },
                tripTakesPress = {
                    events.add("trip")
                    picking = true
                    true
                },
            )

        handlePhoneMapLongPress(point, actions)

        assertEquals(listOf("trip", "discovery"), events)
    }

    @Test
    fun routeAnalysisRunsOnlyWhenAvailableAndNoOtherToolTakesThePress() {
        handlePhoneMapLongPress(point, actions())
        handlePhoneMapLongPress(point, actions().copy(routeAnalysisAvailable = { false }))

        assertEquals(listOf("trip-check", "route", "trip-check"), events)
    }

    private fun actions() =
        PhoneMapLongPressActions(
            weatherSelection = { false },
            checkpointPicking = { false },
            discoveryPicking = { false },
            tripTakesPress = {
                events.add("trip-check")
                false
            },
            routeAnalysisAvailable = { true },
            selectWeather = { events.add("weather") },
            selectCheckpointPoint = { events.add("checkpoint") },
            selectDiscoveryPoint = { events.add("discovery") },
            analyzeRoute = { events.add("route") },
        )
}
