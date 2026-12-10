package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Test

class MapToolWidePlacementTest {
    @Test
    fun `the map fills everything beside the menu while no panel is open`() {
        assertEquals(MapToolWidePlacement(80, 0, 80, 720), placement(MapToolPanelMode.CLOSED))
    }

    @Test
    fun `a split panel sits between the menu and the map`() {
        assertEquals(MapToolWidePlacement(80, 320, 400, 400), placement(MapToolPanelMode.SPLIT))
    }

    @Test
    fun `a full panel leaves the menu clear and the map at its size underneath`() {
        assertEquals(MapToolWidePlacement(80, 720, 80, 720), placement(MapToolPanelMode.EXPANDED))
    }

    @Test
    fun `a hidden menu gives its room to the map and keeps the panel size`() {
        assertEquals(MapToolWidePlacement(0, 320, 320, 480), placement(MapToolPanelMode.SPLIT, menuWidth = 0))
    }

    private fun placement(
        mode: MapToolPanelMode,
        menuWidth: Int = 80,
    ) = mapToolWidePlacement(windowWidth = 800, menuWidth = menuWidth, panelMode = mode, panelFraction = 0.4f)
}
