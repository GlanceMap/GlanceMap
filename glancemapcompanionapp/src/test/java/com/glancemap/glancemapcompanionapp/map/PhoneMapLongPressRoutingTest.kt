package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapLongPressActions
import com.glancemap.glancemapcompanionapp.map.gestures.handlePhoneMapLongPress
import com.glancemap.glancemapcompanionapp.map.gestures.handlePhoneMapMissionLongPress
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLongPressRoutingTest {
    private val point = PhoneMapCoordinate(46.0, 6.0)
    private val events = mutableListOf<String>()

    @Test
    fun missionHitUsesTheCameraResolutionAndCheckpointTolerance() {
        var observed: Pair<PhoneMapCoordinate, Double>? = null
        val result =
            handlePhoneMapMissionLongPress(
                point = point,
                camera = defaultPhoneMapCamera.copy(groundResolutionMetersPerPixel = 2.5),
                tolerancePx = 28f,
                missionAvailable = true,
            ) { selected, reach ->
                observed = selected to reach
                true
            }

        assertTrue(result)
        assertEquals(point to 70.0, observed)
    }

    @Test
    fun missionHitSkipsMissingResolutionAndUnavailableMission() {
        var calls = 0
        assertFalse(
            handlePhoneMapMissionLongPress(
                point,
                defaultPhoneMapCamera.copy(groundResolutionMetersPerPixel = null),
                28f,
                missionAvailable = true,
            ) { _, _ ->
                calls++
                true
            },
        )
        assertFalse(
            handlePhoneMapMissionLongPress(
                point,
                defaultPhoneMapCamera.copy(groundResolutionMetersPerPixel = 2.0),
                28f,
                missionAvailable = false,
            ) { _, _ ->
                calls++
                true
            },
        )
        assertEquals(0, calls)
    }

    @Test
    fun weatherHasPriorityOverPointPickingAndMission() {
        val actions = actions().copy(weatherSelection = { true }, checkpointPicking = { true })

        handlePhoneMapLongPress(point, actions)

        assertEquals(listOf("weather"), events)
    }

    @Test
    fun checkpointAndDiscoveryPickingPreventMissionHitTesting() {
        handlePhoneMapLongPress(point, actions().copy(checkpointPicking = { true }, discoveryPicking = { true }))
        handlePhoneMapLongPress(point, actions().copy(discoveryPicking = { true }))

        assertEquals(listOf("checkpoint", "discovery"), events)
    }

    @Test
    fun missionConsumesPressBeforeRouteAnalysis() {
        handlePhoneMapLongPress(
            point,
            actions().copy(
                missionTakesPress = {
                    events.add("mission")
                    true
                },
            ),
        )

        assertEquals(listOf("mission"), events)
    }

    @Test
    fun missionSideEffectCanStartDiscoveryPickingBeforeTheHandledPressReturns() {
        var picking = false
        val actions =
            actions().copy(
                discoveryPicking = { picking },
                missionTakesPress = {
                    events.add("mission")
                    picking = true
                    true
                },
            )

        handlePhoneMapLongPress(point, actions)

        assertEquals(listOf("mission", "discovery"), events)
    }

    @Test
    fun routeAnalysisRunsOnlyWhenAvailableAndNoOtherToolTakesThePress() {
        handlePhoneMapLongPress(point, actions())
        handlePhoneMapLongPress(point, actions().copy(routeAnalysisAvailable = { false }))

        assertEquals(listOf("mission-check", "route", "mission-check"), events)
    }

    private fun actions() =
        PhoneMapLongPressActions(
            weatherSelection = { false },
            checkpointPicking = { false },
            discoveryPicking = { false },
            missionTakesPress = {
                events.add("mission-check")
                false
            },
            routeAnalysisAvailable = { true },
            selectWeather = { events.add("weather") },
            selectCheckpointPoint = { events.add("checkpoint") },
            selectDiscoveryPoint = { events.add("discovery") },
            analyzeRoute = { events.add("route") },
        )
}
