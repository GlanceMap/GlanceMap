package com.glancemap.glancemapcompanionapp.hike

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.discovery.TrailPlaceWay
import com.glancemap.glancemapcompanionapp.discovery.TrailTabCount
import com.glancemap.glancemapcompanionapp.discovery.trailTabCount

/**
 * The Hike panel's first row: one tab per open activity (the Active one first, marked with a green navigation
 * arrow), each closable, a "+" menu that opens a route in a new tab or imports one, and a three-dot menu, always
 * shown in the same place as the Library's list menu: another place for Find trails, the open trip's GPX and
 * checkpoints on the map, and Close all tabs.
 */
@Composable
internal fun PhoneHikeTabRow(
    controller: PhoneHikeViewModel,
    actions: PhoneHikeTabActions,
) {
    val ui by controller.state.collectAsStateWithLifecycle()
    val data = ui.data
    val ids = data.openRouteIds
    val list = rememberLazyListState()
    val tripTitle = data.tripTitle?.takeIf { data.tripId != null }
    // The Trip tab and then Find trails, when open, are the first items of the row.
    val trailsIndex = if (tripTitle == null) 0 else 1
    val leading = trailsIndex + if (data.trailsOpen) 1 else 0
    val routeIndex = ids.indexOf(data.selectedId)
    val selectedIndex =
        when {
            data.tripSelected -> 0
            data.trailsSelected -> trailsIndex
            routeIndex < 0 -> routeIndex
            else -> routeIndex + leading
        }
    // A jump, not animateScrollToItem: that one can crash inside Compose while the row is changing
    // ("entered drag with non-zero pending scroll", seen on a Galaxy S8 Active when Find trails opened).
    LaunchedEffect(selectedIndex, ids.size, leading) {
        if (selectedIndex >= 0) list.scrollToItem(selectedIndex)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (ids.isEmpty() && leading == 0) {
            Text(
                stringResource(R.string.hike_no_tabs),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            LazyRow(
                state = list,
                modifier = Modifier.weight(1f).testTag("hike-tabs"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                specialTabs(data, controller)
                items(ids, key = { it }) { id ->
                    val active = id == data.activeId
                    HikeTab(
                        TabInfo(phoneHikeTabLabel(data, id), active, id == data.selectedId),
                        onSelect = { controller.selectTab(id) },
                        onClose = { controller.requestCloseTab(id) },
                        tag = if (active) "hike-active-tab" else "hike-route-tab-$id",
                    )
                }
            }
        }
        AddMenu(actions)
        TabOptionsMenu(controller, actions.tripOnMap)
    }
}

private fun LazyListScope.specialTabs(
    data: PhoneHikeWorkspaceData,
    controller: PhoneHikeViewModel,
) {
    val tripTitle = data.tripTitle?.takeIf { data.tripId != null }
    if (tripTitle != null) {
        item(key = "trip") {
            HikeTab(
                TabInfo(tripTitle, active = false, selected = data.tripSelected, kind = TabKind.TRIP),
                onSelect = controller::selectTrip,
                onClose = controller::closeTrip,
                tag = "hike-trip-tab",
            )
        }
    }
    if (data.trailsOpen) {
        item(key = "trails") {
            val title = stringResource(R.string.trails_title)
            HikeTab(
                TabInfo(
                    title,
                    active = false,
                    selected = data.trailsSelected,
                    kind = TabKind.TRAILS,
                    count = if (data.trailsSelected) trailTabCount() else null,
                ),
                onSelect = controller::openTrails,
                onClose = controller::closeTrails,
                tag = "hike-trails-tab",
            )
        }
    }
}

private enum class TabKind { ROUTE, TRIP, TRAILS }

private data class TabInfo(
    val title: String,
    val active: Boolean,
    val selected: Boolean,
    val kind: TabKind = TabKind.ROUTE,
    val count: TrailTabCount? = null,
)

@Composable
private fun HikeTab(
    info: TabInfo,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    tag: String,
) {
    FilterChip(
        selected = info.selected,
        onClick = onSelect,
        label = {
            Row {
                Text(info.title, Modifier.widthIn(max = 132.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                info.count?.let { count ->
                    val spoken = Modifier.semantics { contentDescription = count.description }
                    Text(" · ${count.text}", spoken, maxLines = 1)
                }
            }
        },
        leadingIcon =
            when {
                info.active -> {
                    {
                        Icon(
                            Icons.Default.Navigation,
                            stringResource(R.string.hike_active_badge),
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                info.kind == TabKind.TRIP -> {
                    {
                        Icon(
                            Icons.Default.EditCalendar,
                            stringResource(R.string.trip_tab_badge),
                            Modifier.size(16.dp),
                        )
                    }
                }
                info.kind == TabKind.TRAILS -> {
                    { Icon(Icons.Default.Signpost, contentDescription = null, Modifier.size(16.dp)) }
                }
                else -> null
            },
        trailingIcon = {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.hike_close_tab),
                modifier = Modifier.size(18.dp).clickable(onClick = onClose).testTag("$tag-close"),
            )
        },
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun AddMenu(actions: PhoneHikeTabActions) {
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) actions.onImport(uri)
        }
    var expanded by remember { mutableStateOf(false) }
    val choose = { action: () -> Unit ->
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("hike-tabs-add")) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.hike_tabs_menu))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_open_new_tab)) },
                leadingIcon = { Icon(Icons.Default.Tab, null) },
                onClick = { choose(actions.onOpenNewTab) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.library_import_from_storage)) },
                leadingIcon = { Icon(Icons.Default.UploadFile, null) },
                enabled = !actions.importing,
                onClick = { choose { launcher.launch(arrayOf("*/*")) } },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.trails_title)) },
                leadingIcon = { Icon(Icons.Default.Signpost, null) },
                onClick = { choose(actions.onFindTrails) },
                modifier = Modifier.testTag("hike-tabs-find-trails"),
            )
        }
    }
}

