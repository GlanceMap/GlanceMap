package com.glancemap.glancemapwearos.presentation.features.navigate

import com.glancemap.glancemapwearos.data.repository.PoiType
import com.glancemap.glancemapwearos.presentation.features.navigate.screen.NavigatePoiTapPopupState
import com.glancemap.glancemapwearos.presentation.features.poi.PoiOverlayMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigatePoiTapPopupStateTest {
    private val marker =
        PoiOverlayMarker(key = "poi", lat = 45.0, lon = 6.0, label = "Hut", type = PoiType.CUSTOM)

    @Test
    fun `showing a popup starts compact and not scrolling`() {
        val state = NavigatePoiTapPopupState()
        state.toggleExpanded()
        state.onScrollInProgressChanged(true)

        state.show(marker, PoiTapPopupContent(compactText = "Hut", expandedText = "Hut, 2100 m"))

        assertEquals(marker, state.marker)
        assertFalse(state.expanded)
        assertFalse(state.scrollInProgress)
        assertTrue(state.canExpand)
        assertTrue(state.canCreateGpx)
        assertEquals("Hut", state.message)
    }

    @Test
    fun `expanded message falls back to the compact text`() {
        val state = NavigatePoiTapPopupState()
        state.show(marker, PoiTapPopupContent(compactText = "Hut", expandedText = "Hut, 2100 m"))
        state.toggleExpanded()
        assertEquals("Hut, 2100 m", state.message)

        state.show(marker, PoiTapPopupContent(compactText = "Hut"))
        state.toggleExpanded()
        assertEquals("Hut", state.message)
        assertFalse(state.canExpand)
    }

    @Test
    fun `dismiss clears marker popup and flags`() {
        val state = NavigatePoiTapPopupState()
        state.show(marker, PoiTapPopupContent(compactText = "Hut", expandedText = "Hut, 2100 m"))
        state.toggleExpanded()
        state.onScrollInProgressChanged(true)

        state.dismiss()

        assertNull(state.marker)
        assertNull(state.popup)
        assertNull(state.message)
        assertFalse(state.expanded)
        assertFalse(state.scrollInProgress)
        assertFalse(state.canCreateGpx)
    }
}
