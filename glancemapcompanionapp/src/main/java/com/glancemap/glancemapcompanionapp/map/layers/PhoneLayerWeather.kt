package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState

/**
 * The forecast on the map. It is a shortcut, not a tile of the Overlays row, because a saved forecast also shows
 * without internet. Like the other weather layers it is not drawn in 3D, where its tile is greyed.
 */
internal fun layerWeatherSpec(
    state: MapToolsLayerState,
    onSettings: (PhoneMapSettings) -> Unit,
): LayerShortcutSpec {
    val settings = state.mapSettings
    val block = LayerOverlayBlock.TERRAIN_3D.takeIf { state.terrain3dEnabled }
    return LayerShortcutSpec(
        PhoneLayerShortcut.WEATHER,
        R.string.map_layer_quick_weather,
        R.string.map_layer_weather_title,
        Icons.Filled.Cloud,
        checked = block == null && settings.weatherOverlayEnabled,
        enabled = block == null,
        reason = block?.reason,
    ) { onSettings(settings.copy(weatherOverlayEnabled = !settings.weatherOverlayEnabled)) }
}
