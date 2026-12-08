package com.glancemap.glancemapcompanionapp.library

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.tools.MapTool

@Composable
internal fun LibraryItemDetails(
    item: PhoneLibraryItem,
    actions: PhoneLibraryActions,
    onOpenOfflineMap: (PhoneOfflineMap) -> Unit,
    onDismiss: () -> Unit,
    organization: PhoneLibraryOrganization = PhoneLibraryOrganization(),
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (item.filter == PhoneLibraryFilter.GPX) {
                    LibraryActivityDetails(item)
                } else {
                    Text(libraryItemSummary(item))
                }
                if (item.filter == PhoneLibraryFilter.GPX) {
                    LibrarySendToWatchButton(item, actions, onDismiss)
                    actions.onPreviewGpx?.takeIf { item.isNavigableGpx() }?.let { preview ->
                        OutlinedButton(onClick = {
                            onDismiss()
                            preview(item)
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.activity_preview_map))
                        }
                    }
                    OutlinedButton(onClick = { actions.onGpxAppearance(item) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.gpx_appearance_customize))
                    }
                }
                LibraryDetailActions(item, actions, onOpenOfflineMap, onDismiss)
                LibraryActivitySetting(item, organization, actions.organization)
                if (item.filter == PhoneLibraryFilter.POIS) {
                    OutlinedButton(
                        onClick = { actions.onMoveItem(item) },
                        enabled = actions.organization.enabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.library_move_to_folder)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) } },
    )
}

@Composable
private fun LibraryDetailActions(
    item: PhoneLibraryItem,
    actions: PhoneLibraryActions,
    onOpenOfflineMap: (PhoneOfflineMap) -> Unit,
    onDismiss: () -> Unit,
) {
    when (item) {
        is PhoneLibraryItem.OfflineData -> LibraryOfflineDataDetails(item)
        is PhoneLibraryItem.Gpx -> LibraryGpxActions(item, actions, onDismiss)
        is PhoneLibraryItem.FolderGpx -> {
            Text(stringResource(R.string.library_folder_gpx_description))
            OutlinedButton(onClick = {
                onDismiss()
                actions.onOpenMapTools(MapTool.GPX_TOOLS)
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.library_open_gpx_tools)) }
        }
        is PhoneLibraryItem.ReceivedGpx -> {
            Text(stringResource(R.string.library_received_description))
            OutlinedButton(onClick = {
                val uri = Uri.fromFile(item.file)
                actions.onImportGpx(uri, false, item.exportId)
                onDismiss()
            }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.library_import_route))
            }
        }
        is PhoneLibraryItem.Pois -> Unit
        is PhoneLibraryItem.OfflineMap ->
            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenOfflineMap(item.map)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.library_open_map)) }
        is PhoneLibraryItem.Bundle ->
            LibraryBundleDetails(
                item = item,
                onOpenMap = { map ->
                    onDismiss()
                    onOpenOfflineMap(map)
                },
                onManage = {
                    onDismiss()
                    actions.onMapAction(MapLibraryAction.DOWNLOAD_BUNDLE)
                },
            )
    }
}

/** First in a GPX's details, like in its menu. */
@Composable
private fun LibrarySendToWatchButton(
    item: PhoneLibraryItem,
    actions: PhoneLibraryActions,
    onDismiss: () -> Unit,
) {
    if (!actions.watchKnown || !item.canSendToWatch()) return
    Button(
        onClick = {
            onDismiss()
            actions.onSendGpx(item)
        },
        modifier = Modifier.fillMaxWidth().testTag("library-details-send-watch"),
    ) {
        Icon(Icons.Filled.Watch, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(R.string.transfer_title_send_to_watch))
    }
}

@Composable
private fun LibraryGpxActions(
    item: PhoneLibraryItem.Gpx,
    actions: PhoneLibraryActions,
    onDismiss: () -> Unit,
) {
    Button(onClick = {
        onDismiss()
        actions.onUseRoute(item.route.id)
    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.library_use_for_hike)) }
    OutlinedButton(onClick = {
        onDismiss()
        actions.onOpenMapTools(MapTool.GPX_TOOLS)
    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.library_open_gpx_tools)) }
}
