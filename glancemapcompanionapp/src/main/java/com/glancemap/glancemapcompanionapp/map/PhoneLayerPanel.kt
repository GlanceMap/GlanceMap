package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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

private const val LAYER_QUICK_MAP_LIMIT = 6

/**
 * Layers panel: map display shortcuts first, then a fast map-switch row. Compare mode adds a
 * second row for the comparison map; the A/B blend slider lives on the map itself.
 */
@Composable
internal fun mapToolsLayerPanel(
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
        layerShortcuts(
            state = state,
            onTerrainPreview = actions.onOpenTerrainPreview,
            onSettings = actions.onMapSettingsChanged,
            onPreferencesChanged = actions.onLayerPreferencesChanged,
        )
        if (state.comparison.layer == null) {
            layerMapRow(
                state,
                LayerMapRole.BASE,
                stringResource(R.string.map_layer_maps),
                rowCallbacks(LayerMapRole.BASE),
            )
            layerCompareStartButton {
                val default = layerDefaultComparison(state)
                if (default == null) pickerRole = LayerMapRole.COMPARISON else selectComparison(default)
            }
        } else {
            layerCompareSection(state, actions, ::rowCallbacks)
        }
    }
    pickerRole?.let { role ->
        layerPickerSheetFor(state, role, rowCallbacks(role).onSelect) { pickerRole = null }
    }
    themeRole?.let { role ->
        layerThemeSheetFor(state, role, actions) { themeRole = null }
    }
}

/** What a map chip row does: select a map, open the full picker, or open the theme sheet. */
private data class LayerMapRowCallbacks(
    val onSelect: (PhoneMapComparisonLayer) -> Unit,
    val onOpenPicker: () -> Unit,
    val onOpenTheme: () -> Unit,
)

@Composable
private fun layerCompareStartButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("layer-compare-start")) {
        Icon(Icons.Filled.Compare, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.map_layer_compare_start), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun layerPickerSheetFor(
    state: MapToolsLayerState,
    role: LayerMapRole,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
    onClose: () -> Unit,
) {
    layerMapPickerSheet(
        choices = layerMapChoices(state, role, limit = Int.MAX_VALUE),
        selected = layerSelected(state, role),
        title =
            stringResource(
                if (role == LayerMapRole.BASE) R.string.map_layer_base_source else R.string.map_layer_comparison,
            ),
        onSelect = { layer ->
            onClose()
            onSelect(layer)
        },
        onDismiss = onClose,
    )
}

@Composable
private fun layerThemeSheetFor(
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
    layerThemeSheet(
        mapName = selected.map.displayName,
        config = if (role == LayerMapRole.BASE) state.baseThemeConfig else state.comparisonThemeConfig,
        side = role.tag,
        onChange = if (role == LayerMapRole.BASE) actions.onBaseThemeChanged else actions.onComparisonThemeChanged,
        onDismiss = onClose,
    )
}

@Composable
private fun layerCompareSection(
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
        layerMapRow(
            state,
            LayerMapRole.BASE,
            stringResource(R.string.map_layer_compare_a),
            rowCallbacks(LayerMapRole.BASE),
        )
        layerMapRow(
            state,
            LayerMapRole.COMPARISON,
            stringResource(R.string.map_layer_compare_b),
            rowCallbacks(LayerMapRole.COMPARISON),
        )
        Text(
            stringResource(R.string.map_layer_compare_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun layerMapRow(
    state: MapToolsLayerState,
    role: LayerMapRole,
    title: String,
    callbacks: LayerMapRowCallbacks,
) {
    val selected = layerSelected(state, role)
    val choices = layerMapChoices(state, role, LAYER_QUICK_MAP_LIMIT)
    // Offline maps first, then online, each under its own small label.
    val (offline, online) = choices.partition { it.layer is PhoneMapComparisonLayer.Offline }
    val listState = rememberLazyListState()
    val selectedKey = selected?.recentMapKey()
    // The row reorders by recent use, so bring the selection back into view whenever it changes.
    LaunchedEffect(selectedKey, choices.map { it.layer.recentMapKey() }) {
        val chipIndex = layerMapRowItemIndex(offline, online, selectedKey)
        if (chipIndex >= 0) listState.animateScrollToItem((chipIndex - 1).coerceAtLeast(0))
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(32.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (selected is PhoneMapComparisonLayer.Offline) {
                TextButton(
                    onClick = callbacks.onOpenTheme,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.testTag("layer-${role.tag}-theme-link"),
                ) {
                    Icon(Icons.Filled.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(
                        layerThemeSummary(state, role),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
            }
        }
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.testTag("layer-${role.tag}-maps"),
        ) {
            listOf(
                Triple(LAYER_GROUP_OFFLINE, offline, R.string.map_layer_group_offline),
                Triple(LAYER_GROUP_ONLINE, online, R.string.map_layer_group_online),
            ).filter { it.second.isNotEmpty() }.forEach { (group, groupChoices, label) ->
                item(key = group) { layerMapGroupLabel(group, stringResource(label)) }
                layerMapChipItems(groupChoices, selected, role, callbacks)
            }
            item(key = "all") {
                layerAllMapsChip(tag = "layer-${role.tag}-all-maps", onClick = callbacks.onOpenPicker)
            }
        }
    }
}

private fun LazyListScope.layerMapChipItems(
    choices: List<LayerMapChoice>,
    selected: PhoneMapComparisonLayer?,
    role: LayerMapRole,
    callbacks: LayerMapRowCallbacks,
) {
    items(choices, key = { it.layer.recentMapKey() + it.label }) { choice ->
        layerMapChip(
            choice = choice,
            selected = choice.layer == selected,
            tag = "layer-${role.tag}-map-${choice.layer.recentMapKey()}",
            onClick = { if (choice.layer != selected) callbacks.onSelect(choice.layer) },
            onLongClick =
                if (choice.layer is PhoneMapComparisonLayer.Offline) {
                    {
                        if (choice.layer != selected) callbacks.onSelect(choice.layer)
                        callbacks.onOpenTheme()
                    }
                } else {
                    null
                },
        )
    }
}

@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun layerMapChip(
    choice: LayerMapChoice,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val themeLabel = stringResource(R.string.map_layer_theme_open)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) colors.secondaryContainer else colors.surface,
        border =
            BorderStroke(
                if (selected) 2.dp else 1.dp,
                if (selected) colors.primary else colors.outlineVariant,
            ),
        modifier =
            Modifier
                .width(104.dp)
                .testTag(tag)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                    onLongClickLabel = onLongClick?.let { themeLabel },
                ),
    ) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (choice.layer is PhoneMapComparisonLayer.Offline) {
                        Icons.Filled.DownloadForOffline
                    } else {
                        Icons.Filled.Cloud
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.weight(1f))
                if (selected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = stringResource(R.string.map_layer_selected),
                        tint = colors.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                choice.label,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                choice.detail,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun layerAllMapsChip(
    tag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.width(80.dp).testTag(tag),
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.map_layer_all_maps), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Text(" ", style = MaterialTheme.typography.labelSmall)
        }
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
                layer == base &&
                state.baseThemeConfig == state.comparisonThemeConfig
        if (sameMapSameTheme) {
            val alternative = PhoneOfflineThemeCatalog.themes.first { it.id != state.baseThemeConfig.themeId }
            actions.onComparisonThemeChanged(PhoneOfflineThemeCatalog.resolve(alternative.id, null))
        }
        actions.onLayerChanged(layer)
    }
}
