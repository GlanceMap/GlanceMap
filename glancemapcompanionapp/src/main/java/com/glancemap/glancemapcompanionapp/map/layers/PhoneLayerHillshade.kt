package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterHdr
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState

/**
 * Whether the base map can draw hill shading: online maps (MapLibre, from Mapterhorn's online elevation) and
 * Mapsforge offline maps (from the offline elevation data). MBTiles maps, raster or vector, cannot shade yet, and
 * No map has no map file for the Mapsforge hillshade layer. Change this rule when another map kind learns to shade.
 */
internal fun phoneMapCanHillshade(base: PhoneMapSource): Boolean =
    when (base) {
        PhoneMapSource.Online -> true
        is PhoneMapSource.Offline -> !base.map.isMbtiles
        PhoneMapSource.NoMap -> false
    }

/**
 * Hillshade toggles the one hill shading setting that both renderers read. The online map shades from online
 * elevation tiles, so only an offline map needs the offline elevation data, as the Layers button's dot already
 * assumes; without it the tile is disabled, like Slope.
 */
internal fun layerHillshadeSpec(
    state: MapToolsLayerState,
    onSettings: (PhoneMapSettings) -> Unit,
): LayerShortcutSpec {
    val settings = state.mapSettings
    val available = state.base == PhoneMapSource.Online || state.hasElevationData
    return LayerShortcutSpec(
        PhoneLayerShortcut.HILLSHADE,
        R.string.map_layer_quick_hillshade,
        R.string.map_tools_maps_hill_shading,
        Icons.Filled.FilterHdr,
        checked = available && settings.hillShadingEnabled,
        enabled = available,
        shown = phoneMapCanHillshade(state.base),
    ) { onSettings(settings.copy(hillShadingEnabled = !settings.hillShadingEnabled)) }
}
