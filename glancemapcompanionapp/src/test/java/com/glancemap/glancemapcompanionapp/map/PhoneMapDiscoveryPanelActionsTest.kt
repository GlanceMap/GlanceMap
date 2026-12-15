package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapDiscoveryPanelActionsTest {
    @Test
    fun nearMeAndMapSelectionKeepPermissionAndCancellationOrder() {
        val fixture = Fixture()
        fixture.picking.value = true
        fixture.actions.mapActions().onNearMe()
        assertFalse(fixture.picking.value)
        assertTrue(fixture.pending.value)
        assertEquals(listOf("permission:false:true"), fixture.events)

        fixture.events.clear()
        fixture.permitted = true
        val before = fixture.ui.value
        fixture.actions.mapActions().onChoosePoint()
        assertTrue(fixture.picking.value)
        assertFalse(fixture.pending.value)
        assertEquals(before.collapseTool(), fixture.ui.value)
        fixture.actions.mapActions().onUseMapCenter()
        assertEquals(listOf("point:46.0:7.0"), fixture.events)
        fixture.actions.mapActions().onDismiss()
        assertFalse(fixture.picking.value)
        assertFalse(fixture.pending.value)
        fixture.actions.mapActions().onNearMe()
        assertEquals(listOf("point:46.0:7.0"), fixture.events)
    }

    @Test
    fun previewMovesTheMapAndOnlyRestoresFitWhenAPreviewExisted() {
        val fixture = Fixture()
        val trail = PublishedTrail("trail", "Trail", emptyList(), geometry = listOf(TrailPoint(GeoPoint(46.0, 7.0))))
        fixture.fitted.value = false
        fixture.actions.preview(null)
        assertFalse(fixture.fitted.value)

        fixture.fitted.value = true
        val originalMode = fixture.ui.value.mapMode
        fixture.actions.preview(trail)
        assertEquals(trail, fixture.preview.value)
        assertFalse(fixture.fitted.value)
        assertEquals(originalMode.detachFromLocation(fixture.camera.bearingDegrees), fixture.ui.value.mapMode)

        fixture.actions.preview(null)
        assertNull(fixture.preview.value)
        assertTrue(fixture.fitted.value)
        fixture.fitted.value = false
        fixture.actions.preview(trail.copy(geometry = emptyList()))
        assertFalse(fixture.fitted.value)
        fixture.actions.preview(null)
        assertTrue(fixture.fitted.value)
    }

    @Test
    fun libraryAndSearchActionsKeepTheirExistingCallbacks() {
        val fixture = Fixture()
        fixture.actions.openSearchPlace()
        assertEquals(listOf("search"), fixture.events)
        val expected = fixture.ui.value.openToolPage(MapTool.LIBRARY, featureSettings = false)
        fixture.actions.openLibrary()
        assertFalse(fixture.open.value)
        assertEquals(expected, fixture.ui.value)
    }

    private class Fixture {
        val ui = mutableStateOf(PhoneMapUiState().openToolPage(MapTool.GPX, featureSettings = false))
        val open = mutableStateOf(true)
        val picking = mutableStateOf(false)
        val pending = mutableStateOf(false)
        val preview = mutableStateOf<PublishedTrail?>(null)
        val fitted = mutableStateOf(true)
        val camera = defaultPhoneMapCamera.copy(bearingDegrees = 42f)
        val events = mutableListOf<String>()
        var permitted = false
        val actions =
            PhoneMapDiscoveryPanelActions(
                slots = PhoneMapDiscoveryPanelSlots(ui, open, picking, pending, preview, fitted),
                dependencies =
                    PhoneMapDiscoveryPanelDependencies(
                        currentCamera = { camera },
                        hasLocationPermission = { permitted },
                        requestLocationPermission = { events += "permission:${picking.value}:${pending.value}" },
                        currentPointer = { PhoneMapCoordinate(46.0, 7.0) },
                        selectPoint = { events += "point:${it.latitude}:${it.longitude}" },
                        searchPlace = { events += "search" },
                    ),
            )
    }
}
