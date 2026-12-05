package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSlots
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapBackNavigationTest {
    @Test
    fun weatherSelectionTakesPriorityOverSearchAndPoi() {
        val f = Fixture(PhoneMapBackInputs(weatherSelection = true))
        f.slots.searchOpen.value = true
        f.slots.poiActive.value = true
        f.back.onBack()
        assertEquals(listOf("weather"), f.events)
        assertTrue(f.slots.searchOpen.value)
        assertTrue(f.slots.poiActive.value)
    }

    @Test
    fun busyPoiDialogStaysOpenAndThenClearsItsStateWhenAvailable() {
        val f = Fixture()
        f.slots.poiDialog.value = true
        f.slots.poiBusy.value = true
        f.slots.poiError.value = true
        f.slots.poiPoint.value = PhoneMapCoordinate(46.0, 6.0)
        f.back.onBack()
        assertTrue(f.slots.poiDialog.value)
        assertTrue(f.slots.poiError.value)
        f.slots.poiBusy.value = false
        f.back.onBack()
        assertFalse(f.slots.poiDialog.value)
        assertEquals(null, f.slots.poiPoint.value)
        assertFalse(f.slots.poiError.value)
    }

    @Test
    fun searchClosesBeforePointSelectionAndRouteBuilder() {
        val f = Fixture(PhoneMapBackInputs(routeBuilderVisible = true))
        f.slots.searchOpen.value = true
        f.slots.poiActive.value = true
        f.back.onBack()
        assertFalse(f.slots.searchOpen.value)
        assertTrue(f.slots.poiActive.value)
        assertEquals(listOf("search"), f.events)
        f.back.onBack()
        assertFalse(f.slots.poiActive.value)
        f.back.onBack()
        assertEquals(listOf("search", "builder"), f.events)
    }

    @Test
    fun routeAnalysisSelectionEnablesBackAndIsClearedBeforePoi() {
        val f = Fixture()
        f.analysis.slots.selectingPointB.value = true
        f.slots.poiActive.value = true
        assertTrue(f.back.isEnabled())
        f.back.onBack()
        assertFalse(f.analysis.slots.selectingPointB.value)
        assertTrue(f.slots.poiActive.value)
    }

    @Test
    fun settingsRootBackOpensMenuBeforeClosingSearch() {
        val f = Fixture(PhoneMapBackInputs(settingsPage = true))
        f.slots.searchOpen.value = true
        f.back.onBack()
        assertEquals(listOf("menu"), f.events)
        assertTrue(f.slots.searchOpen.value)
    }

    private class Fixture(
        inputs: PhoneMapBackInputs = PhoneMapBackInputs(),
    ) {
        val events = mutableListOf<String>()
        val analysis =
            PhoneMapRouteAnalysisState(
                PhoneMapRouteAnalysisSlots(
                    mutableStateOf(null),
                    mutableStateOf(null),
                    mutableStateOf(false),
                    mutableStateOf(null),
                    mutableStateOf(PhoneMapRouteAnalysisRequestState()),
                    mutableStateOf(null),
                    mutableStateOf(null),
                ),
            )
        val slots =
            PhoneMapBackSlots(
                mutableStateOf(PhoneMapUiState()),
                mutableStateOf(false),
                mutableStateOf(false),
                mutableStateOf(false),
                mutableStateOf(null),
                analysis,
                mutableStateOf(false),
                mutableStateOf(false),
                mutableStateOf(false),
                mutableStateOf(null),
                mutableStateOf(false),
            )
        val back =
            PhoneMapBackNavigation(
                inputs,
                slots,
                PhoneMapBackActions(
                    cancelWeather = { events.add("weather") },
                    cancelCheckpoint = { events.add("checkpoint") },
                    cancelSearch = { events.add("search") },
                    closeRouteBuilder = { events.add("builder") },
                    openMenu = { events.add("menu") },
                ),
            )
    }
}
