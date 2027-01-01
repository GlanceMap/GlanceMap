package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationCity
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapSupportsTilt
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState

/**
 * 3D buildings switches the existing tilted-view setting. Only OpenFreeMap draws buildings in 3D. A missing
 * connection does not grey it, because map areas already loaded keep their buildings.
 */
internal fun buildingsOverlaySpec(
    state: MapToolsLayerState,
    onSettings: (PhoneMapSettings) -> Unit,
): LayerOverlaySpec {
    val canTilt = phoneMapSupportsTilt(state.base, state.baseOnlineSource, state.comparison.layer)
    return LayerOverlaySpec(
        id = PhoneLayerOverlay.BUILDINGS_3D.id,
        label = R.string.map_layer_quick_tilt,
        icon = Icons.Filled.LocationCity,
        chosen = state.mapSettings.tiltedViewEnabled,
        block =
            when {
                state.terrain3dEnabled -> LayerOverlayBlock.TERRAIN_3D
                canTilt -> null
                else -> LayerOverlayBlock.OPEN_FREE_MAP_ONLY
            },
        note = R.string.map_layer_overlay_buildings_note,
        onChange = { on -> onSettings(state.mapSettings.copy(tiltedViewEnabled = on)) },
    )
}
