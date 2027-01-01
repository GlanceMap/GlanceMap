package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap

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
                    LibraryGpxDetails(item, actions, organization, onDismiss)
                } else {
                    Text(libraryItemSummary(item))
                    LibraryDetailActions(item, actions, onOpenOfflineMap, onDismiss)
                }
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
        // GPX items have their own layout (LibraryGpxDetails).
        is PhoneLibraryItem.Gpx, is PhoneLibraryItem.FolderGpx, is PhoneLibraryItem.ReceivedGpx -> Unit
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
