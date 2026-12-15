package com.glancemap.glancemapcompanionapp.map.routetools

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRouteBuilderControlsFitTest {
    private fun fits(
        mapShortenedByPanel: Boolean,
        mapHeightPx: Float,
        topCardBottomPx: Float?,
    ) = routeBuilderControlsFit(
        mapShortenedByPanel = mapShortenedByPanel,
        mapHeightPx = mapHeightPx,
        controlsBottomPx = 120f,
        controlsHeightPx = 60f,
        topCardBottomPx = topCardBottomPx,
    )

    @Test
    fun aPanelThatLeavesNoRoomUnderTheCardHidesTheButtons() {
        // Buttons would start at 400 - 120 - 60 = 220, above the card's bottom edge.
        assertFalse(fits(mapShortenedByPanel = true, mapHeightPx = 400f, topCardBottomPx = 260f))
        assertTrue(fits(mapShortenedByPanel = true, mapHeightPx = 600f, topCardBottomPx = 260f))
        assertTrue(fits(mapShortenedByPanel = true, mapHeightPx = 400f, topCardBottomPx = null))
    }

    @Test
    fun aFullHeightMapAlwaysKeepsTheButtons() {
        assertTrue(fits(mapShortenedByPanel = false, mapHeightPx = 400f, topCardBottomPx = 260f))
    }
}
