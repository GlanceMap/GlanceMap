package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewCurrentValues
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewInputs
import com.glancemap.glancemapcompanionapp.map.terrain.refreshPhoneMapTerrainPreview
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PhoneMapTerrainPreviewRefreshTest {
    @Test
    fun refreshReadsCurrentMutableSettingsButKeepsTheCapturedMapAndCamera() {
        val map = PhoneOfflineMap(File("offline.map"))
        val camera = defaultPhoneMapCamera.copy(latitude = 46.0, longitude = 7.0)
        val provider = PhoneMapRendererCatalog.mainOnlineRasterProvider
        val input =
            PhoneMapTerrainPreviewInputs(
                source = PhoneMapSource.Offline(map),
                onlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                onlineProvider = provider,
                theme = PhoneOfflineThemeCatalog.defaultConfig,
                settings = PhoneMapSettings(onlineElevationEnabled = false),
                terrainDataVersion = 0L,
                camera = { camera },
            )
        val slots =
            PhoneMapTerrainPanelSlots(
                mutableStateOf(null),
                mutableStateOf(true),
                arrayOf<GeoPoint?>(GeoPoint(47.0, 8.0)),
                doubleArrayOf(72.0),
            )
        val currentSettings = PhoneMapSettings(onlineElevationEnabled = true, terrain3dHikingThemeEnabled = true)
        val currentTheme = PhoneOfflineThemeCatalog.defaultConfig.copy(labelScale = 1.25f)
        val calls = mutableListOf<String>()
        val current =
            PhoneMapTerrainPreviewCurrentValues(
                source = {
                    calls += "source"
                    PhoneMapSource.Online
                },
                settings = {
                    calls += "settings"
                    currentSettings
                },
                theme = {
                    calls += "theme"
                    currentTheme
                },
                terrainDataVersion = {
                    calls += "version"
                    7L
                },
            )

        refreshPhoneMapTerrainPreview(input, slots, current)

        val preview = requireNotNull(slots.preview.value)
        assertEquals(map, preview.map)
        assertEquals(provider, preview.onlineProvider)
        assertEquals(currentSettings.onlineElevationEnabled, preview.onlineElevationEnabled)
        assertEquals(currentSettings.terrain3dHikingThemeEnabled, preview.hikingThemeEnabled)
        assertEquals(currentSettings.demSource, preview.demSource)
        assertEquals(currentTheme, preview.theme)
        assertEquals(7L, preview.terrainDataVersion)
        assertEquals(camera.copy(latitude = 47.0, longitude = 8.0), preview.camera)
        assertEquals(72.0, preview.tiltDegrees, 0.0)
        assertEquals(listOf("source", "settings", "theme", "settings", "settings", "version"), calls)
    }
}
