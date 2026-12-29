package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState

/**
 * Forecast rain, snow and storms. Unlike the other overlays it is not greyed without internet, as a saved forecast
 * still shows; like them it is not drawn in 3D.
 */
internal fun forecastOverlaySpec(
    state: MapToolsLayerState,
    onSettings: (PhoneMapSettings) -> Unit,
): LayerOverlaySpec {
    val settings = state.mapSettings
    return LayerOverlaySpec(
        id = "forecast",
        label = R.string.map_layer_overlay_forecast,
        icon = Icons.Filled.Cloud,
        chosen = settings.weatherOverlayEnabled,
        block = LayerOverlayBlock.TERRAIN_3D.takeIf { state.terrain3dEnabled },
        note = R.string.map_layer_overlay_forecast_note,
        onChange = { on -> onSettings(settings.copy(weatherOverlayEnabled = on)) },
    )
}
