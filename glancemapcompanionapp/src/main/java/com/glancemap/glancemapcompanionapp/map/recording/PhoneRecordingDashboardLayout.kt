package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/** The layout a new row starts with in the New row popup: two metrics side by side. */
private const val NEW_ROW_METRICS = 2

/** A small sketch of the row's layout: one, two or three blocks across, or two by two. */
@Composable
internal fun PhoneDashboardRowLayoutPreview(
    metricCount: Int,
    color: Color = MaterialTheme.colorScheme.outlineVariant,
) {
    val columns = phoneDashboardRowColumns(metricCount)
    val lines = (metricCount + columns - 1) / columns
    Column(Modifier.width(40.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(lines) {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(columns) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(if (lines == 1) 24.dp else 11.dp)
                            .background(color, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
}

/** A row's layout picker: one big metric, two or three across, or two by two; [count] is the chosen one. */
@Composable
internal fun PhoneDashboardLayoutTiles(
    count: Int,
    onSelect: (Int) -> Unit,
) {
    Text(
        stringResource(R.string.phone_rec_dashboard_layout),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (metrics in 1..MAX_PHONE_DASHBOARD_ROW_METRICS) {
            PhoneDashboardLayoutTile(metrics, metrics == count, Modifier.weight(1f)) { onSelect(metrics) }
        }
    }
}

@Composable
private fun PhoneDashboardLayoutTile(
    metrics: Int,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val description = pluralStringResource(R.plurals.phone_rec_dashboard_layout_metrics, metrics, metrics)
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.secondaryContainer else Color.Transparent,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
        modifier = modifier.testTag("dashboard-layout-$metrics").semantics { contentDescription = description },
    ) {
        Column(
            Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            PhoneDashboardRowLayoutPreview(metrics, if (selected) colors.primary else colors.outlineVariant)
            Text(
                if (metrics == MAX_PHONE_DASHBOARD_ROW_METRICS) "2 × 2" else "$metrics",
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant,
            )
        }
    }
}

/** Add row's popup: the new row's layout first, with the metrics it starts with; Add puts it last. */
@Composable
internal fun PhoneDashboardNewRowDialog(
    pages: List<List<String>>,
    options: List<PhoneDashboardMetric>,
    onAdd: (List<List<String>>) -> Unit,
    onDismiss: () -> Unit,
) {
    var count by rememberSaveable { mutableIntStateOf(NEW_ROW_METRICS) }
    val starts = phoneDashboardRowOf(count, emptyList(), pages, options)
    val names = starts.map { name -> stringResource(PhoneDashboardMetric.entries.first { it.name == name }.label) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.phone_rec_dashboard_new_row)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.phone_rec_dashboard_new_row_hint))
                PhoneDashboardLayoutTiles(count) { count = it }
                Text(
                    stringResource(R.string.phone_rec_dashboard_starts_with, names.joinToString(" · ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAdd(addPhoneDashboardPage(pages, count, options)) },
                modifier = Modifier.testTag("dashboard-new-row-add"),
            ) { Text(stringResource(R.string.phone_rec_dashboard_add)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_cancel)) }
        },
    )
}
