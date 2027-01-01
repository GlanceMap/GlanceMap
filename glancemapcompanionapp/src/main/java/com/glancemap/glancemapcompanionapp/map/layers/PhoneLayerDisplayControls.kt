@file:Suppress("TooManyFunctions") // Splitting or renaming this file is a separate refactor.

package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineTheme
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.localizedLabel
import com.glancemap.glancemapcompanionapp.map.offline.rememberPhoneMbtilesKind
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.phoneTerrain3dIcon
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.weather.rememberValidatedInternet

internal const val LAYER_SHORTCUT_COLUMNS = 4
internal val layerShortcutSpacing = 8.dp
internal val layerShortcutShape = RoundedCornerShape(12.dp)

/** What one shortcut looks like and does for the current map; it is greyed where it cannot apply. */
internal data class LayerShortcutSpec(
    val shortcut: PhoneLayerShortcut,
    @param:StringRes val label: Int,
    @param:StringRes val description: Int,
    val icon: ImageVector,
    val checked: Boolean,
    val enabled: Boolean,
    /** Why a greyed shortcut cannot be used, shown under the tiles when it is tapped. */
    @param:StringRes val reason: Int? = null,
    /** What to know about the shortcut's layer, shown under the tiles for a moment after it is switched on. */
    @param:StringRes val note: Int? = null,
    val onClick: () -> Unit,
)

