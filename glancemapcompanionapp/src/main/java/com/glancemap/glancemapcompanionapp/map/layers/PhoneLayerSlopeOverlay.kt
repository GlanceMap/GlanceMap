package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Landscape
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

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

/** The slope choice stays the existing map setting, so a slope overlay turned on before keeps showing. */
internal fun slopeOverlaySpec(
    settings: PhoneMapSettings,
    block: LayerOverlayBlock?,
    onSettings: (PhoneMapSettings) -> Unit,
): LayerOverlaySpec =
    LayerOverlaySpec(
        id = "slope",
        label = R.string.map_layer_quick_slope,
        icon = Icons.Filled.Landscape,
        chosen = settings.reliefOverlayEnabled,
        block = block,
        note = R.string.map_layer_overlay_slope_note,
        onChange = { on -> onSettings(settings.copy(reliefOverlayEnabled = on)) },
    )
