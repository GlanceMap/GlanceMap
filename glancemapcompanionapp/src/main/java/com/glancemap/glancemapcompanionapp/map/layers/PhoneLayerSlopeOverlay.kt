package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Landscape
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState

/**
 * Slope over Mapsforge maps and No map is computed from downloaded elevation files, so it works offline; over
 * online and MBTiles maps (both drawn by MapLibre) it is computed from online elevation tiles.
 */
internal fun slopeOverlayBlock(
    base: PhoneMapSource,
    terrain3d: Boolean,
    online: Boolean,
    hasElevationData: Boolean,
): LayerOverlayBlock? {
    val localElevation = base == PhoneMapSource.NoMap || (base as? PhoneMapSource.Offline)?.map?.isMbtiles == false
    return when {
        terrain3d -> LayerOverlayBlock.TERRAIN_3D
        localElevation -> LayerOverlayBlock.NO_ELEVATION.takeUnless { hasElevationData }
        else -> LayerOverlayBlock.NO_INTERNET.takeUnless { online }
    }
}

/**
 * The Slope shortcut switches the existing map setting, so a slope overlay turned on before keeps showing. It is
 * greyed with its reason where slope cannot be drawn, and its note stays under the shortcuts while it is shown.
 */
internal fun layerSlopeSpec(
    state: MapToolsLayerState,
    online: Boolean,
    onSettings: (PhoneMapSettings) -> Unit,
): LayerShortcutSpec {
    val settings = state.mapSettings
    val block = slopeOverlayBlock(state.base, state.terrain3dEnabled, online, state.hasElevationData)
    return LayerShortcutSpec(
        PhoneLayerShortcut.SLOPE,
        R.string.map_layer_quick_slope,
        R.string.map_layer_quick_slope,
        Icons.Filled.Landscape,
        checked = block == null && settings.reliefOverlayEnabled,
        enabled = block == null,
        shown = true,
        reason = block?.reason,
        note = R.string.map_layer_overlay_slope_note,
    ) { onSettings(settings.copy(reliefOverlayEnabled = !settings.reliefOverlayEnabled)) }
}
