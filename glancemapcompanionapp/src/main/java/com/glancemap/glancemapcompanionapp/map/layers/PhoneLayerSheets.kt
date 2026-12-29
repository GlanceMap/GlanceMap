package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.clipSheetContentAboveNavigationBar
import com.glancemap.glancemapcompanionapp.layout.halfHeightSheetScroll
import com.glancemap.glancemapcompanionapp.layout.phoneChoiceColors
import com.glancemap.glancemapcompanionapp.map.offline.PhoneCustomThemeControls
import com.glancemap.glancemapcompanionapp.map.offline.PhoneCustomThemes
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeOverlayControls
import com.glancemap.glancemapcompanionapp.map.offline.localizedLabel
import com.glancemap.glancemapcompanionapp.map.online.PhoneOnlineMapPreview
import com.glancemap.glancemapcompanionapp.map.tools.MapToolSearchField
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.icon

/** The No map button of the base picker: [selected] while No map is the base map. */
internal data class LayerNoMapOption(
    val selected: Boolean,
    val onSelect: () -> Unit,
)

/**
 * What sits above the tabs: the search and, at the end of its row, the No map button, only in the base picker
 * (null in the Compare picker, which never offers it). [searchHint] names the side, since the sheet has no title.
 */
internal data class LayerMapPickerHeader(
    val searchHint: String,
    val noMap: LayerNoMapOption? = null,
)

/**
 * Every map that can fill one side, split into Offline and Online tabs so the two never mix. The search
 * sits above the tabs and looks in both: while it holds text, the tabs give way to an Offline and an
 * Online group of matches. No map, when offered, sits at the end of the search row, one tap from either tab.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun LayerMapPickerSheet(
    choices: List<LayerMapChoice>,
    selected: PhoneMapComparisonLayer?,
    header: LayerMapPickerHeader,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
    onDismiss: () -> Unit,
) {
    val (offline, online) = choices.partition { it.layer is PhoneMapComparisonLayer.Offline }
    var tab by rememberSaveable { mutableStateOf(layerPickerInitialTab(selected, offline.size)) }
    var query by rememberSaveable { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    // Opens half height, where the whole list scrolls; dragging the handle up opens it fully. The content always
    // fills the sheet, so a short Offline list no longer opens a shorter sheet that grows on the Online tab.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .clipSheetContentAboveNavigationBar()
                .halfHeightSheetScroll(sheetState, rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("layer-map-picker"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (choices.isNotEmpty()) {
                    MapToolSearchField(query, header.searchHint, "layer-picker-search", Modifier.weight(1f)) {
                        query = it
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }
                header.noMap?.let { LayerNoMapButton(it) }
            }
            if (query.isBlank()) {
                LayerPickerTabs(tab, offline.size, online.size) { tab = it }
                val tabChoices = if (tab == LayerPickerTab.OFFLINE) offline else online
                val emptyMessage =
                    if (tabChoices.isEmpty() && tab == LayerPickerTab.OFFLINE) {
                        R.string.map_layer_picker_no_offline
                    } else {
                        R.string.map_layer_picker_no_match
                    }
                LayerPickerList(tabChoices, selected, emptyMessage, onSelect)
            } else {
                LayerPickerSearchResults(offline.matchingLayerSearch(query), online.matchingLayerSearch(query)) {
                    LayerPickerList(it, selected, R.string.map_layer_picker_no_match, onSelect)
                }
            }
        }
    }
}

/** Search matches from both tabs, offline first, each under a small group header. */
@Composable
private fun LayerPickerSearchResults(
    offline: List<LayerMapChoice>,
    online: List<LayerMapChoice>,
    list: @Composable (List<LayerMapChoice>) -> Unit,
) {
    if (offline.isEmpty() && online.isEmpty()) {
        list(emptyList())
        return
    }
    Column {
        if (offline.isNotEmpty()) {
            LayerPickerGroupHeader(LayerPickerTab.OFFLINE)
            list(offline)
        }
        if (online.isNotEmpty()) {
            LayerPickerGroupHeader(LayerPickerTab.ONLINE)
            list(online)
        }
    }
}

