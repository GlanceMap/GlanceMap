package com.glancemap.glancemapcompanionapp.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MapToolPanelSizingTest {
    @Test
    fun freshPanelUses40PercentAndTapTogglesFullAndBack() {
        val panel = MapToolPanelState().select(MapTool.MAPS)
        assertEquals(0.4f, panel.splitFraction, 0f)
        assertEquals(MapToolPanelSizeTarget.FULL, panel.nextSizeTarget)
        assertEquals(MapToolPanelMode.EXPANDED, panel.cycleSize().mode)
        assertEquals(MapToolPanelSizeTarget.SPLIT, panel.cycleSize().nextSizeTarget)
        assertEquals(panel, panel.cycleSize().cycleSize())
    }

    @Test
    fun aDraggedSizeReplacesTheDefaultAndTapReturnsToIt() {
        val dragged = MapToolPanelState().select(MapTool.GPX).resize(0.48f)
        val full = dragged.cycleSize()

        assertEquals(0.48f, dragged.splitFraction, 0f)
        assertEquals(MapToolPanelMode.EXPANDED, full.mode)
        assertEquals(dragged, full.cycleSize())
    }

    @Test
    fun gripArrowAndDotsShowWhereATapGoes() {
        val split = MapToolPanelState().select(MapTool.LAYER)
        assertTrue(split.nextSizeGrows())
        assertEquals(3, split.nextSizeDotRows())
        assertFalse(split.cycleSize().nextSizeGrows())
        assertEquals(2, split.cycleSize().nextSizeDotRows())
        // From full, a small dragged size shows one row, a larger one two.
        assertEquals(1, split.resize(0.25f).expand().nextSizeDotRows())
        assertEquals(2, split.resize(0.6f).expand().nextSizeDotRows())
        assertEquals(1, mapToolPanelSizeDotRows(0.25f))
        assertEquals(2, mapToolPanelSizeDotRows(0.4f))
        assertEquals(3, mapToolPanelSizeDotRows(0.4f, full = true))
    }

    @Test
    fun closeReopenToolSwitchAndBackKeepTheLastNonFullscreenSize() {
        val dragged = MapToolPanelState().select(MapTool.MAPS).resize(0.61f)
        assertEquals(dragged.copy(activeTool = MapTool.POI), dragged.select(MapTool.POI))
        assertEquals(dragged, dragged.close().select(MapTool.MAPS))
        assertEquals(dragged, dragged.expand().close().select(MapTool.MAPS))
        assertEquals(dragged, dragged.expand().back())
        assertEquals(dragged.close(), dragged.back())
    }

    @Test
    fun resizeCanLeaveFullscreenAndRejectsInvalidOrClosedRequests() {
        val panel = MapToolPanelState().select(MapTool.MAPS).expand()
        val resized = panel.resize(0.42f)
        assertEquals(MapToolPanelMode.SPLIT, resized.mode)
        assertEquals(0.42f, resized.splitFraction, 0f)
        assertSame(panel, panel.resize(Float.NaN))
        assertSame(panel, panel.resize(Float.POSITIVE_INFINITY))
        val closed = MapToolPanelState()
        assertSame(closed, closed.resize(0.5f))
        assertSame(closed, closed.cycleSize())
    }

    @Test
    fun storedSizingNormalizesNonfiniteAndOutOfRangeValues() {
        assertEquals(MapToolPanelState(), MapToolPanelState(splitFraction = Float.NaN).normalizedSizing())
        assertEquals(0.05f, MapToolPanelState(splitFraction = -1f).normalizedSizing().splitFraction, 0f)
        assertEquals(1f, MapToolPanelState(splitFraction = 2f).normalizedSizing().splitFraction, 0f)
    }

    @Test
    fun everyDraggedRatioSurvivesAFullAndBackToggle() {
        for (fraction in listOf(0.354f, 0.987f, 1f)) {
            val dragged = MapToolPanelState().select(MapTool.MAPS).resize(fraction)
            assertEquals(dragged, dragged.cycleSize().cycleSize())
        }
    }

    @Test
    fun toolbarPanelsShareTheDraggedSizeThroughSwitchCloseAndReopen() {
        val dragged = MapToolPanelState().select(MapTool.HIKE).resize(0.61f)
        val hike = dragged.select(MapTool.LAYER).select(MapTool.LIBRARY).select(MapTool.HIKE)
        assertEquals(dragged, hike)
        listOf(MapTool.HIKE, MapTool.LAYER, MapTool.LIBRARY).forEach { tool ->
            assertEquals(dragged.copy(activeTool = tool), dragged.close().select(tool))
        }
        val backFromFull = hike.cycleSize().cycleSize()
        assertEquals(0.61f, backFromFull.select(MapTool.LAYER).splitFraction, 0f)
    }

    @Test
    fun closedPanelsGrowFromTheToolbar() {
        val axis = MapToolPanelResizeAxis(isWide = false, axisSizePx = 1_000, fractionRange = 0.1f..1f, launcherPx = 50)
        assertEquals(0.05f, axis.closedStartFraction(), 0.0001f)
        // At that point the whole smallest panel (100 px - 50 px toolbar) is slid away.
        assertEquals(50f, axis.closeOverscrollPx(axis.closedStartFraction()), 0.01f)
    }

    @Test
    fun portraitRangeOnlyReservesTheToolbarAndHeader() {
        val range = mapToolPanelFractionRange(1_000, 112, 0)
        assertEquals(0.112f, range.start, 0.0001f)
        assertEquals(1f, range.endInclusive, 0f)
        assertEquals(1f..1f, mapToolPanelFractionRange(100, 112, 0))
    }

    @Test
    fun physicalMinimumsKeepPanelAndMapUsableAcrossWindowSizes() {
        val portrait = mapToolPanelFractionRange(1_000, 144, 160)
        assertEquals(0.144f, portrait.start, 0.0001f)
        assertEquals(0.84f, portrait.endInclusive, 0.0001f)
        val wide = mapToolPanelFractionRange(800, 200, 240)
        assertEquals(0.25f, wide.start, 0.0001f)
        assertEquals(0.7f, wide.endInclusive, 0.0001f)
        assertEquals(0.5f..0.5f, mapToolPanelFractionRange(100, 144, 160))
        assertEquals(0.4f..0.4f, mapToolPanelFractionRange(0, 144, 160))
    }
}
