package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

@Composable
internal fun LibraryItemRow(
    row: PhoneLibraryRowState,
    state: MapToolsPanelState,
    actions: MapToolsPanelActions,
    onDetails: () -> Unit,
) {
    val item = row.item
    val visibility = phoneLibraryVisibility(item, state.gpx.items, state.gpx.globalVisible, state.poi.globalVisible)
    Card(
        colors = libraryRowColors(row.selected == true),
        border = libraryRowBorder(row.selected == true),
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    enabled = row.enabled,
                    onClick = {
                        if (row.selected != null) {
                            row.onToggleSelected(item)
                        } else if (item is PhoneLibraryItem.OfflineMap) {
                            if (!state.maps.isLoading) actions.maps.onSelectOffline(item.map)
                        } else {
                            onDetails()
                        }
                    },
                    onLongClick =
                        row.onOpenGpxInNewHikeTab
                            ?.takeIf { item.isNavigableGpx() && row.selected == null }
                            ?.let { openInNewHikeTab -> { openInNewHikeTab(item) } },
                ).testTag("library-item-${item.key}"),
    ) {
        if (item.isNavigableGpx() || item is PhoneLibraryItem.Pois) {
            LibraryCompactRow(row, visibility, state, actions, onDetails)
        } else if (item is PhoneLibraryItem.OfflineMap) {
            LibraryOfflineMapRow(row, item, state, actions, onDetails)
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        item.icon(row.organization),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    LibraryRowText(row, visibility, Modifier.weight(1f))
                    LibraryRowTrailing(row, visibility, actions, onDetails)
                }
            }
        }
    }
}

/**
 * Library rows are light outlined rows on the page colour instead of filled grey cards, so a long list reads
 * as a list rather than a stack of blocks. A selected row keeps its tint and drops the outline.
 */
@Composable
internal fun libraryRowColors(selected: Boolean = false): CardColors =
    if (selected) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    } else {
        CardDefaults.outlinedCardColors()
    }

@Composable
internal fun libraryRowBorder(selected: Boolean = false): BorderStroke? {
    val outline = MaterialTheme.colorScheme.outlineVariant
    return if (selected) null else BorderStroke(1.dp, outline)
}

@Composable
private fun LibraryRowText(
    row: PhoneLibraryRowState,
    visibility: PhoneLibraryVisibility?,
    modifier: Modifier,
) {
    val item = row.item
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            item.title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(libraryItemSummary(item), style = MaterialTheme.typography.bodySmall)
        if (item is PhoneLibraryItem.Bundle) LibraryOfflineCapabilities(item)
        libraryItemStatus(item, visibility)?.let { status ->
            Text(stringResource(status), style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Routes and POIs stay quiet unless something stops them showing on the map. */
@StringRes
internal fun libraryItemStatus(
    item: PhoneLibraryItem,
    visibility: PhoneLibraryVisibility?,
    gpxLoading: Boolean = false,
): Int? =
    when {
        gpxLoading &&
            (item is PhoneLibraryItem.Gpx || item is PhoneLibraryItem.FolderGpx) &&
            visibility?.available == false -> null
        visibility?.hiddenByLayers == true -> R.string.library_hidden_by_layers
        visibility?.available == false -> R.string.library_unavailable_on_map
        item is PhoneLibraryItem.Bundle && !item.isOfflineReady() -> R.string.library_bundle_attention
        item is PhoneLibraryItem.Bundle -> R.string.library_bundle_ready
        item is PhoneLibraryItem.OfflineData && !item.isUsable -> R.string.library_offline_invalid
        item is PhoneLibraryItem.OfflineData -> R.string.library_offline_ready
        else -> null
    }

@Composable
internal fun LibraryRowTrailing(
    row: PhoneLibraryRowState,
    visibility: PhoneLibraryVisibility?,
    actions: MapToolsPanelActions,
    onDetails: () -> Unit,
) {
    val item = row.item
    when {
        item is PhoneLibraryItem.Gpx || item is PhoneLibraryItem.FolderGpx ->
            LibraryGpxOverflowMenu(row, actions)
        item is PhoneLibraryItem.Pois -> LibraryPoiFileMenu(row, item.source, actions)
        item is PhoneLibraryItem.ReceivedGpx ->
            IconButton(onClick = onDetails, enabled = row.enabled) {
                Icon(Icons.Default.MoreVert, stringResource(R.string.hike_route_details))
            }
        visibility == null -> Icon(Icons.Filled.ChevronRight, contentDescription = null)
    }
}

internal fun PhoneLibraryItem.isNavigableGpx(): Boolean =
    when (this) {
        is PhoneLibraryItem.Gpx, is PhoneLibraryItem.FolderGpx, is PhoneLibraryItem.ReceivedGpx -> true
        else -> false
    }

internal fun PhoneLibraryItem.icon(organization: PhoneLibraryOrganization): ImageVector =
    if (filter == PhoneLibraryFilter.GPX && organization.entry(this).activity == PhoneLibraryActivity.BIKE) {
        Icons.AutoMirrored.Filled.DirectionsBike
    } else if (filter == PhoneLibraryFilter.GPX && organization.entry(this).activity == PhoneLibraryActivity.HIKE) {
        Icons.Filled.Hiking
    } else {
        when (this) {
            is PhoneLibraryItem.Gpx, is PhoneLibraryItem.FolderGpx ->
                if (gpxKind() == PhoneLibraryGpxKind.RECORDING) Icons.Filled.Timeline else Icons.Filled.Route
            is PhoneLibraryItem.ReceivedGpx -> Icons.Filled.Description
            is PhoneLibraryItem.Pois -> Icons.Filled.Place
            is PhoneLibraryItem.OfflineMap -> Icons.Filled.Map
            is PhoneLibraryItem.Bundle -> Icons.Filled.Inventory2
            is PhoneLibraryItem.OfflineData ->
                if (section == PhoneLibraryOfflineSection.ELEVATION) {
                    Icons.Filled.Landscape
                } else {
                    Icons.AutoMirrored.Filled.AltRoute
                }
        }
    }
