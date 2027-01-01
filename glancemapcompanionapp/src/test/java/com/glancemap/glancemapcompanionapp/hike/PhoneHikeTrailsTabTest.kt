package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.discovery.TrailPlaceWay
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeTrailsTabTest {
    private val ridge = "a".repeat(64)
    private val workspace =
        PhoneHikeWorkspaceData(
            previewTabs = listOf(PhoneHikePreviewTab(ridge, "Ridge")),
            previewSelected = true,
            selectedPreviewTabId = ridge,
        )

    @Test
    fun findTrailsIsOneTabThatLeavesTheOthersOpen() {
        val opened = workspace.openTrip("trip", "Croatie").openTrails()

        assertTrue(opened.trailsOpen && opened.trailsSelected)
        assertFalse(opened.tripSelected)
        assertNull(opened.selectedId)
        assertEquals("trip", opened.tripId)
        assertEquals(listOf(ridge), opened.openRouteIds)
        assertEquals(opened, opened.openTrails())
    }

    @Test
    fun selectingAnotherTabKeepsFindTrailsOpen() {
        val opened = workspace.openTrip("trip", "Croatie").openTrails()

        listOf(opened.selectTab(ridge), opened.selectTrip(), opened.openTab("b".repeat(64), "Lake")).forEach { data ->
            assertTrue(data.trailsOpen)
            assertFalse(data.trailsSelected)
        }
        assertEquals(ridge, opened.selectTab(ridge).selectedId)
    }

    @Test
    fun closingItGoesBackToTheRouteOrElseTheTrip() {
        assertEquals(workspace, workspace.openTrails().closeTrails())

        val trip = PhoneHikeWorkspaceData().openTrip("trip", "Croatie")
        assertEquals(trip, trip.openTrails().closeTrails())
        // And closing the trip leaves Find trails, the only tab there is.
        assertTrue(
            trip
                .openTrails()
                .selectTrip()
                .closeTrip()
                .trailsSelected,
        )
        assertEquals(PhoneHikeWorkspaceData(), PhoneHikeWorkspaceData().openTrails().closeTrails())
    }

    @Test
    fun closingEverythingClosesItToo() {
        val closed = workspace.openTrails().closeAllTabs()

        assertFalse(closed.trailsOpen || closed.trailsSelected)
    }

    @Test
    fun anotherPlaceIsOfferedOnlyWhileFindTrailsIsSelected() {
        val asked = mutableListOf<TrailPlaceWay>()
        val opened = workspace.openTrip("trip", "Croatie").openTrails()

        opened.findPlaceOption(asked::add)?.invoke(TrailPlaceWay.SEARCH)
        assertEquals(listOf(TrailPlaceWay.SEARCH), asked)
        listOf(workspace, opened.selectTab(ridge), opened.selectTrip(), opened.closeTrails()).forEach {
            assertNull(it.findPlaceOption(asked::add))
        }
    }

    @Test
    fun aWorkspaceSavedBeforeTheTabExistedHasNone() {
        val old = Gson().fromJson("""{"previewTabs":[],"plans":[]}""", PhoneHikeWorkspaceData::class.java)

        assertFalse(old.trailsOpen || old.trailsSelected)
    }
}
