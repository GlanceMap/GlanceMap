package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.online.PhoneOnlineMapPreview
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

/**
 * Layers panel: map display shortcuts first, then the chosen map. Compare mode shows map A and
 * map B; each opens a picker sheet with Offline and Online tabs. The A/B blend slider lives on the map.
 */
@Composable
internal fun MapToolsLayerPanel(
    state: MapToolsLayerState,
    actions: MapToolsLayerActions,
) {
    var pickerRole by rememberSaveable { mutableStateOf<LayerMapRole?>(null) }
    var themeRole by rememberSaveable { mutableStateOf<LayerMapRole?>(null) }
    val selectComparison = layerComparisonSelector(state, actions)

    fun rowCallbacks(role: LayerMapRole) =
        LayerMapRowCallbacks(
            onSelect = if (role == LayerMapRole.BASE) actions.onBaseMapChanged else selectComparison,
            onOpenPicker = { pickerRole = role },
            onOpenTheme = { themeRole = role },
        )
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LayerShortcuts(
            state = state,
            onTerrainPreview = actions.onOpenTerrainPreview,
            onSettings = actions.onMapSettingsChanged,
            onPreferencesChanged = actions.onLayerPreferencesChanged,
        )
        LayerOverlays(state, actions.onMapSettingsChanged, actions.onLayerPreferencesChanged)
        if (state.comparison.layer == null) {
            LayerMapSlot(
                state,
                LayerMapRole.BASE,
                stringResource(R.string.map_layer_picker_map),
                rowCallbacks(LayerMapRole.BASE),
            )
            // No map has nothing to compare against.
            if (state.base != PhoneMapSource.NoMap) {
                LayerCompareStartButton {
                    val default = layerDefaultComparison(state)
                    if (default == null) pickerRole = LayerMapRole.COMPARISON else selectComparison(default)
                }
            }
        } else {
            LayerCompareSection(state, actions, ::rowCallbacks)
        }
    }
    pickerRole?.let { role ->
        val onSelectNoMap = actions.onNoMapSelected.takeIf { layerPickerOffersNoMap(role) }
        LayerPickerSheetFor(state, role, rowCallbacks(role).onSelect, onSelectNoMap) { pickerRole = null }
    }
    themeRole?.let { role ->
        LayerThemeSheetFor(state, role, actions) { themeRole = null }
    }
}

/** What a map slot does: select a map, open the picker sheet, or open the theme sheet. */
private data class LayerMapRowCallbacks(
    val onSelect: (PhoneMapComparisonLayer) -> Unit,
    val onOpenPicker: () -> Unit,
    val onOpenTheme: () -> Unit,
)

@Composable
private fun LayerCompareStartButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("layer-compare-start")) {
        Icon(Icons.Filled.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.map_layer_compare_start), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun LayerPickerSheetFor(
    state: MapToolsLayerState,
    role: LayerMapRole,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
    /** Only the base picker offers No map. */
    onSelectNoMap: (() -> Unit)?,
    onClose: () -> Unit,
) {
    LayerMapPickerSheet(
        choices = layerMapChoices(state, role, limit = Int.MAX_VALUE).inOnlineSourceOrder(state.onlineSources),
        selected = layerSelected(state, role),
        header =
            LayerMapPickerHeader(
                searchHint =
                    stringResource(
                        if (role == LayerMapRole.BASE) {
                            R.string.map_layer_picker_search
                        } else {
                            R.string.map_layer_picker_search_compare
                        },
                    ),
                noMap =
                    onSelectNoMap?.let { select ->
                        LayerNoMapOption(selected = state.base == PhoneMapSource.NoMap) {
                            onClose()
                            select()
                        }
                    },
            ),
        onSelect = { layer ->
            onClose()
            onSelect(layer)
        },
        onDismiss = onClose,
    )
}

@Composable
private fun LayerThemeSheetFor(
    state: MapToolsLayerState,
    role: LayerMapRole,
    actions: MapToolsLayerActions,
    onClose: () -> Unit,
) {
    val selected = layerSelected(state, role) as? PhoneMapComparisonLayer.Offline
    if (selected == null) {
        SideEffect { onClose() }
        return
    }
    LayerThemeSheet(
        mapName = comparisonLayerLabel(selected),
        config = if (role == LayerMapRole.BASE) state.baseThemeConfig else state.comparisonThemeConfig,
        side = role.tag,
        actions =
            LayerThemeSheetActions(
                onChange =
                    if (role == LayerMapRole.BASE) actions.onBaseThemeChanged else actions.onComparisonThemeChanged,
                onDismiss = onClose,
                // A deleted theme package leaves each map that used it on the default theme.
                onCatalogChanged = {
                    listOf(
                        state.baseThemeConfig to actions.onBaseThemeChanged,
                        state.comparisonThemeConfig to actions.onComparisonThemeChanged,
                    ).forEach { (config, change) ->
                        if (PhoneOfflineThemeCatalog.themes.none { it.id == config.themeId }) {
                            change(PhoneOfflineThemeCatalog.resolve(config))
                        }
                    }
                },
            ),
    )
}

@Composable
private fun LayerCompareSection(
    state: MapToolsLayerState,
    actions: MapToolsLayerActions,
    rowCallbacks: (LayerMapRole) -> LayerMapRowCallbacks,
) {
    Column(Modifier.testTag("layer-compare-section"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.map_layer_compare_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = actions.onSwap, modifier = Modifier.testTag("layer-swap")) {
                Icon(Icons.Filled.SwapVert, contentDescription = stringResource(R.string.map_layer_swap))
            }
            IconButton(
                onClick = { actions.onLayerChanged(null) },
                modifier = Modifier.testTag("layer-clear-comparison"),
            ) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.map_layer_clear))
            }
        }
        LayerMapSlot(
            state,
            LayerMapRole.BASE,
            stringResource(R.string.map_layer_compare_a),
            rowCallbacks(LayerMapRole.BASE),
        )
        LayerMapSlot(
            state,
            LayerMapRole.COMPARISON,
            stringResource(R.string.map_layer_compare_b),
            rowCallbacks(LayerMapRole.COMPARISON),
        )
    }
}

