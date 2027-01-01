package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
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
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.icon
import com.glancemap.glancemapcompanionapp.routes.Trip
import com.glancemap.glancemapcompanionapp.routes.TripLibraryFolders

/** The trips and the Library folders each one made, keyed by trip id. */
internal data class PhoneLibraryTrips(
    val trips: List<Trip>,
    val folders: Map<String, TripLibraryFolders>,
)

/**
 * The folders trips made in [category], in trip order. A folder the user deleted or moved to another tab is
 * left out; [query] keeps folders whose name or trip name contains it.
 */
internal fun PhoneLibraryTrips.libraryFolders(
    organization: PhoneLibraryOrganization,
    category: PhoneLibraryFilter,
    query: String = "",
): List<PhoneLibraryFolder> =
    trips
        .mapNotNull { trip ->
            val linked = folders[trip.id] ?: return@mapNotNull null
            val id = if (category == PhoneLibraryFilter.POIS) linked.poiFolderId else linked.routeFolderId
            id?.let(organization::folder)?.takeIf { folder ->
                folder.category == category &&
                    (
                        trip.name.contains(query, ignoreCase = true) ||
                            folder.name.contains(query, ignoreCase = true)
                    )
            }
        }.distinctBy(PhoneLibraryFolder::id)

/** The trip that made [folderId], as its route folder or its POI folder. */
internal fun PhoneLibraryTrips.tripFor(folderId: String): Trip? =
    trips.firstOrNull { trip ->
        val linked = folders[trip.id]
        linked != null && (linked.routeFolderId == folderId || linked.poiFolderId == folderId)
    }

/** On a folder a trip made: opens that trip in Activity, as Open in Activity does for a route. */
@Composable
internal fun LibraryFolderOpenTripItem(
    folderId: String,
    actions: PhoneLibraryActions,
    onClose: () -> Unit,
) {
    val open = actions.onOpenTrip ?: return
    val trip = actions.trips?.tripFor(folderId) ?: return
    DropdownMenuItem(
        text = { Text(stringResource(R.string.library_open_in_activity)) },
        leadingIcon = { Icon(MapTool.HIKE.icon(), contentDescription = null) },
        onClick = {
            onClose()
            open(trip)
        },
        modifier = Modifier.testTag("library-folder-open-activity"),
    )
}

/** The trips' POI folders above the checkpoints; [rows] draws them as ordinary Library folder rows. */
@Immutable
internal class PhoneLibraryTripPoiFolders(
    val isEmpty: Boolean,
    val rows: @Composable () -> Unit,
)

internal fun phoneLibraryTripPoiFolders(
    trips: PhoneLibraryTrips?,
    host: PhoneLibraryFolderRowHost,
    onOpen: (PhoneLibraryFolder) -> Unit,
): PhoneLibraryTripPoiFolders {
    val folders = trips?.libraryFolders(host.state.organization, PhoneLibraryFilter.POIS).orEmpty()
    val rows = phoneLibraryFolderRows(folders, host.state, host.state.items, host.actions)
    return PhoneLibraryTripPoiFolders(rows.isEmpty()) {
        rows.forEach { row ->
            LibraryFolderRow(row, host.mapState, host.mapActions, host.actions) { onOpen(row.folder) }
        }
    }
}

@Composable
internal fun LibraryTripsChip(
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(R.string.library_trips)) },
        modifier = Modifier.testTag("library-trips"),
    )
}

/** The Trips chip's list: each trip's route folder, drawn, toggled and opened like any other folder. */
@Composable
internal fun LibraryTripRoutes(
    trips: PhoneLibraryTrips,
    host: PhoneLibraryFolderRowHost,
    browse: PhoneLibraryBrowseState,
    onWatchCount: Int,
    onBrowse: (PhoneLibraryBrowseState) -> Unit,
) {
    val state = host.state
    val query = browse.query.trim()
    val folders = trips.libraryFolders(state.organization, PhoneLibraryFilter.GPX, query)
    val rows = phoneLibraryFolderRows(folders, state, state.items, host.actions)
    Column(Modifier.fillMaxSize()) {
        // The same chip row as the file list, so Trips toggles off like any other filter.
        val onMap = phoneLibraryOnMapState(state.items, host.mapState)
        LibraryGpxGrouping(browse, onBrowse, onMap, onWatchCount, tripsAvailable = true)
        if (state.searchOpen) LibrarySearch(browse.query) { onBrowse(browse.copy(query = it)) }
        LazyColumn(
            Modifier.fillMaxSize().testTag("library-trip-list"),
            // The chips keep 8 dp free below them already.
            contentPadding = PaddingValues(top = if (state.searchOpen) LIBRARY_ROW_GAP else 0.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(LIBRARY_ROW_GAP),
        ) {
            if (rows.isEmpty()) {
                val message = if (query.isEmpty()) R.string.library_no_trip_routes else R.string.library_empty_title
                item(key = "empty") { Text(stringResource(message)) }
            }
            // Opening a trip folder browses it like any other folder; Back returns to the Routes list.
            libraryFolderRows(rows, host) { folder ->
                onBrowse(PhoneLibraryBrowseState(folderId = folder.id, offlineSection = browse.offlineSection))
            }
        }
    }
}