@Composable
private fun LayerPickerGroupHeader(group: LayerPickerTab) {
    val offline = group == LayerPickerTab.OFFLINE
    Row(
        modifier =
            Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { heading() }
                .testTag("layer-picker-group-${group.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            if (offline) Icons.Filled.OfflinePin else Icons.Filled.Cloud,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(
                if (offline) R.string.map_layer_picker_group_offline else R.string.map_layer_picker_group_online,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun LayerPickerTabs(
    tab: LayerPickerTab,
    offlineCount: Int,
    onlineCount: Int,
    onTab: (LayerPickerTab) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        LayerPickerTab.entries.forEachIndexed { index, option ->
            val offline = option == LayerPickerTab.OFFLINE
            SegmentedButton(
                selected = tab == option,
                onClick = { onTab(option) },
                shape = SegmentedButtonDefaults.itemShape(index, LayerPickerTab.entries.size),
                colors = phoneChoiceColors(),
                icon = {
                    Icon(
                        if (offline) Icons.Filled.OfflinePin else Icons.Filled.Cloud,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier.testTag("layer-picker-tab-${option.name.lowercase()}"),
            ) {
                Text(
                    stringResource(
                        if (offline) R.string.map_layer_picker_tab_offline else R.string.map_layer_picker_tab_online,
                        if (offline) offlineCount else onlineCount,
                    ),
                )
            }
        }
    }
}

@Composable
private fun LayerPickerList(
    choices: List<LayerMapChoice>,
    selected: PhoneMapComparisonLayer?,
    @StringRes emptyMessage: Int,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
) {
    if (choices.isEmpty()) {
        Text(
            stringResource(emptyMessage),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp).testTag("layer-picker-empty"),
        )
        return
    }
    Column {
        choices.forEach { choice ->
            val isSelected = choice.layer == selected
            ListItem(
                headlineContent = { Text(choice.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent =
                    choice.detail.takeIf(String::isNotEmpty)?.let { detail -> { Text(detail, maxLines = 1) } },
                leadingContent = {
                    when (val layer = choice.layer) {
                        is PhoneMapComparisonLayer.Offline -> Icon(Icons.Filled.Map, contentDescription = null)
                        is PhoneMapComparisonLayer.Online -> PhoneOnlineMapPreview(layer.source, size = 40.dp)
                    }
                },
                trailingContent = {
                    if (isSelected) {
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.map_layer_selected))
                    }
                },
                // See-through rows take the sheet's own shade; the default is the page's.
                colors =
                    ListItemDefaults.colors(
                        containerColor =
                            if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    ),
                modifier =
                    Modifier
                        .testTag("layer-picker-${choice.layer.recentMapKey()}")
                        .clickable { onSelect(choice.layer) },
            )
        }
    }
}

/** No map: a small black square labelled under it, at the end of the search row; outlined in the accent when chosen. */
@Composable
private fun LayerNoMapButton(option: LayerNoMapOption) {
    val label = stringResource(R.string.map_layer_no_map)
    Column(
        modifier =
            Modifier
                .padding(end = 16.dp)
                .clip(RoundedCornerShape(8.dp))
                .selectable(selected = option.selected, role = Role.Button, onClick = option.onSelect)
                .clearAndSetSemantics { contentDescription = label }
                .padding(2.dp)
                .testTag("layer-picker-no-map"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        LayerNoMapIcon(48.dp, selected = option.selected)
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color =
                if (option.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** The No map icon: a black square, outlined so it shows on a dark theme too, in the accent when [selected]. */
@Composable
internal fun LayerNoMapIcon(
    size: Dp,
    selected: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) colors.primary else colors.outlineVariant,
                RoundedCornerShape(6.dp),
            ),
    )
}

/** What the theme sheet changes: this map's theme, closing, and the installed custom themes. */
internal data class LayerThemeSheetActions(
    val onChange: (PhoneOfflineThemeConfig) -> Unit,
    val onDismiss: () -> Unit,
    /** A custom theme package was imported or deleted. */
    val onCatalogChanged: () -> Unit,
)

/**
 * Theme and style as chips; overlay details stay folded for advanced use. Custom themes come last: a Mapsforge
 * theme ZIP is imported here and applied to this map at once, and an imported package can be deleted.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun LayerThemeSheet(
    mapName: String,
    config: PhoneOfflineThemeConfig,
    side: String,
    actions: LayerThemeSheetActions,
) {
    val onChange = actions.onChange
    var overlaysExpanded by rememberSaveable { mutableStateOf(false) }
    // Opens half height, like the map picker; the user drags the handle up for the rest.
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clipSheetContentAboveNavigationBar()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                .testTag("layer-$side-theme-sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(mapName, style = MaterialTheme.typography.titleMedium)
            LayerThemeChips(config, side, onChange)
            TextButton(
                onClick = { overlaysExpanded = !overlaysExpanded },
                modifier = Modifier.fillMaxWidth().testTag("layer-$side-overlays-toggle"),
            ) {
                Text(stringResource(R.string.map_layer_advanced_overlays), Modifier.weight(1f))
                Icon(
                    if (overlaysExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    contentDescription = null,
                )
            }
            if (overlaysExpanded) PhoneOfflineThemeOverlayControls(config, side, onChange)
            PhoneCustomThemeControls(
                onImported = { themeId -> onChange(PhoneOfflineThemeCatalog.resolve(themeId, null)) },
                onChanged = actions.onCatalogChanged,
            )
        }
    }
}

/** The theme chips, then the chosen theme's styles when it has more than one. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun LayerThemeChips(
    config: PhoneOfflineThemeConfig,
    side: String,
    onChange: (PhoneOfflineThemeConfig) -> Unit,
) {
    val text = LocalResources.current
    // An import or a delete changes the catalog without changing this map's choice.
    val catalogRevision by PhoneCustomThemes.changes.collectAsStateWithLifecycle()
    val themes = remember(catalogRevision) { PhoneOfflineThemeCatalog.themes }
    val theme = PhoneOfflineThemeCatalog.themeFor(config.themeId)
    Text(stringResource(R.string.map_theme_selector_theme_label), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        themes.forEach { option ->
            FilterChip(
                selected = option.id == theme.id,
                onClick = { onChange(PhoneOfflineThemeCatalog.resolve(option.id, null)) },
                label = { Text(option.label) },
                modifier = Modifier.testTag("layer-$side-theme-${option.id}"),
            )
        }
    }
    if (theme.styles.size > 1) {
        Text(
            stringResource(R.string.map_theme_selector_style_label),
            style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            theme.styles.forEach { style ->
                FilterChip(
                    selected = style.id == config.styleId,
                    onClick = { onChange(PhoneOfflineThemeCatalog.resolve(theme.id, style.id)) },
                    label = { Text(style.localizedLabel(text::getString)) },
                    modifier = Modifier.testTag("layer-$side-style-${style.id}"),
                )
            }
        }
    }
}
