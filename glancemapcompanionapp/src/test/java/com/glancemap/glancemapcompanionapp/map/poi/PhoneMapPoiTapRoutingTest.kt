package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapPoiTapActions
import com.glancemap.glancemapcompanionapp.map.gestures.handlePhoneMapPoiTap
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapPoiTapRoutingTest {
    private val point = GeoPoint(46.0, 7.0)
    private val poi = PhoneMapPoi("id", "source", point, PoiType.GENERIC, "Place", null)
    private val events = mutableListOf<String>()

    @Test
    fun weatherAndCheckpointTakePriorityOverOtherTools() {
        handlePhoneMapPoiTap(poi, actions().copy(weatherSelection = { true }, checkpointPicking = { true }))
        handlePhoneMapPoiTap(poi, actions().copy(checkpointPicking = { true }))

        assertEquals(listOf("weather:46.0:7.0:Place", "checkpoint:Place:poi/source/id"), events)
    }

    @Test
    fun poiCreationAndNormalSelectionAreExclusive() {
        handlePhoneMapPoiTap(poi, actions().copy(poiCreation = { true }))
        handlePhoneMapPoiTap(poi, actions())

        assertEquals(listOf("create:46.0:7.0", "show:id"), events)
    }

    @Test
    fun checkpointUsesAnEmptyNameWhenThePoiHasNoLabel() {
        handlePhoneMapPoiTap(poi.copy(label = null), actions().copy(checkpointPicking = { true }))

        assertEquals(listOf("checkpoint::poi/source/id"), events)
    }

    @Test
    fun aTapThatJustMissedAMapButtonOpensNoPoi() {
        handlePhoneMapPoiTap(poi, actions().copy(guarded = { true }))
        handlePhoneMapPoiTap(poi, actions().copy(guarded = { true }, checkpointPicking = { true }))

        assertEquals(emptyList<String>(), events)
    }

    private fun actions() =
        PhoneMapPoiTapActions(
            guarded = { false },
            weatherSelection = { false },
            checkpointPicking = { false },
            poiCreation = { false },
            selectWeather = { coordinate, label ->
                events += "weather:${coordinate.latitude}:${coordinate.longitude}:$label"
            },
            selectCheckpoint = { _, label, id -> events += "checkpoint:$label:$id" },
            selectPoiPoint = { events += "create:${it.latitude}:${it.longitude}" },
            showPoi = { events += "show:${it.id}" },
        )
}
