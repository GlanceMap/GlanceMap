package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.watchSha256
import com.glancemap.shared.transfer.WatchActivityEntry

/** The Library's handle on watch activity sync: what the watch holds, and what the user can do with it. */
internal data class PhoneLibraryWatchSync(
    val state: WatchActivitySyncUiState,
    val onOpen: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    /** The automatic list when the Library opens; it waits a while after no watch was reachable. */
    val onLibraryOpened: () -> Unit = {},
    /** Imports the entries from the watch they were listed on. */
    val onImport: (watchId: String, entries: List<WatchActivityEntry>) -> Unit = { _, _ -> },
    val onSelectWatch: (String) -> Unit = {},
    val onAutoImport: (Boolean) -> Unit = {},
    val onDismissBanner: () -> Unit = {},
)

/** Null while the menu's Watch switch is off, so the Library shows no watch sync at all. */
@Composable
internal fun rememberPhoneLibraryWatchSync(
    enabled: Boolean,
    routes: RouteLibraryUiState,
): PhoneLibraryWatchSync? {
    if (!enabled) return null
    val model: PhoneWatchActivitySyncViewModel = viewModel(factory = PhoneWatchActivitySyncViewModel.Factory)
    val shas = remember(routes.routes) { routes.routes.mapNotNullTo(HashSet()) { it.watchSha256 } }
    LaunchedEffect(model, shas, routes.isLoading) { model.setPhoneRoutes(shas, loaded = !routes.isLoading) }
    val state by model.uiState.collectAsStateWithLifecycle()
    return remember(state, model) {
        PhoneLibraryWatchSync(
            state = state,
            onOpen = model::openSheet,
            onClose = model::closeSheet,
            onRefresh = model::refresh,
            onLibraryOpened = model::refreshOnOpen,
            onImport = model::import,
            onSelectWatch = model::selectWatch,
            onAutoImport = model::setAutoImport,
            onDismissBanner = model::dismissBanner,
        )
    }
}

/**
 * Lists the watches when the Library opens, which also runs automatic import, then hosts the sheet. With no
 * reachable watch, opening the Library again does not ask until a while has passed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneWatchActivitySyncHost(sync: PhoneLibraryWatchSync) {
    LaunchedEffect(Unit) { sync.onLibraryOpened() }
    if (!sync.state.sheetOpen) return
    ModalBottomSheet(
        onDismissRequest = sync.onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("watch-activity-sheet"),
    ) {
        WatchActivitySheetContent(sync)
    }
}

/** Shown above the routes while a watch holds recordings the phone does not have. */
@Composable
internal fun LibraryWatchActivityBanner(sync: PhoneLibraryWatchSync) {
    val colors = MaterialTheme.colorScheme
    Card(
        onClick = sync.onOpen,
        colors = CardDefaults.cardColors(containerColor = colors.secondaryContainer),
        modifier = Modifier.fillMaxWidth().testTag("library-watch-banner"),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Watch, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            val missing = sync.state.missingCount
            val banner =
                if (sync.state.watches.size > 1) {
                    R.plurals.watch_activity_sync_banner_watches
                } else {
                    R.plurals.watch_activity_sync_banner
                }
            Text(
                pluralStringResource(banner, missing, missing),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = sync.onOpen) { Text(stringResource(R.string.watch_activity_sync_review)) }
            IconButton(onClick = sync.onDismissBanner) {
                Icon(Icons.Filled.Close, stringResource(R.string.watch_activity_sync_dismiss))
            }
        }
    }
}

/** One chip per paired watch, with what it still holds for this phone; shown only with two or more. */
@Composable
internal fun WatchActivityWatchChips(
    state: WatchActivitySyncUiState,
    onSelect: (String) -> Unit,
) {
    val current = state.selectedWatch?.id
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.watches.forEach { watch ->
            FilterChip(
                selected = watch.id == current,
                onClick = { onSelect(watch.id) },
                label = {
                    Text(stringResource(R.string.watch_activity_sync_watch_chip, watch.name, state.missingCount(watch)))
                },
                leadingIcon = { Icon(Icons.Filled.Watch, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("watch-activity-watch-${watch.id}"),
            )
        }
    }
}
