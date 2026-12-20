package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapTerrainPanelActionsTest {
    @Test
    fun onlinePreviewKeepsCurrentCameraSettingsAndCanBeClosed() {
        val fixture = Fixture()
        fixture.actions.togglePreview()

        val preview = requireNotNull(fixture.preview.value)
        assertTrue(fixture.requested.value)
        assertEquals(GeoPoint(fixture.camera.latitude, fixture.camera.longitude), fixture.center[0])
        assertEquals(PHONE_WORLDWIND_DEFAULT_TILT_DEGREES, fixture.tilt[0], 0.0)
        assertNull(preview.map)
        assertEquals(fixture.provider, preview.onlineProvider)
        assertEquals(fixture.camera, preview.camera)
        assertEquals(fixture.settings.onlineElevationEnabled, preview.onlineElevationEnabled)
        assertEquals(fixture.settings.terrain3dHikingThemeEnabled, preview.hikingThemeEnabled)
        assertEquals(fixture.settings.demSource, preview.demSource)
        assertEquals(fixture.theme, preview.theme)
        assertEquals(7L, preview.terrainDataVersion)

        fixture.actions.togglePreview()
        assertFalse(fixture.requested.value)
        assertNull(fixture.preview.value)
    }

    @Test
    fun offlinePreviewUsesTheOfflineMapAndNoOnlineProvider() {
        val fixture = Fixture()
        val map = PhoneOfflineMap(File("offline.map"))
        fixture.ui.value = fixture.ui.value.copy(source = PhoneMapSource.Offline(map))
        fixture.offlineMap = map
        fixture.actions.togglePreview()

        val preview = requireNotNull(fixture.preview.value)
        assertEquals(map, preview.map)
        assertNull(preview.onlineProvider)
    }

    @Test
    fun mbtilesDoesNotOpenMapsforgeOnlyTerrain() {
        val fixture = Fixture()
        val map = PhoneOfflineMap(File("offline.mbtiles"))
        fixture.ui.value = fixture.ui.value.copy(source = PhoneMapSource.Offline(map))
        fixture.offlineMap = map
        fixture.actions.togglePreview()
        assertNull(fixture.preview.value)
        assertFalse(fixture.requested.value)
    }

    private class Fixture {
        val preview = mutableStateOf<PhoneWorldWindPreview?>(null)
        val requested = mutableStateOf(false)
        val center = arrayOfNulls<GeoPoint>(1)
        val tilt = doubleArrayOf(12.0)
        val ui = mutableStateOf(PhoneMapUiState())
        val camera = defaultPhoneMapCamera.copy(latitude = 46.0, longitude = 7.0, zoom = 12.0)
        val provider = PhoneMapRendererCatalog.mainOnlineRasterProvider
        val settings = PhoneMapSettings(onlineElevationEnabled = true, terrain3dHikingThemeEnabled = false)
        val theme = PhoneOfflineThemeCatalog.defaultConfig
        var offlineMap: PhoneOfflineMap? = null
        val actions =
            PhoneMapTerrainPanelActions(
                slots = PhoneMapTerrainPanelSlots(preview, requested, center, tilt),
                dependencies =
                    PhoneMapTerrainPanelDependencies(
                        currentUi = { ui.value },
                        currentCamera = { camera },
                        baseOfflineMap = { offlineMap },
                        onlineProvider = { provider },
                        currentSettings = { settings },
                        currentTheme = { theme },
                        terrainDataVersion = { 7L },
                    ),
            )
    }
}