/** The open activity's state, read here so the tab row stays short. */
@Composable
private fun TabOptionsMenu(
    controller: PhoneHikeViewModel,
    tripOnMap: PhoneHikeMapToggle?,
) {
    val ui by controller.state.collectAsStateWithLifecycle()
    val trails: FindTrailsViewModel = viewModel(factory = FindTrailsViewModel.Factory)
    PhoneHikeTabOptionsMenu(
        PhoneHikeTabOptions(
            findPlace = ui.data.findPlaceOption(trails.placePick::ask),
            tripOnMap = tripOnMap,
            canCloseAll = ui.data.openRouteIds.isNotEmpty(),
            onCloseAll = controller::requestCloseAllTabs,
        ),
    )
}

internal class PhoneHikeTabOptions(
    /** Set while Find trails is the selected tab: looks for trails around another place. */
    val findPlace: ((TrailPlaceWay) -> Unit)?,
    val tripOnMap: PhoneHikeMapToggle?,
    val canCloseAll: Boolean,
    val onCloseAll: () -> Unit,
)

/** Actions on the open activity and tabs; sized and placed like the Library's three-dot list menu. */
@Composable
internal fun PhoneHikeTabOptionsMenu(options: PhoneHikeTabOptions) {
    var expanded by remember { mutableStateOf(false) }
    val choose = { action: () -> Unit ->
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(40.dp).testTag("hike-tabs-options")) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.hike_tabs_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.tripOnMap?.let { toggle ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.hike_trip_on_map)) },
                    leadingIcon = {
                        Icon(if (toggle.shown) Icons.Default.Visibility else Icons.Default.VisibilityOff, null)
                    },
                    trailingIcon = { if (toggle.shown) Icon(Icons.Default.Check, null) },
                    onClick = { choose(toggle.onToggle) },
                    modifier =
                        Modifier.testTag("hike-trip-on-map").semantics {
                            toggleableState = ToggleableState(toggle.shown)
                        },
                )
            }
            options.findPlace?.let { find ->
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.trails_action_search)) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    onClick = { choose { find(TrailPlaceWay.SEARCH) } },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.trails_action_pick)) },
                    leadingIcon = { Icon(Icons.Default.Place, null) },
                    onClick = { choose { find(TrailPlaceWay.PICK) } },
                )
            }
            if (options.tripOnMap != null || options.findPlace != null) HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_close_all_tabs), color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.ClearAll, null, tint = MaterialTheme.colorScheme.error) },
                enabled = options.canCloseAll,
                onClick = { choose(options.onCloseAll) },
                modifier = Modifier.testTag("hike-tabs-close-all"),
            )
        }
    }
}
