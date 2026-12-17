package com.glancemap.glancemapcompanionapp.library

import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

/**
 * Offline maps follow the route and POI rows: the active-map radio leads, size and data status sit under the
 * title, and everything else lives in the menu.
 */
@Composable
internal fun LibraryOfflineMapRow(
    row: PhoneLibraryRowState,
    item: PhoneLibraryItem.OfflineMap,
    state: MapToolsPanelState,
    actions: MapToolsPanelActions,
    onDetails: () -> Unit,
) {
    var dataOpen by remember(item.key) { mutableStateOf(false) }
    val selectable = row.enabled && !state.maps.isLoading
    val description = stringResource(R.string.library_use_map, item.title)
    val activeMap = (state.maps.source as? PhoneMapSource.Offline)?.map
    Row(Modifier.libraryRowContent(), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(
            selected = activeMap?.selectionIdentity == item.map.selectionIdentity,
            enabled = selectable,
            onClick = { actions.maps.onSelectOffline(item.map) },
            modifier = Modifier.testTag("library-map-${item.key}").semantics { contentDescription = description },
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item.sizeBytes?.let { bytes ->
                    Text(
                        Formatter.formatShortFileSize(LocalContext.current, bytes),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (!item.map.isMbtiles) LibraryMapDataBadges(item, row.enabled) { dataOpen = true }
            }
            if (item.map.file.name
                    .endsWith(".zip", ignoreCase = true)
            ) {
                Text(stringResource(R.string.library_vector_glyph_ranges), style = MaterialTheme.typography.bodySmall)
            }
        }
        LibraryOfflineMapMenu(row, item, actions, onDetails) { dataOpen = true }
    }
    if (dataOpen) LibraryMapDataDialog(item, state.maps, actions.maps) { dataOpen = false }
}

@Composable
private fun LibraryOfflineMapMenu(
    row: PhoneLibraryRowState,
    item: PhoneLibraryItem.OfflineMap,
    actions: MapToolsPanelActions,
    onDetails: () -> Unit,
    onDownloadData: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // Grouped like the route menu: use, then change, then Delete last in the error colour.
    val groups =
        listOf(
            listOfNotNull(
                PhoneLibraryMenuEntry(R.string.library_map_details, Icons.Filled.Info, "details", onDetails),
                PhoneLibraryMenuEntry(
                    R.string.library_map_download_data,
                    Icons.Filled.Download,
                    "data",
                    onDownloadData,
                ).takeUnless { item.map.isMbtiles },
            ),
            listOf(
                PhoneLibraryMenuEntry(R.string.map_content_action_rename, Icons.Filled.Edit, "rename") {
                    actions.maps.onRenameOfflineMap(item.map)
                },
            ),
        )
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = row.enabled,
            modifier = Modifier.testTag("library-map-details-${item.key}"),
        ) {
            Icon(Icons.Filled.MoreVert, stringResource(R.string.library_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            groups.forEach { group ->
                group.forEach { entry ->
                    DropdownMenuItem(
                        text = { Text(stringResource(entry.label)) },
                        leadingIcon = { Icon(entry.icon, contentDescription = null) },
                        onClick = {
                            expanded = false
                            entry.onClick()
                        },
                        modifier = Modifier.testTag("library-map-${entry.tag}"),
                    )
                }
                HorizontalDivider()
            }
            LibraryMenuDeleteItem(
                onClick = {
                    expanded = false
                    actions.maps.onDeleteOfflineMap(item.map)
                },
                modifier = Modifier.testTag("library-map-delete"),
            )
        }
    }
}

private data class PhoneLibraryMenuEntry(
    @StringRes val label: Int,
    val icon: ImageVector,
    val tag: String,
    val onClick: () -> Unit,
)
