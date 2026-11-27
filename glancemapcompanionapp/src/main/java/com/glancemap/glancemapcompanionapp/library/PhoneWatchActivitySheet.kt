package com.glancemap.glancemapcompanionapp.library

import android.text.format.DateUtils
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material.icons.filled.WatchOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.shared.transfer.WatchActivityEntry

@Composable
internal fun watchActivitySheetContent(sync: PhoneLibraryWatchSync) {
    val state = sync.state
    val rows = state.rows
    val watch = state.selectedWatch
    val selectable = rows.filter(WatchActivityRow::importable)
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    // Each watch's first list ticks this week's recordings; older ones stay unticked so old tests do not come over.
    LaunchedEffect(state.listedAtMillis, watch?.id) {
        val id = watch?.id
        if (id != null && id !in ticked && state.listedAtMillis != null) {
            ticked = ticked + id
            selected = selected + selectable.filter { it.entry.isRecent(state.listedAtMillis) }.map { it.entry.sha256 }
        }
    }
    val chosen = selectable.filter { it.entry.sha256 in selected }.map(WatchActivityRow::entry)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding()) {
        watchActivitySheetHeader(state, sync.onRefresh)
        if (state.watches.size > 1) watchActivityWatchChips(state, sync.onSelectWatch)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            watchActivityRows(rows, state.listedAtMillis, selected) { sha, on ->
                selected = if (on) selected + sha else selected - sha
            }
            if (selectable.isNotEmpty()) {
                item(key = "select-all") {
                    TextButton(onClick = { selected = selected + selectable.map { it.entry.sha256 } }) {
                        Text(stringResource(R.string.library_select_all))
                    }
                }
            }
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
        watchActivityAutoRow(state.autoImport, everyWatch = state.watches.size > 1, sync.onAutoImport)
        if (watch != null && chosen.isNotEmpty()) {
            Button(
                onClick = {
                    sync.onImport(watch.id, chosen)
                    selected = selected - chosen.map(WatchActivityEntry::sha256).toSet()
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("watch-activity-import"),
            ) { Text(pluralStringResource(R.plurals.watch_activity_sync_import, chosen.size, chosen.size)) }
        } else {
            OutlinedButton(onClick = sync.onClose, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(stringResource(R.string.common_action_close))
            }
        }
    }
}

@Composable
private fun watchActivitySheetHeader(
    state: WatchActivitySyncUiState,
    onRefresh: () -> Unit,
) {
    val loading = state.status == WatchActivityListStatus.LOADING
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Watch, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(R.string.watch_activity_sync_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh, enabled = !loading, modifier = Modifier.testTag("watch-activity-refresh")) {
            Icon(Icons.Filled.Refresh, stringResource(R.string.watch_activity_sync_refresh))
        }
    }
    watchActivityStatusLine(state)
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 4.dp))
}

@Composable
private fun watchActivityStatusLine(state: WatchActivitySyncUiState) {
    val context = LocalContext.current
    val lastList =
        state.listedAtMillis?.let {
            stringResource(
                R.string.watch_activity_sync_last_list,
                DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_TIME),
            )
        }
    val text =
        when (state.status) {
            WatchActivityListStatus.IDLE, WatchActivityListStatus.LOADING ->
                if (state.listedAtMillis == null) stringResource(R.string.watch_activity_sync_loading) else null
            WatchActivityListStatus.NO_WATCH ->
                listOfNotNull(stringResource(R.string.watch_activity_sync_no_watch), lastList).joinToString(" · ")
            WatchActivityListStatus.FAILED ->
                listOfNotNull(stringResource(R.string.watch_activity_sync_no_answer), lastList).joinToString(" · ")
            WatchActivityListStatus.READY -> null
        } ?: if (state.rows.isEmpty()) {
            stringResource(R.string.watch_activity_sync_empty)
        } else {
            val missing = state.missingCount(state.selectedWatch)
            pluralStringResource(R.plurals.watch_activity_sync_missing, missing, missing)
        }
    val offline = state.status == WatchActivityListStatus.NO_WATCH || state.status == WatchActivityListStatus.FAILED
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        if (offline) {
            Icon(Icons.Filled.WatchOff, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("watch-activity-status"),
        )
    }
}

