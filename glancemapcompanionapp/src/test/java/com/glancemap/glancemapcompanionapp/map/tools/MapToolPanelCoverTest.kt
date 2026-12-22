package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapToolPanelCoverTest {
    private val settings = MapToolPanelState(activeTool = MapTool.SETTINGS)

    @Test
    fun onlyAFullPanelOverTheWholeWindowCoversTheMap() {
        val full = settings.copy(mode = MapToolPanelMode.EXPANDED)

        assertTrue(full.coversWholeMap(halfScreen = false))
        // A wide window shows the map beside a full panel.
        assertFalse(full.coversWholeMap(halfScreen = true))
    }

    /** The half-height panel keeps the map live, so a changed setting shows on it at once. */
    @Test
    fun aSplitOrClosedPanelNeverCoversTheMap() {
        listOf(true, false).forEach { halfScreen ->
            assertFalse(settings.copy(mode = MapToolPanelMode.SPLIT).coversWholeMap(halfScreen))
            assertFalse(settings.copy(mode = MapToolPanelMode.CLOSED).coversWholeMap(halfScreen))
            assertFalse(MapToolPanelState(mode = MapToolPanelMode.EXPANDED).coversWholeMap(halfScreen))
        }
    }

    @Test
    fun aCoveredMapKeepsItsLastValueAndTakesTheLatestWhenItShows() {
        val hold = MapCoveredHold("start")

        assertEquals("a", hold.next(covered = false, value = "a"))
        assertEquals("a", hold.next(covered = true, value = "b"))
        assertEquals("a", hold.next(covered = true, value = "c"))
        assertEquals("d", hold.next(covered = false, value = "d"))
    }
}
