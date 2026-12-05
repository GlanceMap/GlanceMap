package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestInput
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSelectionPhase
import com.glancemap.glancemapcompanionapp.map.routeanalysis.computePhoneMapRouteAnalysisRequest
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapGpxPanelActionsTest {
    @Test
    fun disablingTheInspectedTrackClearsBeforeTogglingIt() {
        val fixture = Fixture()

        fixture.actions.toggleItem("route")

        assertEquals(listOf("clear", "toggle:route"), fixture.events)
        fixture.events.clear()
        fixture.items = listOf(fixture.item.copy(enabled = false))
        fixture.actions.toggleItem("route")
        assertEquals(listOf("invalidate", "toggle:route"), fixture.events)
    }

    @Test
    fun hidingTracksClearsInspectionAndSettingsChangesInvalidateOrClear() {
        val fixture = Fixture()

        fixture.actions.setVisibility(false)
        assertFalse(fixture.ui.value.contentVisibility.gpxTracks)
        assertEquals(listOf("clear"), fixture.events)
        fixture.events.clear()
        fixture.actions.setVisibility(true)
        assertTrue(fixture.ui.value.contentVisibility.gpxTracks)
        fixture.actions.updateSettings(PhoneMapGpxSettings(inspectionEnabled = true))
        fixture.actions.updateSettings(PhoneMapGpxSettings(inspectionEnabled = false))
        assertEquals(listOf("invalidate", "save", "clear", "save"), fixture.events)
    }

    @Test
    fun applyingAppearanceUsesTheCurrentSettingsAndStoresTheSavedResult() {
        val fixture = Fixture()
        val current = PhoneMapGpxSettings(inspectionEnabled = false)
        val next = PhoneMapGpxSettings(inspectionEnabled = true)
        fixture.settings.value = current

        fixture.actions.applyAppearanceToAll(next)

        assertEquals(listOf("appearance:false"), fixture.events)
        assertEquals(next, fixture.settings.value)
    }

    private class Fixture {
        val events = mutableListOf<String>()
        val ui = mutableStateOf(PhoneMapUiState())
        val settings = mutableStateOf(PhoneMapGpxSettings())
        val item =
            PhoneMapGpxItem(
                id = "route",
                displayName = "route",
                track =
                    PhoneMapGpxTrack(
                        id = "route",
                        points =
                            listOf(
                                TrailPoint(GeoPoint(46.0, 6.0), elevationMeters = 100.0),
                                TrailPoint(GeoPoint(46.0, 6.01), elevationMeters = 150.0),
                            ),
                    ),
                enabled = true,
            )
        var items = listOf(item)
        val requestPair =
            PhoneMapRouteAnalysisRequestState().begin(
                PhoneMapRouteAnalysisRequestInput(
                    phase = PhoneMapRouteAnalysisSelectionPhase.POINT_A,
                    press = PhoneMapCoordinate(46.0, 6.005),
                    candidateItems = listOf(item),
                    currentAnalysis = null,
                    currentTrackRevision = null,
                    settings = PhoneMapGpxSettings(),
                    generalSettings = PhoneGeneralSettings(),
                ),
            )
        val request = requestPair.second
        val analysis = requireNotNull(computePhoneMapRouteAnalysisRequest(request)).analysis
        val actions =
            PhoneMapGpxPanelActions(
                PhoneMapGpxPanelDependencies(
                    ui = ui,
                    settings = settings,
                    items = { items },
                    analysis = { analysis },
                    clearAnalysis = { events.add("clear") },
                    invalidateAnalysis = { events.add("invalidate") },
                    toggleItem = { events.add("toggle:$it") },
                    saveSettings = {
                        events.add("save")
                        it
                    },
                    applyAppearanceToAll = { current, next ->
                        events.add("appearance:${current.inspectionEnabled}")
                        next
                    },
                ),
            )
    }
}