/** One chip per paired watch, with what it still holds for this phone; shown only with two or more. */
@Composable
private fun watchActivityWatchChips(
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

private fun LazyListScope.watchActivityRows(
    rows: List<WatchActivityRow>,
    listedAtMillis: Long?,
    selected: Set<String>,
    onSelect: (String, Boolean) -> Unit,
) {
    val (recent, older) = rows.partition { it.entry.isRecent(listedAtMillis) }
    listOf(R.string.watch_activity_sync_this_week to recent, R.string.watch_activity_sync_older to older)
        .filter { it.second.isNotEmpty() }
        .forEach { (label, group) ->
            item(key = "group-$label") {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            items(group, key = { it.entry.sha256 }) { row ->
                watchActivityRow(row, row.entry.sha256 in selected) { onSelect(row.entry.sha256, it) }
            }
        }
}

@Composable
private fun watchActivityRow(
    row: WatchActivityRow,
    selected: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val selectable = row.status == WatchActivityRowStatus.MISSING || row.status == WatchActivityRowStatus.FAILED
    Card(
        onClick = { onSelect(!selected) },
        enabled = selectable,
        colors =
            if (selected) {
                CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
            } else {
                libraryRowColors()
            },
        border = libraryRowBorder(selected),
        modifier = Modifier.fillMaxWidth().testTag("watch-activity-${row.entry.sha256}"),
    ) {
        Row(Modifier.padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            watchActivityRowLead(row.status, selected, onSelect)
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                Text(
                    watchActivityTitle(row.entry),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    watchActivityDetail(row),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        if (row.status == WatchActivityRowStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        }
    }
}

@Composable
private fun watchActivityRowLead(
    status: WatchActivityRowStatus,
    selected: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    when (status) {
        WatchActivityRowStatus.IMPORTING ->
            CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.dp)
        WatchActivityRowStatus.ADDED ->
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(12.dp).size(24.dp),
            )
        else -> Checkbox(checked = selected, onCheckedChange = onSelect)
    }
}

@Composable
private fun watchActivityTitle(entry: WatchActivityEntry): String {
    val date =
        DateUtils.formatDateTime(
            LocalContext.current,
            entry.recordedAtEpochMillis,
            DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL,
        )
    val name = entry.title ?: entry.fileName.removeSuffix(".gpx")
    return "$date · $name"
}

@Composable
private fun watchActivityDetail(row: WatchActivityRow): String =
    when (row.status) {
        WatchActivityRowStatus.IMPORTING -> stringResource(R.string.watch_activity_sync_importing)
        WatchActivityRowStatus.ADDED -> stringResource(R.string.watch_activity_sync_added)
        WatchActivityRowStatus.FAILED -> stringResource(R.string.watch_activity_sync_not_arrived)
        WatchActivityRowStatus.MISSING -> {
            val km = (row.entry.distanceMeters ?: 0.0) / METERS_PER_KM
            row.entry.durationSeconds?.takeIf { it > 0.0 }?.let {
                stringResource(R.string.watch_activity_sync_summary, km, libraryCompactDuration(it))
            } ?: stringResource(R.string.watch_activity_sync_distance, km)
        }
    }

@Composable
private fun watchActivityAutoRow(
    enabled: Boolean,
    everyWatch: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.watch_activity_sync_auto), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    if (everyWatch) R.string.watch_activity_sync_auto_detail_watches else R.string.watch_activity_sync_auto_detail,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = enabled, onCheckedChange = onChange, modifier = Modifier.testTag("watch-activity-auto"))
    }
}

/** Within a week of the last list; before any list, everything counts as recent. */
private fun WatchActivityEntry.isRecent(listedAtMillis: Long?): Boolean {
    val since = listedAtMillis?.minus(RECENT_WINDOW_MS) ?: return true
    return recordedAtEpochMillis >= since
}

private const val METERS_PER_KM = 1000.0
private const val RECENT_WINDOW_MS = 7L * 24 * 60 * 60 * 1000
