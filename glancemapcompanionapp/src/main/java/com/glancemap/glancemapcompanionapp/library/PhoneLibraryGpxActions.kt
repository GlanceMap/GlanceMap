package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.icon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private enum class GpxRowDialog {
    NONE,
    RENAME,
    DELETE,
}

@Composable
internal fun LibraryGpxOverflowMenu(
    row: PhoneLibraryRowState,
    mapActions: MapToolsPanelActions,
) {
    var expanded by remember { mutableStateOf(false) }
    var dialog by remember(row.item.key) { mutableStateOf(GpxRowDialog.NONE) }
    val item = row.item
    val sharing = rememberLibraryRouteSharing(row)

    IconButton(
        onClick = { expanded = true },
        enabled = row.enabled,
        modifier = Modifier.testTag("library-gpx-overflow-${item.key}"),
    ) {
        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.hike_route_details))
    }
    val close = { expanded = false }
    DropdownMenu(expanded = expanded, onDismissRequest = close) {
        // Use it, change it, organize, share, then Delete alone at the bottom.
        LibraryOpenInActivityItem(row, close)
        LibrarySendToWatchItem(row, close)
        if (item is PhoneLibraryItem.Gpx || item is PhoneLibraryItem.FolderGpx) {
            HorizontalDivider()
            LibraryGpxEditItems(row, mapActions, close) { dialog = GpxRowDialog.RENAME }
        }
        if (row.onMoveToFolder != null || row.onSelect != null) HorizontalDivider()
        LibraryRouteOrganizeItems(row, close)
        HorizontalDivider()
        LibraryRouteShareItems(sharing, close)
        if (item is PhoneLibraryItem.Gpx || item is PhoneLibraryItem.FolderGpx) {
            HorizontalDivider()
            LibraryGpxDeleteItem {
                close()
                if (item is PhoneLibraryItem.FolderGpx) {
                    mapActions.onDeleteGpxItem(item.item)
                } else {
                    dialog = GpxRowDialog.DELETE
                }
            }
        }
    }

    LibraryGpxDialogs(item, row, dialog) { dialog = GpxRowDialog.NONE }
}

/** Rename, the line's look and the GPX tools: the changes to the route itself. */
@Composable
private fun LibraryGpxEditItems(
    row: PhoneLibraryRowState,
    mapActions: MapToolsPanelActions,
    onClose: () -> Unit,
    onRenameSaved: () -> Unit,
) {
    val item = row.item
    DropdownMenuItem(
        text = { Text(stringResource(R.string.map_content_action_rename)) },
        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
        onClick = {
            onClose()
            if (item is PhoneLibraryItem.FolderGpx) mapActions.onRenameGpxItem(item.item) else onRenameSaved()
        },
        modifier = Modifier.testTag("library-gpx-rename"),
    )
    row.onGpxAppearance?.let { appearance ->
        DropdownMenuItem(
            text = { Text(stringResource(R.string.gpx_appearance_customize)) },
            leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
            onClick = {
                onClose()
                appearance(item)
            },
            modifier = Modifier.testTag("library-gpx-appearance"),
        )
    }
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_open_gpx_tools)) },
        leadingIcon = { Icon(Icons.Default.Build, contentDescription = null) },
        onClick = {
            onClose()
            mapActions.onOpenTool(MapTool.GPX_TOOLS)
        },
        modifier = Modifier.testTag("library-gpx-tools"),
    )
}

/** Last and alone, in the error colour; a saved route still asks first. */
@Composable
private fun LibraryGpxDeleteItem(onClick: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    DropdownMenuItem(
        text = { Text(stringResource(R.string.map_content_action_delete), color = error) },
        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = error) },
        onClick = onClick,
        modifier = Modifier.testTag("library-gpx-delete"),
    )
}

/** Next to Open in activity screen: a saved route, a GPX from the chosen folder or one received from the watch. */
@Composable
private fun LibrarySendToWatchItem(
    row: PhoneLibraryRowState,
    onClose: () -> Unit,
) {
    if (!row.watchKnown || !row.item.canSendToWatch()) return
    DropdownMenuItem(
        text = { Text(stringResource(R.string.transfer_title_send_to_watch)) },
        leadingIcon = { Icon(Icons.Filled.Watch, contentDescription = null) },
        onClick = {
            onClose()
            row.onSendGpx(row.item)
        },
        modifier = Modifier.testTag("library-gpx-send-watch"),
    )
}

/** The GPX file the watch receives for a row that is not a saved Library route; null for a saved route. */
internal fun PhoneLibraryItem.watchGpxFile(): PhoneHikeGpxFile? {
    val saved = this is PhoneLibraryItem.Gpx
    return if (saved) null else phoneHikeGpxFile(key)
}

internal fun PhoneLibraryItem.canSendToWatch(): Boolean = this is PhoneLibraryItem.Gpx || watchGpxFile() != null

/**
 * Opens the route in its own activity tab (or switches to it when it is already open) without changing the Active
 * activity; turn-by-turn starts from that screen's own button.
 */
@Composable
private fun LibraryOpenInActivityItem(
    row: PhoneLibraryRowState,
    onClose: () -> Unit,
) {
    val open = row.onOpenGpxInNewHikeTab ?: return
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_open_in_activity)) },
        leadingIcon = { Icon(MapTool.HIKE.icon(), contentDescription = null) },
        onClick = {
            onClose()
            open(row.item)
        },
        modifier = Modifier.testTag("library-gpx-open-activity"),
    )
}

@Composable
private fun LibraryGpxDialogs(
    item: PhoneLibraryItem,
    row: PhoneLibraryRowState,
    dialog: GpxRowDialog,
    onDismiss: () -> Unit,
) {
    if (item is PhoneLibraryItem.Gpx) {
        when (dialog) {
            GpxRowDialog.RENAME -> LibraryGpxRenameDialog(item, row, onDismiss)
            GpxRowDialog.DELETE -> LibraryGpxDeleteDialog(item, row, onDismiss)
            GpxRowDialog.NONE -> Unit
        }
    }
}

@Composable
private fun LibraryGpxRenameDialog(
    item: PhoneLibraryItem.Gpx,
    row: PhoneLibraryRowState,
    onDismiss: () -> Unit,
) {
    var name by remember(item.route.id) { mutableStateOf(item.route.displayName) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failureMessage = stringResource(R.string.map_content_rename_failed)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.map_content_rename_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        failed = false
                    },
                    label = { Text(stringResource(R.string.map_poi_name_hint)) },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("library-gpx-rename-name"),
                )
                if (failed) Text(failureMessage)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.isNotBlank(),
                modifier = Modifier.testTag("library-gpx-rename-confirm"),
                onClick = {
                    scope.launch {
                        busy = true
                        failed = false
                        try {
                            row.onRenameRoute(item.route.id, name.trim())
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.common_action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}

@Composable
private fun LibraryGpxDeleteDialog(
    item: PhoneLibraryItem.Gpx,
    row: PhoneLibraryRowState,
    onDismiss: () -> Unit,
) {
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val failureMessage = stringResource(R.string.map_content_delete_failed)

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.map_content_delete_title)) },
        text = {
            Column {
                Text(stringResource(R.string.map_content_delete_message, item.route.displayName))
                if (failed) Text(failureMessage)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                modifier = Modifier.testTag("library-gpx-delete-confirm"),
                onClick = {
                    scope.launch {
                        busy = true
                        failed = false
                        try {
                            row.onDeleteRoute(item.route.id)
                            onDismiss()
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            failed = true
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text(stringResource(R.string.map_content_action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}
