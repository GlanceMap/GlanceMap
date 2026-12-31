package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

/**
 * What can be done to every ticked route at once, always in reach below the list: the frequent actions as buttons and
 * the rest under More. Actions that leave the list or remove routes end the selection; the others keep it, so several
 * can follow each other.
 */
@Composable
internal fun LibrarySelectionBar(
    selected: PhoneLibrarySelected,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
) {
    val items = selected.items
    LibrarySlimBar {
        LibrarySelectionVisibility(items, mapState, mapActions, Modifier.weight(1f))
        if (actions.watchKnown) {
            LibrarySlimBarStackedAction(
                Icons.Filled.Watch,
                stringResource(R.string.transfer_title_send_to_watch),
                enabled = items.any(PhoneLibraryItem::canSendToWatch),
                modifier = Modifier.weight(1f).testTag("library-selection-send-watch"),
            ) {
                actions.onSendGpx(items.filter(PhoneLibraryItem::canSendToWatch))
                selected.selection.onClear()
            }
        }
        LibrarySlimBarStackedAction(
            Icons.AutoMirrored.Filled.DriveFileMove,
            stringResource(R.string.library_selection_move),
            enabled = items.isNotEmpty() && actions.organization.enabled,
            modifier = Modifier.weight(1f).testTag("library-selection-move"),
            onClick = selected.selection.onMove,
        )
        Box(Modifier.weight(1f)) { LibrarySelectionMore(selected, mapState, mapActions, actions) }
    }
}

/** Shows the ticked routes, or hides them once every one is on the map. */
@Composable
private fun LibrarySelectionVisibility(
    items: List<PhoneLibraryItem>,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    modifier: Modifier,
) {
    val targets = libraryFolderVisibilityTargets(items, mapState)
    val shown = phoneLibraryFolderToggleState(targets.map { it.second })
    val layerOn = mapState.gpx.globalVisible
    val hides = shown == ToggleableState.On && layerOn
    LibrarySlimBarStackedAction(
        if (hides) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
        stringResource(if (hides) R.string.map_bundle_action_hide else R.string.phone_rec_dashboard_show),
        enabled = shown != null && !mapState.gpx.isLoading,
        modifier = modifier.testTag("library-selection-show"),
    ) {
        setLibraryFolderVisible(targets, !hides, mapActions)
        if (!hides && !layerOn) mapActions.onGpxVisibilityChanged(true)
    }
}

private enum class LibrarySelectionDialog { APPEARANCE, DELETE }

@Composable
private fun LibrarySelectionMore(
    selected: PhoneLibrarySelected,
    mapState: MapToolsPanelState,
    mapActions: MapToolsPanelActions,
    actions: PhoneLibraryActions,
) {
    var expanded by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<LibrarySelectionDialog?>(null) }
    val sharing = rememberLibrarySelectionSharing(selected.items, actions)
    LibrarySlimBarStackedAction(
        Icons.Filled.MoreVert,
        stringResource(R.string.library_selection_more),
        enabled = selected.items.isNotEmpty(),
        modifier = Modifier.fillMaxWidth().testTag("library-selection-more"),
    ) { expanded = true }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        LibrarySelectionMenuItems(selected, sharing, actions, onDialog = { dialog = it }) { expanded = false }
    }
    val close = { dialog = null }
    when (dialog) {
        LibrarySelectionDialog.APPEARANCE -> LibrarySelectionAppearanceDialog(selected, mapState.gpx, mapActions, close)
        LibrarySelectionDialog.DELETE -> LibrarySelectionDeleteDialog(selected, mapActions, actions, close)
        null -> Unit
    }
}

/** In the order of a single route's menu, with Delete alone at the bottom. */
@Composable
private fun LibrarySelectionMenuItems(
    selected: PhoneLibrarySelected,
    sharing: PhoneLibrarySelectionSharing,
    actions: PhoneLibraryActions,
    onDialog: (LibrarySelectionDialog) -> Unit,
    onClose: () -> Unit,
) {
    val setActivity = { activity: PhoneLibraryActivity ->
        onClose()
        selected.items.forEach { actions.organization.onActivity(it, activity) }
    }
    val walk = Icons.AutoMirrored.Filled.DirectionsWalk
    val bike = Icons.AutoMirrored.Filled.DirectionsBike
    LibrarySelectionItem(walk, R.string.library_selection_hike, "hike") { setActivity(PhoneLibraryActivity.HIKE) }
    LibrarySelectionItem(bike, R.string.library_selection_bike, "bike") { setActivity(PhoneLibraryActivity.BIKE) }
    HorizontalDivider()
    LibrarySelectionItem(Icons.Filled.Palette, R.string.gpx_appearance_customize, "appearance") {
        onClose()
        onDialog(LibrarySelectionDialog.APPEARANCE)
    }
    HorizontalDivider()
    LibrarySelectionItem(Icons.Filled.Share, R.string.library_share_route, "share") {
        onClose()
        sharing.onShare()
    }
    LibrarySelectionItem(Icons.Filled.FileDownload, R.string.library_export_route, "export") {
        onClose()
        sharing.onExport()
    }
    HorizontalDivider()
    // As for a folder: a route that is being guided must stay.
    LibrarySelectionDeleteItem(enabled = !actions.guidanceActive && actions.guidanceStartingKey == null) {
        onClose()
        onDialog(LibrarySelectionDialog.DELETE)
    }
}

/** Alone at the bottom, in the error colour. */
@Composable
private fun LibrarySelectionDeleteItem(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val color = if (enabled) MaterialTheme.colorScheme.error else LocalContentColor.current
    DropdownMenuItem(
        text = { Text(stringResource(R.string.map_content_action_delete), color = color) },
        leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = color) },
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier.testTag("library-selection-delete"),
    )
}

@Composable
private fun LibrarySelectionItem(
    icon: ImageVector,
    @StringRes label: Int,
    tag: String,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
        modifier = Modifier.testTag("library-selection-$tag"),
    )
}
