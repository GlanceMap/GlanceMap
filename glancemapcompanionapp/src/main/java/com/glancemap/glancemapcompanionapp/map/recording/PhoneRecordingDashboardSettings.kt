package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelColumn
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapSettingPicker
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingDropdown

/**
 * REC settings > Dashboard: the activity whose rows to edit, how the REC panel shows them, then the rows.
 * Each row folds open to change, reorder or remove its metrics; rows reorder by their grip.
 */
@Composable
internal fun PhoneRecordingDashboardSettings(general: MapToolsGeneralState) {
    val controls = rememberPhoneRecordingSettingsControls(general)
    val context = LocalContext.current
    val preferences = remember(context) { PhoneRecordingDashboardPreferences(context) }
    val revision by PhoneRecordingDashboardChanges.revision.collectAsStateWithLifecycle()
    var profile by rememberSaveable(controls.profile) { mutableStateOf(controls.profile) }
    val pages = remember(profile, revision) { preferences.load(profile) }
    val showMode = remember(revision) { preferences.loadShowMode() }
    var openRow by rememberSaveable(profile) { mutableIntStateOf(-1) }
    var addingRow by rememberSaveable(profile) { mutableStateOf(false) }
    val save: (List<List<String>>) -> Unit = { preferences.save(profile, it) }
    MapToolPanelColumn(verticalSpacing = 8.dp) {
        PhoneDashboardActivityAndShowPickers(profile, showMode, { profile = it }, preferences::saveShowMode)
        PhoneReorderableColumn(
            count = pages.size,
            onMove = { from, to ->
                save(pages.movedItem(from, to))
                openRow = -1
            },
        ) { row, grip ->
            PhoneDashboardRowCard(
                row = PhoneDashboardEditedRow(row, pages, profile),
                open = row == openRow,
                grip = grip,
                onToggle = { openRow = if (openRow == row) -1 else row },
                onPagesChanged = save,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (pages.size < MAX_PHONE_DASHBOARD_ROWS) {
                OutlinedButton(onClick = { addingRow = true }) {
                    Text(stringResource(R.string.phone_rec_dashboard_add))
                }
            }
            OutlinedButton(onClick = {
                preferences.reset(profile)
                openRow = -1
            }) { Text(stringResource(R.string.phone_rec_dashboard_reset)) }
        }
        Text(
            stringResource(R.string.phone_rec_dashboard_limits),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (addingRow) {
        PhoneDashboardNewRowDialog(
            pages = pages,
            options = phoneDashboardMetricOptions(profile),
            onAdd = {
                save(it)
                openRow = pages.size
                addingRow = false
            },
            onDismiss = { addingRow = false },
        )
    }
}

/** One row being edited, with the whole layout it belongs to and the activity it is for. */
private data class PhoneDashboardEditedRow(
    val index: Int,
    val pages: List<List<String>>,
    val profile: PhoneActivityProfile,
) {
    val metrics: List<PhoneDashboardMetric>
        get() = pages[index].map { name -> PhoneDashboardMetric.entries.first { it.name == name } }
}

@Composable
private fun PhoneDashboardActivityAndShowPickers(
    profile: PhoneActivityProfile,
    showMode: PhoneDashboardShowMode,
    onProfileChanged: (PhoneActivityProfile) -> Unit,
    onShowModeChanged: (PhoneDashboardShowMode) -> Unit,
) {
    val hike = stringResource(R.string.map_tools_settings_activity_hike)
    val bike = stringResource(R.string.map_tools_settings_activity_bike)
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_rec_settings_activity),
        selectedLabel = if (profile == PhoneActivityProfile.BIKE) bike else hike,
        options = listOf(PhoneActivityProfile.HIKE to hike, PhoneActivityProfile.BIKE to bike),
        onSelect = onProfileChanged,
    )
    val all = stringResource(R.string.phone_rec_dashboard_all)
    val one = stringResource(R.string.phone_rec_dashboard_one)
    MapToolsMapSettingPicker(
        label = stringResource(R.string.phone_rec_dashboard_show),
        selectedLabel = if (showMode == PhoneDashboardShowMode.ONE) one else all,
        options = listOf(PhoneDashboardShowMode.ALL to all, PhoneDashboardShowMode.ONE to one),
        onSelect = onShowModeChanged,
    )
}

/** A row's card: grip, layout preview and metric names; open, it edits the row. */
@Composable
private fun PhoneDashboardRowCard(
    row: PhoneDashboardEditedRow,
    open: Boolean,
    grip: Modifier,
    onToggle: () -> Unit,
    onPagesChanged: (List<List<String>>) -> Unit,
) {
    val names = row.metrics.map { stringResource(it.label) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth().testTag("dashboard-row-${row.index}"),
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Filled.DragHandle, contentDescription = null, modifier = grip.padding(4.dp))
                PhoneDashboardRowLayoutPreview(row.metrics.size)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.phone_rec_dashboard_row, row.index + 1))
                    Text(
                        names.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
            }
            if (open) PhoneDashboardRowEditor(row, onPagesChanged)
        }
    }
}

/** The open row: its layout, a preview at the size it records, then its metrics to change or reorder. */
@Composable
private fun PhoneDashboardRowEditor(
    row: PhoneDashboardEditedRow,
    onPagesChanged: (List<List<String>>) -> Unit,
) {
    val metrics = row.metrics
    val metricOptions = phoneDashboardMetricOptions(row.profile)
    PhoneDashboardLayoutTiles(metrics.size) { count ->
        onPagesChanged(resizePhoneDashboardRow(row.pages, row.index, count, metricOptions))
    }
    PhoneRecordingDashboardRow(metrics.map { PhoneActivityMetric(it.label, "—") })
    val options = metricOptions.map { it.name to stringResource(it.label) }
    PhoneReorderableColumn(
        count = metrics.size,
        spacing = 4.dp,
        onMove = { from, to -> onPagesChanged(movePhoneDashboardMetric(row.pages, row.index, from, to)) },
    ) { slot, grip ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.DragHandle, contentDescription = null, modifier = grip.padding(8.dp))
            Box(Modifier.weight(1f)) {
                MapToolsSettingDropdown(
                    text = stringResource(metrics[slot].label),
                    options = options,
                    onSelect = { onPagesChanged(changePhoneDashboardMetric(row.pages, row.index, slot, it)) },
                )
            }
        }
    }
    if (row.pages.size > 1) {
        OutlinedButton(onClick = { onPagesChanged(removePhoneDashboardPage(row.pages, row.index)) }) {
            Text(stringResource(R.string.phone_rec_dashboard_delete))
        }
    }
}
