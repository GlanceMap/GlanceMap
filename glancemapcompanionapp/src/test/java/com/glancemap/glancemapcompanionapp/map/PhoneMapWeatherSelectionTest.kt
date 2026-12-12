package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapWeatherSelectionTest {
    @Test
    fun enteringWeatherSelectionClearsConflictingToolsInOrderAndDetachesTheMap() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        val initialUi = PhoneMapUiState().copy(toolLauncherExpanded = true)
        val slots =
            PhoneMapWeatherSelectionSlots(
                toolbarHidden = mutableStateOf(true),
                searchOpen = mutableStateOf(true),
                fittedGpx = mutableStateOf(false),
                discoveryPicking = mutableStateOf(true),
                discoveryPending = mutableStateOf(true),
                discoveryOpen = mutableStateOf(true),
                poiActive = mutableStateOf(true),
                poiPoint = mutableStateOf(point),
                poiDialog = mutableStateOf(true),
                selectedPoi =
                    mutableStateOf(PhoneMapPoi("poi", "src", GeoPoint(46.0, 7.0), PoiType.GENERIC, null, null)),
                searchSelection = mutableStateOf(PhoneMapSearchResult("place", "Place", "Detail", point)),
                ui = mutableStateOf(initialUi),
            )
        val events = mutableListOf<String>()

        enterPhoneMapWeatherSelection(
            slots = slots,
            clearRouteAnalysis = {
                assertTrue(slots.toolbarHidden.value)
                events += "clear"
            },
            cancelSearch = {
                assertFalse(slots.toolbarHidden.value)
                assertFalse(slots.searchOpen.value)
                assertTrue(slots.discoveryPicking.value)
                events += "cancel"
            },
            bearing = {
                assertTrue(slots.fittedGpx.value)
                assertFalse(slots.discoveryPicking.value)
                assertFalse(slots.discoveryPending.value)
                assertFalse(slots.discoveryOpen.value)
                assertFalse(slots.poiActive.value)
                assertNull(slots.poiPoint.value)
                assertFalse(slots.poiDialog.value)
                assertNull(slots.selectedPoi.value)
                assertNull(slots.searchSelection.value)
                events += "bearing"
                42f
            },
        )

        assertEquals(listOf("clear", "cancel", "bearing"), events)
        assertEquals(
            initialUi.closeTool().copy(
                toolLauncherExpanded = false,
                mapMode = initialUi.mapMode.detachFromLocation(42f),
            ),
            slots.ui.value,
        )
    }
}
