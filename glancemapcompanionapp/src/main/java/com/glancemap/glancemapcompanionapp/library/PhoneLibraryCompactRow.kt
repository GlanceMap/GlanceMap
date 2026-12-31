package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

private val LIBRARY_ROW_BUTTON_SIZE = 48.dp
private val LIBRARY_ROW_HEIGHT = 52.dp

/** Between two rows of a Library list. The user chose 6 dp here, tighter than the 8 dp of other lists. */
internal val LIBRARY_ROW_GAP = 6.dp

/**
 * For a filter chip row in a Library list, and for the item just above one: leaves out the list's own gap below it.
 * Chips are drawn 32 dp high in a 48 dp touch area, so 8 dp stay free above and below them without it.
 */
internal fun Modifier.withoutLibraryRowGapBelow(): Modifier =
    layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, (placeable.height - LIBRARY_ROW_GAP.roundToPx()).coerceAtLeast(0)) {
            placeable.place(0, 0)
        }
    }

/** The content of a Library list row: routes, POI files, categories and POIs, folders and offline maps. */
internal fun Modifier.libraryRowContent(): Modifier {
    val tall = fillMaxWidth().heightIn(min = LIBRARY_ROW_HEIGHT)
    return tall.padding(horizontal = 4.dp, vertical = 2.dp)
}

/**
 * The map toggle leads, Start and the menu trail. The title stays compact while route stats may wrap.
 */
@Composable
internal fun LibraryCompactRow(
    row: PhoneLibraryRowState,
    visibility: PhoneLibraryVisibility?,
    state: MapToolsPanelState,
    actions: MapToolsPanelActions,
    onDetails: () -> Unit,
) {
    val item = row.item
    val guidance by PhoneGuidanceSessionStore.state.collectAsStateWithLifecycle()
    val guided = item.isNavigableGpx() && guidance.session?.trackId == item.key
    val selecting = row.selected != null
    Row(
        Modifier.libraryRowContent(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selecting) {
            Checkbox(
                checked = row.selected == true,
                onCheckedChange = { row.onToggleSelected(item) },
                modifier = Modifier.testTag("library-select-${item.key}"),
            )
        } else if (visibility != null) {
            LibraryVisibilitySwitch(row, visibility, state, actions)
        } else {
            Box(Modifier.size(LIBRARY_ROW_BUTTON_SIZE), contentAlignment = Alignment.Center) {
                Icon(item.icon(row.organization), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (row.onWatch) LibraryOnWatchIcon(item)
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            LibraryCompactDetails(row, visibility, !state.gpx.sourcesReady)
        }
        if (!selecting) {
            if (guided) {
                LibraryGuidanceControls(paused = guidance.paused)
            } else if (item.isNavigableGpx()) {
                LibraryStartButton(row) {
                    showLibraryItemOnMap(item, visibility, state.gpx.globalVisible, actions)
                }
            }
            LibraryRowTrailing(row, visibility, actions, onDetails)
        }
    }
}

/** The activity icon sits in the stats line; a status that stops the item showing replaces the stats. */
@Composable
private fun LibraryCompactDetails(
    row: PhoneLibraryRowState,
    visibility: PhoneLibraryVisibility?,
    gpxLoading: Boolean,
) {
    val item = row.item
    val status = libraryItemStatus(item, visibility, gpxLoading)
    val routeStats = if (status == null) item.libraryRouteStats() else null
    if (routeStats != null) {
        // Routes: two fixed lines, so distance, time, ascent and descent always sit in the same place.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LibraryRouteStatsLines(
                stats = routeStats,
                activityIcon = visibility?.let { item.icon(row.organization) },
                spokenSummary = libraryItemSummary(item),
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (visibility != null) {
            Icon(
                item.icon(row.organization),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            status?.let { stringResource(it) } ?: libraryItemSummary(item),
            style = MaterialTheme.typography.bodySmall,
            color = if (status != null) MaterialTheme.colorScheme.error else Color.Unspecified,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}

/** Leads the title of a GPX that a paired watch holds, whether it was recorded there or sent to it. */
@Composable
private fun LibraryOnWatchIcon(item: PhoneLibraryItem) {
    Icon(
        Icons.Filled.Watch,
        contentDescription = stringResource(R.string.watch_activity_sync_on_watch),
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(18.dp).testTag("library-on-watch-${item.key}"),
    )
}
