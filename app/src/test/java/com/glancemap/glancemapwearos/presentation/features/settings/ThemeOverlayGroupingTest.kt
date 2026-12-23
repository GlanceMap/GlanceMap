package com.glancemap.glancemapwearos.presentation.features.settings

import com.glancemap.glancemapwearos.domain.model.maps.theme.ThemeListItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeOverlayGroupingTest {
    @Test
    fun groupsTiramisuPoiAndTransportOverlaysAsPoi() {
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("tms_food"))
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("tms_acco"))
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("tms_trans-pub"))
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("tms_huts"))
    }

    @Test
    fun groupsTiramisuNetworkOverlaysAsRoutes() {
        assertEquals("routes", ThemeOverlayGrouping.groupIdForOverlay("tms_hknw"))
        assertEquals("routes", ThemeOverlayGrouping.groupIdForOverlay("tms_cynw"))
        assertEquals("routes", ThemeOverlayGrouping.groupIdForOverlay("tms_tracks-cycle"))
    }

    @Test
    fun groupsHikeRideSightPoiOverlaysAsPoi() {
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("publictrans"))
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("shop"))
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("hut_shelter"))
        assertEquals("poi", ThemeOverlayGrouping.groupIdForOverlay("infrastructure"))
    }

    @Test
    fun keepsMapDensityTogglesInMapDetails() {
        assertEquals("map", ThemeOverlayGrouping.groupIdForOverlay("more"))
        assertEquals("map", ThemeOverlayGrouping.groupIdForOverlay("less"))
    }

    @Test
    fun groupsVoluntaryRouteAndWinterOverlays() {
        assertEquals("routes", ThemeOverlayGrouping.groupIdForOverlay("h_routes"))
        assertEquals("routes", ThemeOverlayGrouping.groupIdForOverlay("c_s_color_routes"))
        assertEquals("routes", ThemeOverlayGrouping.groupIdForOverlay("mtb_routes"))
        assertEquals("winter", ThemeOverlayGrouping.groupIdForOverlay("ski"))
    }

    @Test
    fun settingsKeepTheCreatorsOrderInsideTheirGroup() {
        val overlays =
            listOf("placenames" to "places", "ski" to "winter", "tracks" to "tracks", "hiking" to "paths")
                .map { (id, name) -> ThemeListItem.Overlay(id, name, enabled = true, defaultEnabled = true) }

        val groups = buildOverlayGroups(overlays).associate { group -> group.id to group.overlays.map { it.layerId } }

        assertEquals(mapOf("winter" to listOf("ski"), "routes" to listOf("placenames", "tracks", "hiking")), groups)
    }
}
