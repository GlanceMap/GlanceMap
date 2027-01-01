package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapGpxTrackTapStateTest {
    private val line = listOf(GeoPoint(45.0, 6.0), GeoPoint(45.0, 6.01))
    private val ridge = PhoneMapGpxOverlay("ridge", "Ridge", listOf(PhoneMapRouteSegment(line)))
    private val lake = PhoneMapGpxOverlay("lake", "Lake", listOf(PhoneMapRouteSegment(line)))
    private val general = PhoneMapGpxSettings()

    private fun selection(id: String) =
        PhoneMapGpxTrackSelection(
            PhoneMapGpxTrackSource.Library(id),
            id,
            0xFF2196F3.toInt(),
            PhoneMapGpxTrackHit(id, GeoPoint(45.0, 6.005), 500.0, null, 2.0),
        )

    private fun openOn(id: String) =
        PhoneMapGpxTrackTapState().apply {
            hitTest = { selection(id) }
            select(PhoneMapCoordinate(45.0, 6.005))
        }

    @Test
    fun hidingTheTrackKeepsTheCardOpenWithoutCasingOrRing() {
        val state = openOn("ridge")

        state.hidden.value = true
        // The Library drops the hidden track from the drawn overlays.
        state.clearIfGone(listOf(lake))

        assertNotNull(state.selection.value)
        assertNull(state.ringMarker())
        assertEquals(listOf(ridge, lake), state.highlighted(listOf(ridge, lake), general))
    }

    @Test
    fun showingItAgainBringsBackTheCasingAndRing() {
        val state = openOn("ridge")
        state.hidden.value = true
        state.clearIfGone(listOf(lake))

        state.hidden.value = false
        state.clearIfGone(listOf(ridge, lake))

        assertNotNull(state.selection.value)
        assertNotNull(state.ringMarker())
        val drawn = state.highlighted(listOf(ridge, lake), general)
        assertEquals(listOf("highlight/ridge", "ridge", "lake"), drawn.map { it.id })
    }

    @Test
    fun aTrackLeavingTheMapOtherwiseStillClosesTheCard() {
        val state = openOn("ridge")

        state.clearIfGone(listOf(lake))

        assertNull(state.selection.value)
    }

    @Test
    fun closingOrTappingAnotherTrackForgetsTheHiddenSwitch() {
        val state = openOn("ridge")
        state.hidden.value = true

        state.clear()

        assertFalse(state.hidden.value)
        state.hidden.value = true
        state.select(PhoneMapCoordinate(45.0, 6.005))
        assertFalse(state.hidden.value)
    }
}
