package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** Row actions; a null [onOpenOnMap] hides that item where the map is not available. */
internal class MissionAdventureListActions(
    val onOpen: (MissionAdventure) -> Unit,
    val onOpenOnMap: ((MissionAdventure) -> Unit)?,
    val onEdit: (MissionAdventure) -> Unit,
    val onDuplicate: (MissionAdventure) -> Unit,
    val onShare: (Set<String>) -> Unit,
    val onDelete: (MissionAdventure) -> Unit,
)

/** Which adventures are ticked; null while not selecting. */
internal class MissionAdventureSelection(
    val ids: Set<String>?,
    val onChange: (Set<String>?) -> Unit,
)

/**
 * The adventures as flat rows with a ⋮ menu each, long-press to select several, and one "New adventure"
 * button at the bottom right (hidden while selecting).
 */
@Composable
internal fun ColumnScope.MissionAdventureList(
    uiState: MissionPlanUiState,
    pendingRouteWaiting: Boolean,
    selection: MissionAdventureSelection,
    actions: MissionAdventureListActions,
    onNew: () -> Unit,
) {
    Box(Modifier.weight(1f).fillMaxWidth()) {
        if (uiState.adventures.isEmpty()) {
            MissionAdventureEmptyState(Modifier.align(Alignment.Center))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            if (pendingRouteWaiting) {
                item {
                    Text(
                        stringResource(R.string.adventure_route_waiting),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            items(uiState.adventures, key = MissionAdventure::id) { adventure ->
                MissionAdventureRow(
                    adventure,
                    uiState.adventureInfo[adventure.id] ?: MissionAdventureListInfo(),
                    selection,
                    actions,
                )
                HorizontalDivider()
            }
        }
        if (selection.ids == null) {
            ExtendedFloatingActionButton(
                onClick = onNew,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.adventure_new)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).testTag("adventure-new"),
            )
        }
    }
}

/** Replaces the screen's title row while adventures are ticked. */
@Composable
internal fun MissionAdventureSelectionBar(
    selected: Set<String>,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, stringResource(R.string.adventure_selection_close)) }
        Text(
            pluralStringResource(R.plurals.adventure_selected_count, selected.size, selected.size),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).testTag("adventure-selected-count"),
        )
        IconButton(onClick = onShare, modifier = Modifier.testTag("adventure-share-selected")) {
            Icon(Icons.Default.Share, stringResource(R.string.adventure_share))
        }
        IconButton(onClick = onDelete, modifier = Modifier.testTag("adventure-delete-selected")) {
            Icon(
                Icons.Default.Delete,
                stringResource(R.string.adventure_delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
internal fun MissionDeleteAdventuresDialog(
    count: Int,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    adventureIds: Set<String> = emptySet(),
) {
    val libraryChoices = rememberMissionLibraryDeleteChoices(adventureIds)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(R.plurals.adventure_delete_many_title, count, count)) },
        text = {
            Column {
                Text(stringResource(R.string.adventure_delete_many_message))
                MissionLibraryDeleteOptions(libraryChoices)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    libraryChoices.confirm()
                    onDelete()
                },
                modifier = Modifier.testTag("adventure-delete-many-confirm"),
            ) {
                Text(stringResource(R.string.adventure_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MissionAdventureRow(
    adventure: MissionAdventure,
    info: MissionAdventureListInfo,
    selection: MissionAdventureSelection,
    actions: MissionAdventureListActions,
) {
    val selected = selection.ids
    val ticked = selected != null && adventure.id in selected
    val toggle = {
        val current = selected.orEmpty()
        val next = if (adventure.id in current) current - adventure.id else current + adventure.id
        selection.onChange(next.takeIf { it.isNotEmpty() })
    }
    Row(
        Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = { if (selected != null) toggle() else actions.onOpen(adventure) },
                onLongClick = { if (selected == null) selection.onChange(setOf(adventure.id)) else toggle() },
            ).padding(vertical = 10.dp)
            .testTag("adventure-row-${adventure.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selected != null) {
            Checkbox(checked = ticked, onCheckedChange = { toggle() })
        } else {
            Icon(
                Icons.Default.Terrain,
                contentDescription = null,
                tint =
                    if (info.daysWithRoute > 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        MissionAdventureRowText(adventure, info, Modifier.weight(1f))
        if (selected == null) MissionAdventureRowMenu(adventure, selection, actions)
    }
}

@Composable
private fun MissionAdventureRowText(
    adventure: MissionAdventure,
    info: MissionAdventureListInfo,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            adventure.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            adventureListSchedule(adventure, info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            adventureListStatus(info),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        if (info.doneDays > 0 && info.hikingDays > 0) {
            LinearProgressIndicator(
                progress = { info.doneDays.toFloat() / info.hikingDays },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun adventureListSchedule(
    adventure: MissionAdventure,
    info: MissionAdventureListInfo,
): String =
    listOfNotNull(
        listOfNotNull(adventure.startDate?.missionPlanDateLabel(), adventure.endDate?.missionPlanDateLabel())
            .joinToString(" – ")
            .takeIf(String::isNotEmpty),
        info.totalDays.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.adventure_list_days, it, it) },
        stringResource(R.string.adventure_people_count, adventure.people),
    ).joinToString(" · ")

@Composable
private fun adventureListStatus(info: MissionAdventureListInfo): String =
    if (info.daysWithRoute == 0) {
        stringResource(R.string.adventure_list_no_gpx)
    } else {
        listOfNotNull(
            pluralStringResource(R.plurals.adventure_list_hiking, info.hikingDays, info.hikingDays),
            info.doneDays.takeIf { it > 0 }?.let {
                stringResource(R.string.adventure_list_done, it, info.hikingDays)
            },
        ).joinToString(" · ")
    }

@Composable
private fun MissionAdventureRowMenu(
    adventure: MissionAdventure,
    selection: MissionAdventureSelection,
    actions: MissionAdventureListActions,
) {
    var open by remember { mutableStateOf(false) }
    val item: @Composable (Int, ImageVector, String, () -> Unit) -> Unit = { label, icon, tag, action ->
        DropdownMenuItem(
            text = { Text(stringResource(label)) },
            leadingIcon = { Icon(icon, contentDescription = null) },
            onClick = {
                open = false
                action()
            },
            modifier = Modifier.testTag(tag),
        )
    }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("adventure-menu-${adventure.id}")) {
            Icon(Icons.Default.MoreVert, stringResource(R.string.adventure_actions_for, adventure.name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.onOpenOnMap?.let { onMap ->
                item(R.string.adventure_open_on_map, Icons.Default.Map, "adventure-open-map") { onMap(adventure) }
            }
            item(R.string.adventure_edit_details, Icons.Default.Edit, "adventure-edit") { actions.onEdit(adventure) }
            item(R.string.adventure_duplicate, Icons.Default.ContentCopy, "adventure-duplicate") {
                actions.onDuplicate(adventure)
            }
            item(R.string.adventure_share, Icons.Default.Share, "adventure-share") {
                actions.onShare(setOf(adventure.id))
            }
            item(R.string.adventure_select, Icons.Default.CheckBox, "adventure-select") {
                selection.onChange(setOf(adventure.id))
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.adventure_delete), color = MaterialTheme.colorScheme.error) },
                leadingIcon = {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                },
                onClick = {
                    open = false
                    actions.onDelete(adventure)
                },
                modifier = Modifier.testTag("adventure-delete"),
            )
        }
    }
}

@Composable
private fun MissionAdventureEmptyState(modifier: Modifier) {
    Column(
        modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.Terrain, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.adventure_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.adventure_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
