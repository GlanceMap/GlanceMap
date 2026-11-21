package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Every map that can fill one side, grouped offline then online. */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun layerMapPickerSheet(
    choices: List<LayerMapChoice>,
    selected: PhoneMapComparisonLayer?,
    title: String,
    onSelect: (PhoneMapComparisonLayer) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
                .testTag("layer-map-picker"),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            val groups =
                listOf(
                    R.string.map_layer_group_offline to choices.filter { it.layer is PhoneMapComparisonLayer.Offline },
                    R.string.map_layer_group_online to choices.filter { it.layer is PhoneMapComparisonLayer.Online },
                )
            groups.filter { it.second.isNotEmpty() }.forEach { (label, items) ->
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                )
                items.forEach { choice ->
                    ListItem(
                        headlineContent = { Text(choice.label, maxLines = 1) },
                        leadingContent = {
                            Icon(
                                if (choice.layer is PhoneMapComparisonLayer.Offline) {
                                    Icons.Filled.Map
                                } else {
                                    Icons.Filled.Public
                                },
                                contentDescription = null,
                            )
                        },
                        trailingContent = {
                            if (choice.layer == selected) Icon(Icons.Filled.Check, contentDescription = null)
                        },
                        modifier =
                            Modifier
                                .testTag("layer-picker-${choice.layer.recentMapKey()}")
                                .clickable { onSelect(choice.layer) },
                    )
                }
            }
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
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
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
