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

class PhoneMapDiscoveryPointSelectionTest {
    @Test
    fun selectionClearsConflictingStateBeforeSubmittingAndTargetsTheCurrentBearingAfterwards() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        val initialUi = PhoneMapUiState()
        val slots =
            PhoneMapDiscoveryPointSlots(
                pickingPoint = mutableStateOf(true),
                nearMePending = mutableStateOf(true),
                searchPoint = mutableStateOf(null),
                searchSelection = mutableStateOf(PhoneMapSearchResult("id", "place", "detail", point)),
                selectedPoi =
                    mutableStateOf(PhoneMapPoi("id", "src", GeoPoint(46.0, 7.0), PoiType.GENERIC, null, null)),
                hasFittedGpx = mutableStateOf(false),
                ui = mutableStateOf(initialUi),
            )
        val events = mutableListOf<String>()

        selectPhoneMapDiscoveryPoint(
            point = point,
            slots = slots,
            submit = {
                assertFalse(slots.pickingPoint.value)
                assertFalse(slots.nearMePending.value)
                assertEquals(point, slots.searchPoint.value)
                assertNull(slots.searchSelection.value)
                assertNull(slots.selectedPoi.value)
                assertTrue(slots.hasFittedGpx.value)
                assertEquals(initialUi, slots.ui.value)
                events += "submit"
            },
            bearing = {
                events += "bearing"
                42f
            },
        )

        assertEquals(listOf("submit", "bearing"), events)
        assertEquals(initialUi.requestSearchTarget(point, 42f), slots.ui.value)
    }
}
