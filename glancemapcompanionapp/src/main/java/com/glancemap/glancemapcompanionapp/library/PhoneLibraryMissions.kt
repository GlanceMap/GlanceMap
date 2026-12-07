package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.MissionAdventure
import com.glancemap.glancemapcompanionapp.routes.MissionLibraryFolders

/** The missions and the Library folders each one made, keyed by mission id. */
internal data class PhoneLibraryMissions(
    val adventures: List<MissionAdventure>,
    val folders: Map<String, MissionLibraryFolders>,
)

/**
 * The folders missions made in [category], in mission order. A folder the user deleted or moved to another tab is
 * left out; [query] keeps folders whose name or mission name contains it.
 */
internal fun PhoneLibraryMissions.libraryFolders(
    organization: PhoneLibraryOrganization,
    category: PhoneLibraryFilter,
    query: String = "",
): List<PhoneLibraryFolder> =
    adventures
        .mapNotNull { adventure ->
            val linked = folders[adventure.id] ?: return@mapNotNull null
            val id = if (category == PhoneLibraryFilter.POIS) linked.poiFolderId else linked.routeFolderId
            id?.let(organization::folder)?.takeIf { folder ->
                folder.category == category &&
                    (
                        adventure.name.contains(query, ignoreCase = true) ||
                            folder.name.contains(query, ignoreCase = true)
                    )
            }
        }.distinctBy(PhoneLibraryFolder::id)

/** The mission that made [folderId], as its route folder or its POI folder. */
internal fun PhoneLibraryMissions.adventureFor(folderId: String): MissionAdventure? =
    adventures.firstOrNull { adventure ->
        val linked = folders[adventure.id]
        linked != null && (linked.routeFolderId == folderId || linked.poiFolderId == folderId)
    }

/** On a folder a mission made: opens that mission in Activity, as Open in Activity does for a route. */
@Composable
internal fun LibraryFolderOpenMissionItem(
    folderId: String,
    actions: PhoneLibraryActions,
    onClose: () -> Unit,
) {
    val open = actions.onOpenMission ?: return
    val adventure = actions.missions?.adventureFor(folderId) ?: return
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_open_in_activity)) },
        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
        onClick = {
            onClose()
            open(adventure)
        },
        modifier = Modifier.testTag("library-folder-open-activity"),
    )
}

/** The missions' POI folders above the checkpoints; [rows] draws them as ordinary Library folder rows. */
@Immutable
internal class PhoneLibraryMissionPoiFolders(
    val isEmpty: Boolean,
    val rows: @Composable () -> Unit,
)

internal fun phoneLibraryMissionPoiFolders(
    missions: PhoneLibraryMissions?,
    host: PhoneLibraryFolderRowHost,
    onOpen: (PhoneLibraryFolder) -> Unit,
): PhoneLibraryMissionPoiFolders {
    val folders = missions?.libraryFolders(host.state.organization, PhoneLibraryFilter.POIS).orEmpty()
    val rows = phoneLibraryFolderRows(folders, host.state, host.state.items, host.actions)
    return PhoneLibraryMissionPoiFolders(rows.isEmpty()) {
        rows.forEach { row ->
            LibraryFolderRow(row, host.mapState, host.mapActions, host.actions) { onOpen(row.folder) }
        }
    }
}

@Composable
internal fun LibraryMissionsChip(
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(R.string.library_missions)) },
        modifier = Modifier.testTag("library-missions"),
    )
}

/** The Missions chip's list: each mission's route folder, drawn, toggled and opened like any other folder. */
@Composable
internal fun LibraryMissionRoutes(
    missions: PhoneLibraryMissions,
    host: PhoneLibraryFolderRowHost,
    browse: PhoneLibraryBrowseState,
    onBrowse: (PhoneLibraryBrowseState) -> Unit,
) {
    val state = host.state
    val query = browse.query.trim()
    val folders = missions.libraryFolders(state.organization, PhoneLibraryFilter.GPX, query)
    val rows = phoneLibraryFolderRows(folders, state, state.items, host.actions)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The same chip row as the file list, so Missions toggles off like any other filter.
        val onMap = phoneLibraryOnMapState(state.items, host.mapState)
        LibraryGpxGrouping(browse, onBrowse, onMap, missionsAvailable = true)
        if (state.searchOpen) LibrarySearch(browse.query) { onBrowse(browse.copy(query = it)) }
        LazyColumn(
            Modifier.fillMaxSize().testTag("library-mission-list"),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (rows.isEmpty()) {
                val message = if (query.isEmpty()) R.string.library_no_mission_routes else R.string.library_empty_title
                item(key = "empty") { Text(stringResource(message)) }
            }
            // Opening a mission folder browses it like any other folder; Back returns to the Routes list.
            libraryFolderRows(rows, host) { folder ->
                onBrowse(PhoneLibraryBrowseState(folderId = folder.id, offlineSection = browse.offlineSection))
            }
        }
    }
}
