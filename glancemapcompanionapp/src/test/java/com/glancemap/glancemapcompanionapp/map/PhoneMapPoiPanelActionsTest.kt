package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PhoneMapPoiPanelActionsTest {
    @Test
    fun visibilityAndSelectionKeepTheExistingMapUpdateOrder() {
        val ui = mutableStateOf(PhoneMapUiState())
        val selected = mutableStateOf<PhoneMapPoi?>(null)
        val settings = mutableStateOf(PhoneMapPoiSettings())
        val camera = defaultPhoneMapCamera.copy(bearingDegrees = 42f)
        val reads = mutableListOf<String?>()
        val actions =
            PhoneMapPoiPanelActions(
                PhoneMapPoiPanelDependencies(
                    ui = ui,
                    selectedPoi = selected,
                    settings = settings,
                    currentCamera = {
                        reads += selected.value?.id
                        camera
                    },
                    saveSettings = { it },
                ),
            )
        actions.setVisibility(false)
        assertFalse(ui.value.contentVisibility.pois)
        val poi = PhoneMapPoi("poi", "source", GeoPoint(46.0, 7.0), PoiType.GENERIC, "POI", null)
        val before = ui.value
        actions.showPoi(poi)
        assertEquals(poi, selected.value)
        assertEquals(listOf("poi"), reads)
        assertEquals(before.requestSearchTarget(PhoneMapCoordinate(46.0, 7.0), camera.bearingDegrees), ui.value)
    }

    @Test
    fun settingsStoreTheValueReturnedByPreferences() {
        val settings = mutableStateOf(PhoneMapPoiSettings())
        val requested = PhoneMapPoiSettings(popupAutoCloseEnabled = true, popupTimeoutSeconds = 12)
        val saved = requested.copy(popupTimeoutSeconds = 15)
        var savedRequest: PhoneMapPoiSettings? = null
        val actions =
            PhoneMapPoiPanelActions(
                PhoneMapPoiPanelDependencies(
                    ui = mutableStateOf(PhoneMapUiState()),
                    selectedPoi = mutableStateOf(null),
                    settings = settings,
                    currentCamera = { defaultPhoneMapCamera },
                    saveSettings = {
                        savedRequest = it
                        saved
                    },
                ),
            )
        actions.updateSettings(requested)
        assertEquals(requested, savedRequest)
        assertEquals(saved, settings.value)
    }
}
