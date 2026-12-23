package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState

/** The panel's shortcuts and overlays, which of the two is being edited, and the one-time card about hidden tiles. */
@Composable
internal fun LayerTileSections(
    state: MapToolsLayerState,
    actions: MapToolsLayerActions,
) {
    var editingShortcuts by rememberSaveable { mutableStateOf(false) }
    var editingOverlays by rememberSaveable { mutableStateOf(false) }
    val preferences = state.layerPreferences
    val saveHintSeen = {
        if (!preferences.hiddenTilesHintSeen) {
            actions.onLayerPreferencesChanged(preferences.copy(hiddenTilesHintSeen = true))
        }
    }
    LaunchedEffect(state.tileEditRequested) {
        if (!state.tileEditRequested) return@LaunchedEffect
        editingShortcuts = true
        editingOverlays = true
        saveHintSeen()
        actions.onTileEditOpened()
    }
    LayerShortcuts(
        state = state,
        edit =
            LayerTileEditMode(editingShortcuts) { editing ->
                editingShortcuts = editing
                saveHintSeen()
            },
        onTerrainPreview = actions.onOpenTerrainPreview,
        onSettings = actions.onMapSettingsChanged,
        onPreferencesChanged = actions.onLayerPreferencesChanged,
    )
    LayerOverlays(
        state = state,
        edit =
            LayerTileEditMode(editingOverlays) { editing ->
                editingOverlays = editing
                saveHintSeen()
            },
        onSettings = actions.onMapSettingsChanged,
        onPreferencesChanged = actions.onLayerPreferencesChanged,
    )
    val hiddenTiles = preferences.hiddenTileCount
    if (hiddenTiles > 0 && !preferences.hiddenTilesHintSeen) LayerHiddenTilesHint(hiddenTiles, saveHintSeen)
}
