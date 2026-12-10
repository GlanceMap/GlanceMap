package com.glancemap.glancemapcompanionapp.map.layers

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.clipSheetContentAboveNavigationBar
import com.glancemap.glancemapcompanionapp.map.offline.PhoneCustomThemeControls
import com.glancemap.glancemapcompanionapp.map.offline.PhoneCustomThemes
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeOverlayControls
import com.glancemap.glancemapcompanionapp.map.offline.localizedLabel
import com.glancemap.glancemapcompanionapp.map.online.PhoneOnlineMapPreview
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.icon

/**
 * Every map that can fill one side, split into Offline and Online tabs so the two never mix. The search
 * sits above the tabs and looks in both: while it holds text, the tabs give way to an Offline and an
 * Online group of matches. [searchHint] names the side, since the sheet has no title.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun LayerMapPickerSheet(
    choices: List<LayerMapChoice>,
    selected: PhoneMapComparisonLayer?,
    searchHint: String,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
    onDismiss: () -> Unit,
) {
    val (offline, online) = choices.partition { it.layer is PhoneMapComparisonLayer.Offline }
    var tab by rememberSaveable { mutableStateOf(layerPickerInitialTab(selected, offline.size)) }
    var query by rememberSaveable { mutableStateOf("") }
    // Opens half height; the user drags the handle up to see the whole list.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clipSheetContentAboveNavigationBar()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("layer-map-picker"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (choices.isNotEmpty()) LayerPickerSearch(query, searchHint) { query = it }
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

/** A compact search pill, the height of the map search bar, with a clear button once it holds text. */
@Composable
private fun LayerPickerSearch(
    query: String,
    hint: String,
    onQuery: (String) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 40.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag("layer-picker-search")
                        .semantics { contentDescription = hint },
                decorationBox = { input ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                hint,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        input()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQuery("") },
                    modifier = Modifier.size(36.dp).testTag("layer-picker-search-clear"),
                ) {
                    Icon(Icons.Filled.Close, stringResource(R.string.common_action_clear), Modifier.size(18.dp))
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
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .semantics { heading() }
                .testTag("layer-picker-group-${group.name.lowercase()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
