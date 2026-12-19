package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSlots
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolSettingsPage
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.openSettingsSearch
import com.glancemap.glancemapcompanionapp.map.tools.openSettingsSearchResult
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

    @Test
    fun backFromAMapsResultReturnsToTheSearchAndTheHostToGeneral() {
        val search = PhoneMapUiState().openToolPage(MapTool.SETTINGS, featureSettings = false).openSettingsSearch()
        val f = Fixture(PhoneMapBackInputs(settingsPage = true, initialToolSettings = true))
        // Also from a tool's first page, where Back normally leaves the settings page.
        listOf(MapToolFeatureSettingsSection.ROOT, MapToolFeatureSettingsSection.MAP_DISPLAY).forEach { section ->
            f.events.clear()
            f.slots.ui.value = search.openSettingsSearchResult(MapToolSettingsPage(MapTool.MAPS, section))
            f.back.onBack()
            assertEquals(search, f.slots.ui.value)
            assertEquals(listOf("menu"), f.events)
        }
    }

    @Test
    fun backFromAGeneralResultStaysOnTheHostsPage() {
        val search = PhoneMapUiState().openToolPage(MapTool.SETTINGS, featureSettings = false).openSettingsSearch()
        val f = Fixture(PhoneMapBackInputs(settingsPage = true))
        val gps = MapToolSettingsPage(MapTool.SETTINGS, MapToolFeatureSettingsSection.GENERAL_GPS)
        f.slots.ui.value = search.openSettingsSearchResult(gps)
        f.back.onBack()
        assertEquals(search, f.slots.ui.value)
        assertTrue(f.events.isEmpty())
    }

    @Test
    fun backFromMoreInfoGoesToTheTrailThenTheListThenTheMap() {
        val f = Fixture()
        f.trailOpen = true
        f.slots.ui.value =
            PhoneMapUiState().openToolPage(MapTool.TRAILS, featureSettings = false).expandTool()

        f.back.onBack()
        assertEquals(MapToolPanelMode.SPLIT, f.slots.ui.value.toolPanel.mode)
        assertTrue(f.trailOpen)
        f.back.onBack()
        assertEquals(MapToolPanelMode.SPLIT, f.slots.ui.value.toolPanel.mode)
        assertEquals(listOf("trail"), f.events)
        f.back.onBack()
        assertEquals(MapToolPanelMode.CLOSED, f.slots.ui.value.toolPanel.mode)
    }

    @Test
    fun anotherToolsBackLeavesTheOpenTrailAlone() {
        val f = Fixture()
        f.trailOpen = true
        f.slots.ui.value = PhoneMapUiState().openToolPage(MapTool.LIBRARY, featureSettings = false)
        f.back.onBack()
        assertTrue(f.trailOpen)
        assertEquals(MapToolPanelMode.CLOSED, f.slots.ui.value.toolPanel.mode)
    }

    private class Fixture(
        inputs: PhoneMapBackInputs = PhoneMapBackInputs(),
    ) {
        val events = mutableListOf<String>()
        var trailOpen = false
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
                    closeTrail = {
                        trailOpen.also {
                            if (it) events.add("trail")
                            trailOpen = false
                        }
                    },
                    openMenu = { events.add("menu") },
                ),
            )
    }
}
