package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKinds
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.supportsTerrain3d
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PhoneMapTerrainPreviewInputs(
    val source: PhoneMapSource,
    val onlineSource: PhoneOnlineMapSource,
    val onlineProvider: OnlineMapProvider,
    val theme: PhoneOfflineThemeConfig,
    val settings: PhoneMapSettings,
    val terrainDataVersion: Long,
    val camera: () -> PhoneMapCameraSnapshot,
)

internal data class PhoneMapTerrainPreviewCurrentValues(
    val source: () -> PhoneMapSource,
    val settings: () -> PhoneMapSettings,
    val theme: () -> PhoneOfflineThemeConfig,
    val terrainDataVersion: () -> Long,
)

@Composable
internal fun PhoneMapTerrainPreviewEffect(
    inputs: PhoneMapTerrainPreviewInputs,
    slots: PhoneMapTerrainPanelSlots,
    current: PhoneMapTerrainPreviewCurrentValues,
) {
    LaunchedEffect(
        inputs.source,
        inputs.onlineSource,
        inputs.theme,
        inputs.settings.onlineElevationEnabled,
        inputs.settings.demSource,
        inputs.terrainDataVersion,
        inputs.settings.terrain3dHikingThemeEnabled,
    ) {
        // Reading an MBTiles file's kind first lets a vector file close 3D and grey out its Layers tile.
        val mbtiles = (inputs.source as? PhoneMapSource.Offline)?.map?.takeIf { it.isMbtiles }
        mbtiles?.let { withContext(Dispatchers.IO) { PhoneMbtilesKinds.read(it.file) } }
        refreshPhoneMapTerrainPreview(inputs, slots, current)
    }
}

internal fun refreshPhoneMapTerrainPreview(
    inputs: PhoneMapTerrainPreviewInputs,
    slots: PhoneMapTerrainPanelSlots,
    current: PhoneMapTerrainPreviewCurrentValues,
) {
    if ((inputs.source as? PhoneMapSource.Offline)?.map?.supportsTerrain3d() == false) {
        slots.requested.value = false
        slots.preview.value = null
        return
    }
    if (slots.requested.value) {
        val center = slots.center[0]
        val camera = inputs.camera()
        slots.preview.value =
            PhoneWorldWindPreview(
                map = (inputs.source as? PhoneMapSource.Offline)?.map,
                onlineProvider = inputs.onlineProvider.takeIf { current.source() == PhoneMapSource.Online },
                onlineElevationEnabled = current.settings().onlineElevationEnabled,
                theme = current.theme(),
                hikingThemeEnabled = current.settings().terrain3dHikingThemeEnabled,
                demSource = current.settings().demSource,
                terrainDataVersion = current.terrainDataVersion(),
                tiltDegrees = slots.tilt[0],
                camera =
                    camera.copy(
                        latitude = center?.latitude ?: camera.latitude,
                        longitude = center?.longitude ?: camera.longitude,
                    ),
            )
    }
}
