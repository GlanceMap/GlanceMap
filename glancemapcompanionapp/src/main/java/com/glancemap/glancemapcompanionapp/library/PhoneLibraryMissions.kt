package com.glancemap.glancemapcompanionapp.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.MissionAdventure
import com.glancemap.glancemapcompanionapp.routes.MissionPlanDay
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.missionLibraryStages

internal data class PhoneLibraryMissions(
    val adventures: List<MissionAdventure>,
    val days: List<MissionPlanDay>,
    val routes: List<RouteLibraryRoute>,
    val onOpenDay: (MissionPlanDay, RouteLibraryRoute) -> Unit,
)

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

@Composable
internal fun LibraryMissionRoutes(
    missions: PhoneLibraryMissions,
    searchOpen: Boolean,
    browse: PhoneLibraryBrowseState,
    onMap: PhoneLibraryOnMapState,
    onBrowse: (PhoneLibraryBrowseState) -> Unit,
) {
    var folderId by rememberSaveable { mutableStateOf<String?>(null) }
    val routes = remember(missions.routes) { missions.routes.associateBy(RouteLibraryRoute::id) }
    val stages =
        remember(missions.days, missions.adventures, routes) {
            missionLibraryStages(missions.days, missions.adventures, routes.keys)
        }
    val folder = missions.adventures.firstOrNull { it.id == folderId && it.id in stages }
    val query = browse.query.trim()
    BackHandler(enabled = folder != null) { folderId = null }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The same chip row as the file list, so Missions toggles off like any other filter.
        LibraryGpxGrouping(browse, onBrowse, onMap, missionsAvailable = true)
        if (searchOpen) LibrarySearch(browse.query) { onBrowse(browse.copy(query = it)) }
        LazyColumn(Modifier.fillMaxSize().testTag("library-mission-list")) {
            if (folder == null) {
                libraryMissionFolders(missions.adventures, stages, routes, query) { folderId = it }
            } else {
                val matchingDays =
                    stages.getValue(folder.id).filter {
                        folder.name.contains(query, ignoreCase = true) || it.matches(query, routes)
                    }
                libraryMissionDays(folder, matchingDays, routes, missions.onOpenDay) {
                    folderId = null
                }
            }
        }
    }
}

private fun LazyListScope.libraryMissionFolders(
    adventures: List<MissionAdventure>,
    stages: Map<String, List<MissionPlanDay>>,
    routes: Map<String, RouteLibraryRoute>,
    query: String,
    onOpenFolder: (String) -> Unit,
) {
    val visible =
        adventures.filter { adventure ->
            val days = stages[adventure.id].orEmpty()
            val matchesQuery =
                adventure.name.contains(query, ignoreCase = true) ||
                    days.any { it.matches(query, routes) }
            days.isNotEmpty() && matchesQuery
        }
    if (visible.isEmpty()) {
        val message = if (query.isEmpty()) R.string.library_no_mission_routes else R.string.library_empty_title
        item { Text(stringResource(message)) }
    }
    items(visible, key = MissionAdventure::id) { adventure ->
        ListItem(
            headlineContent = { Text(adventure.name) },
            leadingContent = { Icon(Icons.Filled.Folder, contentDescription = null) },
            modifier = Modifier.testTag("library-mission-${adventure.id}").clickable { onOpenFolder(adventure.id) },
        )
    }
}

private fun LazyListScope.libraryMissionDays(
    folder: MissionAdventure,
    days: List<MissionPlanDay>,
    routes: Map<String, RouteLibraryRoute>,
    onOpenDay: (MissionPlanDay, RouteLibraryRoute) -> Unit,
    onBack: () -> Unit,
) {
    item(key = "mission-folder-header") {
        TextButton(onClick = onBack) { Text(stringResource(R.string.common_action_back)) }
        Text(folder.name)
    }
    if (days.isEmpty()) item { Text(stringResource(R.string.library_empty_title)) }
    items(days, key = MissionPlanDay::id) { day ->
        val route = routes.getValue(requireNotNull(day.routeId))
        val title = day.name ?: route.displayName
        ListItem(
            headlineContent = { Text(stringResource(R.string.library_mission_day, day.dayNumber, title)) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .testTag("library-mission-day-${day.id}")
                    .clickable { onOpenDay(day, route) },
        )
    }
}

private fun MissionPlanDay.matches(
    query: String,
    routes: Map<String, RouteLibraryRoute>,
): Boolean =
    name?.contains(query, ignoreCase = true) == true ||
        routes[routeId]?.displayName?.contains(query, ignoreCase = true) == true
