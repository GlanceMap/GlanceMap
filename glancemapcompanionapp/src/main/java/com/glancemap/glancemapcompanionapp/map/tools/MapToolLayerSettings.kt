package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneLayerPreferences

/** Layers settings: how to edit the panel's tiles, with the number hidden, then the map display settings. */
@Composable
internal fun MapToolsLayerSettings(
    state: MapToolsMapsState,
    actions: MapToolsPanelActions,
) {
    val preferences = rememberPhoneLayerPreferences()
    MapToolPanelColumn {
        MapToolsSettingsSection(
            title = stringResource(R.string.map_layer_tiles_edit),
            summary = stringResource(R.string.map_layer_overlays_hidden_count, preferences.state.hiddenTileCount),
            onClick = {
                preferences.tileEditRequested = true
                actions.onOpenTool(MapTool.LAYER)
            },
        )
        HorizontalDivider()
        MapToolsMapDisplaySettings(state, actions.maps)
    }
}

/** The Display page, shared by Maps settings and Layers settings. */
@Composable
internal fun MapToolsMapDisplaySettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
) {
    MapToolsMapDisplayOptions(state.settings, actions.onSettingsChanged)
    // Full screen lives in Display, with the watch's auto mode and kept controls.
    HorizontalDivider()
    MapToolsMapFullscreenSettings(state.settings, actions.onSettingsChanged)
}