@Composable
private fun layerShortcutSpecs(
    state: MapToolsLayerState,
    onTerrainPreview: (() -> Unit)?,
    onSettings: (PhoneMapSettings) -> Unit,
): Map<PhoneLayerShortcut, LayerShortcutSpec> {
    val settings = state.mapSettings
    return listOf(
        LayerShortcutSpec(
            PhoneLayerShortcut.ELEVATION,
            R.string.map_layer_quick_elevation,
            R.string.map_tools_maps_live_elevation,
            Icons.Filled.Terrain,
            checked = settings.liveElevationEnabled,
            enabled = true,
        ) { onSettings(settings.copy(liveElevationEnabled = !settings.liveElevationEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.DISTANCE,
            R.string.map_layer_quick_distance,
            R.string.map_tools_maps_live_distance,
            Icons.Filled.Route,
            checked = settings.liveDistanceEnabled,
            enabled = true,
        ) { onSettings(settings.copy(liveDistanceEnabled = !settings.liveDistanceEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.LIVE_ROUTING,
            R.string.map_layer_live_routing,
            R.string.map_layer_live_routing,
            Icons.Filled.Directions,
            checked = settings.liveRoutingEnabled,
            enabled = true,
        ) { onSettings(settings.copy(liveRoutingEnabled = !settings.liveRoutingEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.MEASURE,
            R.string.map_layer_quick_measure,
            R.string.map_tools_maps_distance_measurement,
            Icons.Filled.Straighten,
            checked = settings.distanceMeasurementEnabled,
            enabled = true,
        ) { onSettings(settings.copy(distanceMeasurementEnabled = !settings.distanceMeasurementEnabled)) },
    ).plus(layerMapFeatureSpecs(state, onTerrainPreview, onSettings))
        .plus(layerMagnifierSpec(settings, onSettings))
        .associateBy { it.shortcut }
}

private fun layerMagnifierSpec(
    settings: PhoneMapSettings,
    onSettings: (PhoneMapSettings) -> Unit,
) = LayerShortcutSpec(
    PhoneLayerShortcut.MAGNIFIER,
    R.string.map_layer_quick_magnifier,
    R.string.map_layer_quick_magnifier,
    Icons.Filled.ZoomIn,
    checked = settings.magnifierEnabled,
    enabled = true,
    note = R.string.map_layer_magnifier_note,
) { onSettings(settings.copy(magnifierEnabled = !settings.magnifierEnabled)) }

/** Shortcuts that depend on the selected maps: offline-only rendering and 3D terrain. */
@Composable
private fun layerMapFeatureSpecs(
    state: MapToolsLayerState,
    onTerrainPreview: (() -> Unit)?,
    onSettings: (PhoneMapSettings) -> Unit,
): List<LayerShortcutSpec> {
    val settings = state.mapSettings
    val offlineBase = state.base is PhoneMapSource.Offline
    val baseMbtiles = (state.base as? PhoneMapSource.Offline)?.map?.takeIf { it.isMbtiles }
    val baseMbtilesKind = rememberPhoneMbtilesKind(baseMbtiles)
    // Elevation of other areas draws nothing here. Until the files are read, any elevation keeps the tile usable.
    val mapHasElevation = rememberMapHasElevation(baseMbtiles, state.terrainDataVersion) ?: state.hasElevationData
    val contoursBlock = contoursUnavailableReason(state.base, baseMbtilesKind, mapHasElevation)
    val terrainBlock = terrain3dUnavailableReason(baseMbtilesKind)
    return listOf(
        // Night only applies to the offline renderer.
        LayerShortcutSpec(
            PhoneLayerShortcut.NIGHT,
            R.string.map_layer_quick_night,
            R.string.map_tools_maps_night_mode,
            Icons.Filled.DarkMode,
            checked = offlineBase && settings.nightModeEnabled,
            enabled = offlineBase,
            reason = R.string.map_layer_night_unavailable,
        ) { onSettings(settings.copy(nightModeEnabled = !settings.nightModeEnabled)) },
        // Contours and hill shading are drawn from elevation data on MBTiles maps, which have none of their own.
        LayerShortcutSpec(
            PhoneLayerShortcut.CONTOURS,
            R.string.map_layer_quick_contours,
            R.string.map_layer_contours_title,
            Icons.Filled.Waves,
            checked = contoursBlock == null && settings.contoursEnabled,
            enabled = contoursBlock == null,
            reason = contoursBlock,
        ) { onSettings(settings.copy(contoursEnabled = !settings.contoursEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.TERRAIN_3D,
            R.string.map_layer_quick_terrain,
            R.string.terrain_preview_open,
            phoneTerrain3dIcon,
            checked = state.terrain3dEnabled,
            enabled = onTerrainPreview != null && (terrainBlock == null || state.terrain3dEnabled),
            reason = terrainBlock,
        ) { onTerrainPreview?.invoke() },
        layerHillshadeSpec(state, onSettings),
        layerSlopeSpec(state, rememberValidatedInternet(), onSettings),
    )
}

/** Map display shortcuts: tap toggles, long-press opens edit mode to reorder, hide or show them. */
@Composable
internal fun LayerShortcuts(
    state: MapToolsLayerState,
    edit: LayerTileEditMode,
    onTerrainPreview: (() -> Unit)? = null,
    onSettings: (PhoneMapSettings) -> Unit,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
) {
    var explained by rememberSaveable { mutableStateOf<PhoneLayerShortcut?>(null) }
    LayerReasonTimeout(explained) { explained = null }
    val specs = layerShortcutSpecs(state, onTerrainPreview, onSettings)
    val preferences = state.layerPreferences
    val hiding = rememberLayerTileHiding<PhoneLayerShortcut>()
    val saveOrder = { order: List<PhoneLayerShortcut> ->
        hiding.orderChanged(preferences.visibleShortcuts, order)
        onPreferencesChanged(preferences.copy(visibleShortcuts = order))
    }
    val hiddenMessage: @Composable () -> Unit = {
        hiding.last?.let { hidden ->
            specs[hidden.key]?.let { spec ->
                LayerTileHiddenMessage(spec.label, spec.checked) { saveOrder(hidden.before) }
            }
        }
    }
    if (edit.active) {
        LayerShortcutEditor(preferences, specs, saveOrder) { edit.onChange(false) }
        hiddenMessage()
        return
    }
    val visible =
        shownLayerTiles(preferences.visibleShortcuts, preferences.hiddenShortcuts) { specs[it]?.checked == true }
            .mapNotNull(specs::get)
    if (visible.isEmpty()) {
        TextButton(onClick = { edit.onChange(true) }, modifier = Modifier.testTag("layer-shortcuts-edit")) {
            Text(stringResource(R.string.map_layer_shortcuts_add))
        }
        hiddenMessage()
        return
    }
    LayerTileGrid(visible) { spec, modifier ->
        LayerShortcutTile(
            spec = spec,
            modifier = modifier,
            onClick = {
                val greyed = !spec.enabled && spec.reason != null
                explained = layerExplainedAfterTap(explained, spec.shortcut, greyed, turnsOn = !spec.checked)
                if (spec.enabled) spec.onClick()
            },
            onLongClick = { edit.onChange(true) },
        )
    }
    LayerShortcutMessage(layerShortcutMessage(visible, explained))
    hiddenMessage()
}

/** Tiles in rows of [LAYER_SHORTCUT_COLUMNS], as the shortcuts show and as the tile editor lays out either row. */
@Composable
internal fun <T> LayerTileGrid(
    items: List<T>,
    /** A tile dragged over the others: its row is drawn above the other rows. */
    held: T? = null,
    tile: @Composable (T, Modifier) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(layerShortcutSpacing)) {
        items.chunked(LAYER_SHORTCUT_COLUMNS).forEach { row ->
            val raised = held != null && row.any { it == held }
            Row(
                Modifier.fillMaxWidth().zIndex(if (raised) 1f else 0f),
                horizontalArrangement = Arrangement.spacedBy(layerShortcutSpacing),
            ) {
                row.forEach { item -> tile(item, Modifier.weight(1f)) }
                repeat(LAYER_SHORTCUT_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

internal data class LayerTileState(
    val active: Boolean,
    val dimmed: Boolean,
    /** A dashed outline, for a hidden tile in the editor. */
    val dashed: Boolean = false,
)

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun LayerShortcutTile(
    spec: LayerShortcutSpec,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    mark: LayerTileEditMark? = null,
) {
    val description = stringResource(spec.description)
    val reason = spec.reason?.takeIf { !spec.enabled }?.let { stringResource(it) }
    val editLabel = stringResource(R.string.map_layer_shortcuts_edit)
    val hiddenLabel = stringResource(R.string.map_layer_shortcuts_hidden)
    LayerTile(
        icon = spec.icon,
        label = stringResource(spec.label),
        state =
            LayerTileState(
                active = spec.checked && mark == null,
                dimmed = !spec.enabled && mark == null,
                dashed = mark == LayerTileEditMark.ADD,
            ),
        modifier =
            modifier
                .testTag("layer-shortcut-${spec.shortcut.name}")
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { editLabel },
                ).semantics {
                    contentDescription = description
                    if (mark == LayerTileEditMark.ADD) stateDescription = hiddenLabel
                    if (mark == null) {
                        // Same semantics as the former filter chips: a checkbox that reports selection.
                        role = Role.Checkbox
                        selected = spec.checked
                        if (!spec.enabled) disabled()
                        reason?.let { stateDescription = it }
                    }
                },
    ) {
        if (mark != null) LayerTileBadge(mark)
    }
}

internal fun comparisonLayerOptions(
    base: PhoneMapSource,
    baseOnlineSource: PhoneOnlineMapSource,
    offlineMaps: List<PhoneOfflineMap>,
    onlineSources: List<PhoneOnlineMapSource>,
): List<PhoneMapComparisonLayer> =
    onlineSources
        .filterNot { base == PhoneMapSource.Online && it == baseOnlineSource }
        .map(PhoneMapComparisonLayer::Online) + offlineMaps.map(PhoneMapComparisonLayer::Offline)

@Composable
internal fun comparisonLayerLabel(layer: PhoneMapComparisonLayer): String =
    when (layer) {
        is PhoneMapComparisonLayer.Online -> PhoneMapRendererCatalog.onlineSourceLabel(layer.source)
        is PhoneMapComparisonLayer.Offline -> phoneOfflineMapFriendlyName(layer.map.displayName)
    }

/** Null for No map, which is a base-only choice and never a comparison layer or a recent map. */
internal fun PhoneMapSource.asComparisonLayer(onlineSource: PhoneOnlineMapSource): PhoneMapComparisonLayer? =
    when (this) {
        PhoneMapSource.Online -> PhoneMapComparisonLayer.Online(onlineSource)
        is PhoneMapSource.Offline -> PhoneMapComparisonLayer.Offline(map)
        PhoneMapSource.NoMap -> null
    }

internal fun PhoneOfflineThemeConfig.summary(text: (Int) -> String): String {
    val theme = PhoneOfflineThemeCatalog.themeFor(themeId)
    return "${theme.label} · ${theme.styleLabel(styleId, text).orEmpty()}"
}

internal fun PhoneOfflineTheme.styleLabel(
    styleId: String,
    text: (Int) -> String,
): String? = styles.firstOrNull { it.id == styleId }?.localizedLabel(text)
