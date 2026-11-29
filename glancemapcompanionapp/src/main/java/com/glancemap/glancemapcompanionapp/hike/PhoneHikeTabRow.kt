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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * The Hike panel's first row: one tab per open hike (Today's hike first, starred), each closable, a "+" menu
 * that decides whether a route opens as Today's hike or in a new tab, and a three-dot menu for the open tabs,
 * in the same place as the Library's list menu.
 */
@Suppress("FunctionNaming")
@Composable
internal fun PhoneHikeTabRow(
    controller: PhoneHikeViewModel,
    actions: PhoneHikeTabActions,
) {
    val ui by controller.state.collectAsState()
    val data = ui.data
    val ids = data.openRouteIds
    val list = rememberLazyListState()
    val missionTitle = data.missionTitle?.takeIf { data.missionAdventureId != null }
    // The Mission tab, when open, is the first item of the row.
    val leading = if (missionTitle == null) 0 else 1
    val routeIndex = ids.indexOf(data.selectedId)
    val selectedIndex =
        when {
            data.missionSelected -> 0
            routeIndex < 0 -> routeIndex
            else -> routeIndex + leading
        }
    LaunchedEffect(selectedIndex, ids.size, leading) {
        if (selectedIndex >= 0) list.animateScrollToItem(selectedIndex)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (ids.isEmpty() && missionTitle == null) {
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
                if (missionTitle != null) {
                    item(key = "mission") {
                        HikeTab(
                            TabInfo(missionTitle, today = false, selected = data.missionSelected, mission = true),
                            onSelect = controller::selectMission,
                            onClose = controller::closeMission,
                            tag = "hike-mission-tab",
                        )
                    }
                }
                items(ids, key = { it }) { id ->
                    val today = id == data.todayId
                    HikeTab(
                        TabInfo(data.tabTitle(id), today, id == data.selectedId),
                        onSelect = { if (today) controller.selectToday() else controller.selectPreviewTab(id) },
                        onClose = { controller.requestCloseTab(id) },
                        tag = if (today) "hike-today-tab" else "hike-route-tab-$id",
                    )
                }
            }
        }
        AddMenu(actions)
        if (ids.isNotEmpty()) TabOptionsMenu(onCloseAll = controller::requestCloseAllTabs)
    }
}

private data class TabInfo(
    val title: String,
    val today: Boolean,
    val selected: Boolean,
    val mission: Boolean = false,
)

@Suppress("FunctionNaming")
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
            Text(info.title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 132.dp))
        },
        leadingIcon =
            when {
                info.today -> {
                    {
                        Icon(
                            Icons.Default.Star,
                            stringResource(R.string.hike_today_badge),
                            Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
                info.mission -> {
                    {
                        Icon(
                            Icons.Default.DateRange,
                            stringResource(R.string.mission_tab_badge),
                            Modifier.size(16.dp),
                        )
                    }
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

@Suppress("FunctionNaming")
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
                text = { Text(stringResource(R.string.hike_open_as_today)) },
                leadingIcon = { Icon(Icons.Default.Star, null) },
                onClick = { choose(actions.onOpenAsToday) },
            )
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
        }
    }
}

/** Actions on the open tabs; sized and placed like the Library's three-dot list menu. */
@Suppress("FunctionNaming")
@Composable
private fun TabOptionsMenu(onCloseAll: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(40.dp).testTag("hike-tabs-options")) {
            Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.hike_tabs_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.hike_close_all_tabs), color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.ClearAll, null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    expanded = false
                    onCloseAll()
                },
                modifier = Modifier.testTag("hike-tabs-close-all"),
            )
        }
    }
}
