package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.cycleSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapScaffoldActionsTest {
    @Test
    fun cycleAndResizePersistTheCurrentPanelAfterUpdatingIt() {
        val f = Fixture()
        f.ui.value = f.ui.value.selectTool(MapTool.LAYER)
        val panel = f.ui.value.toolPanel
        val cycled = panel.cycleSize()
        f.actions.onCycleSize()
        assertEquals(cycled, f.ui.value.toolPanel)
        assertEquals(listOf(cycled), f.saved)
        f.actions.onResize(0.65f)
        val resized = f.ui.value.toolPanel
        assertEquals(listOf(cycled), f.saved)
        f.actions.onResizeFinished()
        assertEquals(listOf(cycled, resized), f.saved)
    }

    @Test
    fun closingSettingsClosesPanelBeforeOpeningTheMenu() {
        val f = Fixture(settingsPage = true)
        f.ui.value = f.ui.value.selectTool(MapTool.LAYER)
        f.actions.onClose()
        assertEquals(MapToolPanelMode.CLOSED, f.ui.value.toolPanel.mode)
        assertEquals(listOf(MapToolPanelMode.CLOSED), f.menuStates)
    }

    @Test
    fun dragCloseRestoresPreviousPanelSizing() {
        val f = Fixture()
        f.ui.value = f.ui.value.selectTool(MapTool.LAYER)
        val before = f.ui.value.toolPanel
        f.actions.onResize(0.8f)
        requireNotNull(f.actions.onDragClose)(before)
        assertEquals(before.splitFraction, f.ui.value.toolPanel.splitFraction)
        assertEquals(MapToolPanelMode.CLOSED, f.ui.value.toolPanel.mode)
        assertTrue(f.saved.isEmpty())
    }

    @Test
    fun theLibraryPickerOpensTheActivityPanelOnlyAfterAPick() {
        val f = Fixture()
        requireNotNull(f.actions.newRoute).onOpenLibrary()
        assertEquals(MapToolPanelMode.CLOSED, f.ui.value.toolPanel.mode)
        f.libraryPicks.single()()
        assertEquals(MapTool.HIKE, f.ui.value.toolPanel.activeTool)
        assertEquals(MapToolPanelMode.SPLIT, f.ui.value.toolPanel.mode)
    }

    private class Fixture(
        settingsPage: Boolean = false,
    ) {
        val ui = mutableStateOf(PhoneMapUiState())
        val saved = mutableListOf<MapToolPanelState>()
        val menuStates = mutableListOf<MapToolPanelMode>()
        val libraryPicks = mutableListOf<() -> Unit>()
        val actions =
            phoneMapScaffoldActions(
                PhoneMapScaffoldActionInputs(
                    ui = ui,
                    settingsPage = settingsPage,
                    savePanelSizing = { saved.add(it) },
                    onAddPoi = {},
                    onGuardedBounds = { _, _ -> },
                    onOpenGpxTools = {},
                    onBack = {},
                    onOpenMenu = { menuStates.add(ui.value.toolPanel.mode) },
                    newRoute = PhoneMapNewRouteHost(onImport = {}, onOpenLibrary = libraryPicks::add),
                ),
            )
    }
}
