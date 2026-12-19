package com.glancemap.glancemapcompanionapp.hike

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeTripTabTest {
    private val active = "a".repeat(64)
    private val preview = "b".repeat(64)
    private val workspace =
        PhoneHikeWorkspaceData(
            activeId = active,
            previewTabs = listOf(PhoneHikePreviewTab(preview, "Ridge"), PhoneHikePreviewTab(active, "Lake")),
            previewSelected = true,
            selectedPreviewTabId = preview,
        )

    @Test
    fun openingATripSelectsItAndLeavesNoRouteSelected() {
        val opened = workspace.openTrip("trip", "Croatie")

        assertTrue(opened.tripSelected)
        assertEquals("trip", opened.tripId)
        assertNull(opened.selectedId)
        assertNull(opened.selectedPlan)
        // Route tabs stay open underneath.
        assertEquals(listOf(active, preview), opened.openRouteIds)
    }

    @Test
    fun selectingAnyRouteTabLeavesTheTripOpenButUnselected() {
        val opened = workspace.openTrip("trip", "Croatie")

        val onPreview = opened.selectTab(preview)
        val onActive = opened.selectTab(active)
        val newTab = opened.openTab("c".repeat(64), "Lake")
        val newActive = opened.activate(preview)

        listOf(onPreview, onActive, newTab, newActive).forEach { data ->
            assertFalse(data.tripSelected)
            assertEquals("trip", data.tripId)
        }
        assertEquals(preview, onPreview.selectedId)
        assertEquals(active, onActive.selectedId)
        assertTrue(onActive.selectTrip().tripSelected)
    }

    @Test
    fun closingTheTripRestoresThePreviousRouteSelection() {
        val closed = workspace.openTrip("trip", "Croatie").closeTrip()

        assertEquals(workspace, closed)
        assertEquals(preview, closed.selectedId)
    }

    @Test
    fun closingARouteTabUnderTheTripKeepsTheTripSelected() {
        val closed = workspace.openTrip("trip", "Croatie").closeTab(preview)

        assertTrue(closed.tripSelected)
        assertNull(closed.selectedId)
        assertEquals(listOf(active), closed.openRouteIds)
    }

    @Test
    fun closeAllTabsAlsoClosesTheTripAndSelectTripNeedsOne() {
        val closed = workspace.openTrip("trip", "Croatie").closeAllTabs()

        assertNull(closed.tripId)
        assertFalse(closed.tripSelected)
        assertEquals(closed, closed.selectTrip())
    }

    @Test
    fun olderWorkspaceFilesWithoutTripFieldsReadAsNoTrip() {
        val legacyJson = """{"todayId":"$active","previewSelected":false,"previewTabs":[],"plans":[]}"""

        val restored = Gson().fromJson(legacyJson, PhoneHikeWorkspaceData::class.java).migratedToday(null)

        assertNull(restored.tripId)
        assertFalse(restored.tripSelected)
        assertEquals(active, restored.selectedId)
    }
}
