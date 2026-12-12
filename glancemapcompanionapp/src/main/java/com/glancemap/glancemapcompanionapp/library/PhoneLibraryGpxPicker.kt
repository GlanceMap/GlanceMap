package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The GPX the Library's GPX list shows: saved routes, other map GPX and GPX received from the watch, in the same
 * order and without the received copies already saved as routes.
 */
internal fun phoneLibraryGpxPickerItems(
    routes: List<RouteLibraryRoute>,
    gpxItems: List<PhoneMapGpxItem>,
    received: List<PhoneLibraryItem.ReceivedGpx>,
): List<PhoneLibraryItem> {
    val items = phoneLibraryItems(routes, received, emptyList(), gpxItems)
    return items.filter { it.filter == PhoneLibraryFilter.GPX }
}

/** The GPX files received from the watch, listed once while the caller is shown. */
@Composable
internal fun rememberReceivedPhoneLibraryGpx(): List<PhoneLibraryItem.ReceivedGpx> {
    val context = LocalContext.current
    val received by produceState(emptyList<PhoneLibraryItem.ReceivedGpx>()) {
        value =
            withContext(Dispatchers.IO) {
                runCatching {
                    receivedPhoneLibraryFiles(PhoneOfflineStorage(context).watchGpxExportsDirectory())
                }.getOrDefault(emptyList())
            }
    }
    return received
}

/**
 * Every GPX the Library's GPX list shows, whichever folder it is filed in: saved routes, map-folder GPX (phone
 * recordings among them) and files received from the watch. Reads the map's shared GPX state, so nothing is
 * scanned again.
 */
@Composable
internal fun rememberPhoneLibraryGpxItems(routes: List<RouteLibraryRoute>): List<PhoneLibraryItem> {
    val gpxModel: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
    val gpxState by gpxModel.uiState.collectAsStateWithLifecycle()
    val received = rememberReceivedPhoneLibraryGpx()
    return remember(routes, gpxState.items, received) { phoneLibraryGpxPickerItems(routes, gpxState.items, received) }
}

/** Picks a GPX from the Library: saved routes, folder GPX and files received from the watch. */
@Composable
internal fun PhoneLibraryGpxPicker(
    state: RouteLibraryUiState,
    gpxItems: List<PhoneMapGpxItem>,
    onPick: (PhoneLibraryItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val received = rememberReceivedPhoneLibraryGpx()
    val all =
        remember(state.routes, gpxItems, received) { phoneLibraryGpxPickerItems(state.routes, gpxItems, received) }
    val items = filterPhoneLibraryItems(all, PhoneLibraryFilter.GPX, query)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_choose_gpx)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    query,
                    onValueChange = { query = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.library_search)) },
                )
                if (state.isLoading) {
                    CircularProgressIndicator()
                } else if (items.isEmpty()) {
                    Text(stringResource(R.string.library_picker_empty))
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(items, key = { it.key }) { item ->
                            Card(onClick = { onPick(item) }, enabled = !state.isImporting) {
                                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                    Text(item.title, style = MaterialTheme.typography.titleMedium)
                                    Text(libraryItemSummary(item))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) } },
    )
}
