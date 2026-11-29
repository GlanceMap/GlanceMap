package com.glancemap.glancemapcompanionapp.hike

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeMissionTabTest {
    private val today = "a".repeat(64)
    private val preview = "b".repeat(64)
    private val workspace =
        PhoneHikeWorkspaceData(
            todayId = today,
            previewTabs = listOf(PhoneHikePreviewTab(preview, "Ridge")),
            previewSelected = true,
            selectedPreviewTabId = preview,
        )

    @Test
    fun openingAMissionSelectsItAndLeavesNoRouteSelected() {
        val opened = workspace.openMission("trip", "Croatie")

        assertTrue(opened.missionSelected)
        assertEquals("trip", opened.missionAdventureId)
        assertNull(opened.selectedId)
        assertNull(opened.selectedPlan)
        // Route tabs stay open underneath.
        assertEquals(listOf(today, preview), opened.openRouteIds)
    }

    @Test
    fun selectingAnyRouteTabLeavesTheMissionOpenButUnselected() {
        val opened = workspace.openMission("trip", "Croatie")

        val onPreview = opened.selectPreviewTab(preview)
        val onToday = opened.selectToday()
        val newTab = opened.openTab("c".repeat(64), "Lake")
        val newToday = opened.makeToday(preview)

        listOf(onPreview, onToday, newTab, newToday).forEach { data ->
            assertFalse(data.missionSelected)
            assertEquals("trip", data.missionAdventureId)
        }
        assertEquals(preview, onPreview.selectedId)
        assertEquals(today, onToday.selectedId)
        assertTrue(onToday.selectMission().missionSelected)
    }

    @Test
    fun closingTheMissionRestoresThePreviousRouteSelection() {
        val closed = workspace.openMission("trip", "Croatie").closeMission()

        assertEquals(workspace, closed)
        assertEquals(preview, closed.selectedId)
    }

    @Test
    fun closingARouteTabUnderTheMissionKeepsTheMissionSelected() {
        val closed = workspace.openMission("trip", "Croatie").closeTab(preview)

        assertTrue(closed.missionSelected)
        assertNull(closed.selectedId)
        assertEquals(listOf(today), closed.openRouteIds)
    }

    @Test
    fun closeAllTabsAlsoClosesTheMissionAndSelectMissionNeedsOne() {
        val closed = workspace.openMission("trip", "Croatie").closeAllTabs()

        assertNull(closed.missionAdventureId)
        assertFalse(closed.missionSelected)
        assertEquals(closed, closed.selectMission())
    }

    @Test
    fun olderWorkspaceFilesWithoutMissionFieldsReadAsNoMission() {
        val legacyJson = """{"todayId":"$today","previewSelected":false,"previewTabs":[],"plans":[]}"""

        val restored = Gson().fromJson(legacyJson, PhoneHikeWorkspaceData::class.java)

        assertNull(restored.missionAdventureId)
        assertFalse(restored.missionSelected)
        assertEquals(today, restored.selectedId)
    }
}
