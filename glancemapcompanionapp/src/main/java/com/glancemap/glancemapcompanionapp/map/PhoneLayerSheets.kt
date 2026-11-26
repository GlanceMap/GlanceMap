package com.glancemap.glancemapcompanionapp.map

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Every map that can fill one side, split into Offline and Online tabs so the two never mix. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun layerMapPickerSheet(
    choices: List<LayerMapChoice>,
    selected: PhoneMapComparisonLayer?,
    title: String,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
    onDismiss: () -> Unit,
) {
    val (offline, online) = choices.partition { it.layer is PhoneMapComparisonLayer.Offline }
    var tab by rememberSaveable { mutableStateOf(layerPickerInitialTab(selected, offline.size)) }
    var query by rememberSaveable { mutableStateOf("") }
    val tabChoices = if (tab == LayerPickerTab.OFFLINE) offline else online
    // Opens half height; the user drags the handle up to see the whole list.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("layer-map-picker"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            layerPickerTabs(tab, offline.size, online.size) { picked ->
                tab = picked
                query = ""
            }
            if (tabChoices.isNotEmpty()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    placeholder = { Text(stringResource(R.string.map_layer_picker_search)) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("layer-picker-search"),
                )
            }
            val emptyMessage =
                if (tabChoices.isEmpty() && tab == LayerPickerTab.OFFLINE) {
                    R.string.map_layer_picker_no_offline
                } else {
                    R.string.map_layer_picker_no_match
                }
            layerPickerList(tabChoices.matchingLayerSearch(query), selected, emptyMessage, onSelect)
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun layerPickerTabs(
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
private fun layerPickerList(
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
                        is PhoneMapComparisonLayer.Online -> phoneOnlineMapPreview(layer.source, size = 40.dp)
                    }
                },
                trailingContent = {
                    if (isSelected) {
                        Icon(Icons.Filled.Check, contentDescription = stringResource(R.string.map_layer_selected))
                    }
                },
                colors =
                    if (isSelected) {
                        ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    } else {
                        ListItemDefaults.colors()
                    },
                modifier =
                    Modifier
                        .testTag("layer-picker-${choice.layer.recentMapKey()}")
                        .clickable { onSelect(choice.layer) },
            )
        }
    }
}

/** Theme and style as chips; overlay details stay folded for advanced use. */
@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
internal fun layerThemeSheet(
    mapName: String,
    config: PhoneOfflineThemeConfig,
    side: String,
    onChange: (PhoneOfflineThemeConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val text = LocalResources.current
    val theme = PhoneOfflineThemeCatalog.themeFor(config.themeId)
    var overlaysExpanded by rememberSaveable { mutableStateOf(false) }
    // Opens half height, like the map picker; the user drags the handle up for the rest.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                .testTag("layer-$side-theme-sheet"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(mapName, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.map_theme_selector_theme_label), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PhoneOfflineThemeCatalog.themes.forEach { option ->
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
            if (overlaysExpanded) phoneOfflineThemeOverlayControls(config, side, onChange)
        }
    }
}
