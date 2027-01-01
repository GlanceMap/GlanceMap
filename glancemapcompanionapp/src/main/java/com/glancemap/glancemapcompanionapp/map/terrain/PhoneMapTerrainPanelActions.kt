package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.supportsTerrain3d
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import com.glancemap.trailcore.geo.GeoPoint

internal class PhoneMapTerrainPanelSlots(
    val preview: MutableState<PhoneWorldWindPreview?>,
    val requested: MutableState<Boolean>,
    val center: Array<GeoPoint?>,
    val tilt: DoubleArray,
)

internal data class PhoneMapTerrainPanelDependencies(
    val currentUi: () -> PhoneMapUiState,
    val currentCamera: () -> PhoneMapCameraSnapshot,
    val baseOfflineMap: () -> PhoneOfflineMap?,
    val onlineProvider: () -> OnlineMapProvider,
    val currentSettings: () -> PhoneMapSettings,
    val currentTheme: () -> PhoneOfflineThemeConfig,
    val terrainDataVersion: () -> Long,
)

internal class PhoneMapTerrainPanelActions(
    private val slots: PhoneMapTerrainPanelSlots,
    private val dependencies: PhoneMapTerrainPanelDependencies,
) {
    fun togglePreview() {
        if (slots.preview.value == null && dependencies.baseOfflineMap()?.supportsTerrain3d() == false) return
        slots.requested.value = slots.preview.value == null
        if (slots.preview.value != null) {
            slots.preview.value = null
        } else {
            slots.center[0] = GeoPoint(dependencies.currentCamera().latitude, dependencies.currentCamera().longitude)
            slots.tilt[0] = PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
            slots.preview.value =
                PhoneWorldWindPreview(
                    map = dependencies.baseOfflineMap(),
                    onlineProvider =
                        dependencies.onlineProvider().takeIf {
                            dependencies.currentUi().source == PhoneMapSource.Online
                        },
                    onlineElevationEnabled = dependencies.currentSettings().onlineElevationEnabled,
                    theme = dependencies.currentTheme(),
                    hikingThemeEnabled = dependencies.currentSettings().terrain3dHikingThemeEnabled,
                    demSource = dependencies.currentSettings().demSource,
                    terrainDataVersion = dependencies.terrainDataVersion(),
                    camera = dependencies.currentCamera(),
                )
        }
    }
}
