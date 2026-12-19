package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapTapActions
import com.glancemap.glancemapcompanionapp.map.gestures.handlePhoneMapTap
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapTapRoutingTest {
    private val events = mutableListOf<String>()
    private val point = PhoneMapCoordinate(46.0, 6.0)

    @Test
    fun weatherSelectionWinsOverOtherToolsAndCheckpoint() {
        val actions = actions().copy(weatherSelection = { true }, checkpointPicking = { true })

        handlePhoneMapTap(point, actions)

        assertEquals(listOf("clear", "checkpoint-hit", "weather"), events)
    }

    @Test
    fun measurementConsumesTapWithoutSelectingAnotherToolOrTogglingTheMap() {
        val actions = actions().copy(measurementActive = { true }, poiCreation = { true })

        handlePhoneMapTap(point, actions)

        assertEquals(listOf("clear", "checkpoint-hit"), events)
    }

    @Test
    fun guardedOrStorageMoveTapDoesNotClearAnything() {
        handlePhoneMapTap(point, actions().copy(guarded = { true }))
        handlePhoneMapTap(point, actions().copy(storageMoveActive = { true }))

        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun routeToolWinsOverCheckpointAndPlainTapOpensCheckpoint() {
        handlePhoneMapTap(point, actions().copy(routeToolsOpen = { true }))
        handlePhoneMapTap(point, actions())

        assertEquals(listOf("clear", "checkpoint-hit", "route", "clear", "checkpoint-hit", "checkpoint"), events)
    }

    @Test
    fun aTrailUnderTheTapOpensBeforeACheckpointButAfterRouteTools() {
        val actions = actions().copy(openTrailAt = { events.add("trail") })
        handlePhoneMapTap(point, actions)
        handlePhoneMapTap(point, actions.copy(routeToolsOpen = { true }))

        assertEquals(listOf("clear", "checkpoint-hit", "trail", "clear", "checkpoint-hit", "route"), events)
    }

    @Test
    fun unmatchedTapFallsThroughToIdleHandling() {
        handlePhoneMapTap(point, actions().copy(checkpointAt = { null }))

        assertEquals(listOf("clear", "idle"), events)
    }

    @Test
    fun tapThatClosesTheAddressPopupDoesNothingElse() {
        handlePhoneMapTap(point, actions().copy(dismissAddressPopup = { true }, routeToolsOpen = { true }))

        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun pickingTheLiveStartPointTakesTheTapBeforeAnythingElse() {
        handlePhoneMapTap(point, actions().copy(pickStartPoint = { true }, dismissAddressPopup = { true }))

        assertEquals(emptyList<String>(), events)
    }

    private fun actions() =
        PhoneMapTapActions(
            guarded = { false },
            storageMoveActive = { false },
            pickStartPoint = { false },
            dismissAddressPopup = { false },
            clearSelection = { events.add("clear") },
            checkpointAt = {
                events.add("checkpoint-hit")
                "checkpoint"
            },
            weatherSelection = { false },
            checkpointPicking = { false },
            measurementActive = { false },
            poiCreation = { false },
            routeToolsOpen = { false },
            openTrailAt = { false },
            selectWeather = { events.add("weather") },
            selectCheckpointPoint = { events.add("checkpoint-pick") },
            selectPoiPoint = { events.add("poi") },
            selectRoutePoint = { events.add("route") },
            selectCheckpoint = { events.add("checkpoint") },
            idleTap = { events.add("idle") },
        )
}