/**
 * One side of the map (A or B): the chosen map's name, whether it is offline or online, and its theme.
 * Tapping it opens the picker sheet; the palette button opens the theme sheet for an offline map.
 */
@Composable
private fun LayerMapSlot(
    state: MapToolsLayerState,
    role: LayerMapRole,
    title: String,
    callbacks: LayerMapRowCallbacks,
) {
    val selected = layerSelected(state, role)
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, colors.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .weight(1f)
                            .clickable(
                                onClickLabel = stringResource(R.string.map_layer_picker_change),
                                onClick = callbacks.onOpenPicker,
                            ).padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("layer-${role.tag}-slot"),
                ) {
                    if (selected is PhoneMapComparisonLayer.Online) {
                        PhoneOnlineMapPreview(selected.source, size = 32.dp)
                    } else if (role == LayerMapRole.BASE && state.base == PhoneMapSource.NoMap) {
                        LayerNoMapIcon(32.dp)
                    } else {
                        Icon(
                            Icons.Filled.Map,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    LayerMapSlotText(state, role, selected, Modifier.weight(1f).padding(start = 12.dp))
                }
                if (selected is PhoneMapComparisonLayer.Offline && !selected.map.isMbtiles) {
                    LayerThemeButton(role, callbacks.onOpenTheme)
                }
            }
        }
    }
}

/** Second, separate action of an offline map row: a divided "Theme" button at its end. */
@Composable
private fun LayerThemeButton(
    role: LayerMapRole,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    VerticalDivider(Modifier.padding(vertical = 10.dp), color = colors.outlineVariant)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier =
            Modifier
                .fillMaxHeight()
                .width(76.dp)
                .clickable(onClickLabel = stringResource(R.string.map_layer_theme_open), onClick = onClick)
                .testTag("layer-${role.tag}-theme-link"),
    ) {
        Icon(Icons.Filled.Palette, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
        Text(
            stringResource(R.string.map_theme_selector_theme_label),
            style = MaterialTheme.typography.labelMedium,
            color = colors.primary,
        )
    }
}

/** The slot's map name, then its Offline/Online pill and, for an offline map, the theme. */
@Composable
private fun LayerMapSlotText(
    state: MapToolsLayerState,
    role: LayerMapRole,
    selected: PhoneMapComparisonLayer?,
    modifier: Modifier,
) {
    val offline = selected is PhoneMapComparisonLayer.Offline
    val noMap = role == LayerMapRole.BASE && state.base == PhoneMapSource.NoMap
    Column(modifier) {
        Text(
            selected?.let { comparisonLayerLabel(it) }
                ?: stringResource(if (noMap) R.string.map_layer_no_map else R.string.map_layer_picker_none),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selected != null) LayerMapKindTag(offline)
            val themedOffline = selected is PhoneMapComparisonLayer.Offline && !selected.map.isMbtiles
            if (themedOffline || noMap) {
                Text(
                    if (noMap) stringResource(R.string.map_layer_no_map_detail) else layerThemeSummary(state, role),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = if (noMap) 0.dp else 6.dp),
                )
            }
        }
    }
}

/** Small "Offline" / "Online" pill, so the kind of map is readable without its icon. */
@Composable
internal fun LayerMapKindTag(offline: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (offline) colors.tertiaryContainer else colors.secondaryContainer,
        contentColor = if (offline) colors.onTertiaryContainer else colors.onSecondaryContainer,
    ) {
        Text(
            stringResource(if (offline) R.string.map_layer_group_offline else R.string.map_layer_group_online),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

/** Selecting the base's own offline map as B means "same map, other theme", so B gets a distinct theme. */
@Composable
private fun layerComparisonSelector(
    state: MapToolsLayerState,
    actions: MapToolsLayerActions,
): (PhoneMapComparisonLayer) -> Unit {
    val base = state.base.asComparisonLayer(state.baseOnlineSource)
    return { layer ->
        val sameMapSameTheme =
            layer is PhoneMapComparisonLayer.Offline &&
                !layer.map.isMbtiles &&
                layer == base &&
                state.baseThemeConfig == state.comparisonThemeConfig
        if (sameMapSameTheme) {
            val alternative = PhoneOfflineThemeCatalog.themes.first { it.id != state.baseThemeConfig.themeId }
            actions.onComparisonThemeChanged(PhoneOfflineThemeCatalog.resolve(alternative.id, null))
        }
        actions.onLayerChanged(layer)
    }
}
