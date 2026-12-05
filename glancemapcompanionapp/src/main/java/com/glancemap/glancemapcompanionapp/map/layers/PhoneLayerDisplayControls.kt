@file:Suppress("TooManyFunctions") // Splitting or renaming this file is a separate refactor.

package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapHas3dBuildings
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapSupportsTilt
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineTheme
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.localizedLabel
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.phoneTerrain3dIcon
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.icon

private const val LAYER_SHORTCUT_COLUMNS = 4
private val layerShortcutSpacing = 6.dp

/** What one shortcut looks like and does for the current map; [shown] is false when it cannot apply at all. */
private data class LayerShortcutSpec(
    val shortcut: PhoneLayerShortcut,
    @param:StringRes val label: Int,
    @param:StringRes val description: Int,
    val icon: ImageVector,
    val checked: Boolean,
    val enabled: Boolean,
    val shown: Boolean,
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
            shown = true,
        ) { onSettings(settings.copy(liveElevationEnabled = !settings.liveElevationEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.DISTANCE,
            R.string.map_layer_quick_distance,
            R.string.map_tools_maps_live_distance,
            Icons.Filled.Route,
            checked = settings.liveDistanceEnabled,
            enabled = true,
            shown = true,
        ) { onSettings(settings.copy(liveDistanceEnabled = !settings.liveDistanceEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.LIVE_ROUTING,
            R.string.map_layer_live_routing,
            R.string.map_layer_live_routing,
            Icons.Filled.Directions,
            checked = settings.liveRoutingEnabled,
            enabled = true,
            shown = true,
        ) { onSettings(settings.copy(liveRoutingEnabled = !settings.liveRoutingEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.MEASURE,
            R.string.map_layer_quick_measure,
            R.string.map_tools_maps_distance_measurement,
            Icons.Filled.Straighten,
            checked = settings.distanceMeasurementEnabled,
            enabled = true,
            // Two fingers tilt the 3D view, so it has no measuring.
            shown = !state.terrain3dEnabled,
        ) { onSettings(settings.copy(distanceMeasurementEnabled = !settings.distanceMeasurementEnabled)) },
    ).plus(layerMapFeatureSpecs(state, onTerrainPreview, onSettings))
        .associateBy { it.shortcut }
}

/** Shortcuts that depend on the selected maps: offline-only rendering, 3D buildings and terrain. */
@Composable
private fun layerMapFeatureSpecs(
    state: MapToolsLayerState,
    onTerrainPreview: (() -> Unit)?,
    onSettings: (PhoneMapSettings) -> Unit,
): List<LayerShortcutSpec> {
    val settings = state.mapSettings
    val offlineBase = state.base is PhoneMapSource.Offline
    val tiltAvailable = phoneMapSupportsTilt(state.base, state.baseOnlineSource, state.comparison.layer)
    val buildingsShown = phoneMapHas3dBuildings(state.base, state.baseOnlineSource, state.comparison.layer)
    val slopeAvailable = state.hasElevationData
    return listOf(
        // Night and slope only apply to the offline renderer, as before.
        LayerShortcutSpec(
            PhoneLayerShortcut.NIGHT,
            R.string.map_layer_quick_night,
            R.string.map_tools_maps_night_mode,
            Icons.Filled.DarkMode,
            checked = settings.nightModeEnabled,
            enabled = true,
            shown = offlineBase,
        ) { onSettings(settings.copy(nightModeEnabled = !settings.nightModeEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.SLOPE,
            R.string.map_layer_quick_slope,
            R.string.map_layer_slope_title,
            Icons.Filled.Landscape,
            checked = slopeAvailable && settings.reliefOverlayEnabled,
            enabled = slopeAvailable,
            shown = offlineBase,
        ) { onSettings(settings.copy(reliefOverlayEnabled = !settings.reliefOverlayEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.TILT,
            R.string.map_layer_quick_tilt,
            R.string.map_tools_maps_tilted_view,
            Icons.Filled.LocationCity,
            checked = tiltAvailable && settings.tiltedViewEnabled,
            enabled = tiltAvailable,
            // Only OpenFreeMap draws buildings in 3D; elsewhere tilting adds nothing.
            shown = buildingsShown,
        ) { onSettings(settings.copy(tiltedViewEnabled = !settings.tiltedViewEnabled)) },
        LayerShortcutSpec(
            PhoneLayerShortcut.TERRAIN_3D,
            R.string.map_layer_quick_terrain,
            R.string.terrain_preview_open,
            phoneTerrain3dIcon,
            checked = state.terrain3dEnabled,
            enabled = onTerrainPreview != null,
            shown = true,
        ) { onTerrainPreview?.invoke() },
    )
}

/** Map display shortcuts: tap toggles, long-press opens edit mode to reorder, hide or show them. */
@Composable
internal fun LayerShortcuts(
    state: MapToolsLayerState,
    onTerrainPreview: (() -> Unit)? = null,
    onSettings: (PhoneMapSettings) -> Unit,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    val specs = layerShortcutSpecs(state, onTerrainPreview, onSettings)
    val preferences = state.layerPreferences
    if (editing) {
        layerShortcutEditor(preferences, specs, onPreferencesChanged) { editing = false }
        return
    }
    val visible = preferences.visibleShortcuts.mapNotNull(specs::get).filter { it.shown }
    if (visible.isEmpty()) {
        TextButton(onClick = { editing = true }, modifier = Modifier.testTag("layer-shortcuts-edit")) {
            Text(stringResource(R.string.map_layer_shortcuts_add))
        }
        return
    }
    LayerShortcutGrid(visible) { spec, modifier ->
        LayerShortcutTile(
            spec = spec,
            modifier = modifier,
            onClick = { if (spec.enabled) spec.onClick() },
            onLongClick = { editing = true },
        )
    }
}

@Composable
private fun LayerShortcutGrid(
    specs: List<LayerShortcutSpec>,
    tile: @Composable (LayerShortcutSpec, Modifier) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(layerShortcutSpacing)) {
        specs.chunked(LAYER_SHORTCUT_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(layerShortcutSpacing)) {
                row.forEach { spec -> tile(spec, Modifier.weight(1f)) }
                repeat(LAYER_SHORTCUT_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun LayerShortcutTile(
    spec: LayerShortcutSpec,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    badge: ImageVector? = null,
) {
    val description = stringResource(spec.description)
    val editLabel = stringResource(R.string.map_layer_shortcuts_edit)
    val colors = MaterialTheme.colorScheme
    val active = spec.checked && badge == null
    val contentColor =
        when {
            !spec.enabled && badge == null -> colors.onSurface.copy(alpha = 0.38f)
            active -> colors.onSecondaryContainer
            else -> colors.onSurfaceVariant
        }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) colors.secondaryContainer else colors.surface,
        contentColor = contentColor,
        border = BorderStroke(1.dp, if (active) colors.secondary else colors.outlineVariant),
        modifier =
            modifier
                .testTag("layer-shortcut-${spec.shortcut.name}")
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { editLabel },
                ).semantics {
                    contentDescription = description
                    if (badge == null) {
                        // Same semantics as the former filter chips: a checkbox that reports selection.
                        role = Role.Checkbox
                        selected = spec.checked
                        if (!spec.enabled) disabled()
                    }
                },
    ) {
        Box {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(spec.icon, contentDescription = null, modifier = Modifier.size(22.dp))
                Text(
                    stringResource(spec.label),
                    style = MaterialTheme.typography.labelSmall,
                    // Keeps the longest labels whole in the four-column grid.
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 11.sp, stepSize = 0.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            if (badge != null) {
                Icon(
                    badge,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp),
                )
            }
        }
    }
}

@Composable
@Suppress("LongMethod") // Drag state, both grids and persistence stay in one edit surface.
private fun layerShortcutEditor(
    preferences: PhoneLayerPreferencesState,
    specs: Map<PhoneLayerShortcut, LayerShortcutSpec>,
    onPreferencesChanged: (PhoneLayerPreferencesState) -> Unit,
    onDone: () -> Unit,
) {
    val visible = preferences.visibleShortcuts.mapNotNull(specs::get)
    val hidden = preferences.hiddenShortcuts.mapNotNull(specs::get)
    var dragged by remember { mutableStateOf<PhoneLayerShortcut?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var cellWidthPx by remember { mutableIntStateOf(0) }
    var cellHeightPx by remember { mutableIntStateOf(0) }
    val spacingPx = with(LocalDensity.current) { layerShortcutSpacing.roundToPx() }
    val haptics = LocalHapticFeedback.current
    val finishDrag = {
        val order = preferences.visibleShortcuts
        val from = order.indexOf(dragged)
        val to =
            PhoneLayerShortcutGrid(cellWidthPx, cellHeightPx, LAYER_SHORTCUT_COLUMNS, order.size)
                .dropIndex(from, dragOffset.x, dragOffset.y)
        if (from >= 0 && to != from) {
            onPreferencesChanged(preferences.copy(visibleShortcuts = order.movedShortcut(from, to)))
        }
        dragged = null
        dragOffset = Offset.Zero
    }
    // Tile gestures outlive recompositions; the drop must see the current order.
    val latestFinishDrag by rememberUpdatedState(finishDrag)
    Column(Modifier.testTag("layer-shortcuts-editor"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.map_layer_shortcuts_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone, modifier = Modifier.testTag("layer-shortcuts-done")) {
                Text(stringResource(R.string.map_layer_shortcuts_done))
            }
        }
        LayerShortcutGrid(visible) { spec, modifier ->
            val isDragged = spec.shortcut == dragged
            LayerShortcutTile(
                spec = spec,
                badge = Icons.Filled.RemoveCircle,
                onClick = {
                    onPreferencesChanged(
                        preferences.copy(visibleShortcuts = preferences.visibleShortcuts - spec.shortcut),
                    )
                },
                onLongClick = null,
                modifier =
                    modifier
                        .zIndex(if (isDragged) 1f else 0f)
                        .onSizeChanged {
                            cellWidthPx = it.width + spacingPx
                            cellHeightPx = it.height + spacingPx
                        }.graphicsLayer {
                            if (isDragged) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.08f
                                scaleY = 1.08f
                            }
                        }.pointerInput(spec.shortcut) {
                            detectDragGestures(
                                onDragStart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragged = spec.shortcut
                                    dragOffset = Offset.Zero
                                },
                                onDragEnd = { latestFinishDrag() },
                                onDragCancel = { latestFinishDrag() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount
                                },
                            )
                        },
            )
        }
        if (hidden.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                HorizontalDivider(Modifier.weight(1f))
                Text(
                    stringResource(R.string.map_layer_shortcuts_hidden),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                HorizontalDivider(Modifier.weight(1f))
            }
            LayerShortcutGrid(hidden) { spec, modifier ->
                LayerShortcutTile(
                    spec = spec,
                    badge = Icons.Filled.AddCircle,
                    modifier = modifier,
                    onClick = {
                        onPreferencesChanged(
                            preferences.copy(visibleShortcuts = preferences.visibleShortcuts + spec.shortcut),
                        )
                    },
                    onLongClick = null,
                )
            }
        }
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

internal fun PhoneMapSource.asComparisonLayer(onlineSource: PhoneOnlineMapSource): PhoneMapComparisonLayer =
    when (this) {
        PhoneMapSource.Online -> PhoneMapComparisonLayer.Online(onlineSource)
        is PhoneMapSource.Offline -> PhoneMapComparisonLayer.Offline(map)
    }

internal fun PhoneOfflineThemeConfig.summary(text: (Int) -> String): String {
    val theme = PhoneOfflineThemeCatalog.themeFor(themeId)
    return "${theme.label} · ${theme.styleLabel(styleId, text).orEmpty()}"
}

internal fun PhoneOfflineTheme.styleLabel(
    styleId: String,
    text: (Int) -> String,
): String? = styles.firstOrNull { it.id == styleId }?.localizedLabel(text)
