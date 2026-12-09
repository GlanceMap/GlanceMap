package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.icon
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The end of the day sheet: the note's first line, when there is one, then Notes, Open in Activity and Today's
 * activity, then Send day to Watch on a hiking day with its GPX while the watch is used.
 */
@Composable
internal fun TripSheetBottom(
    day: TripPlanDay,
    hasRoute: Boolean,
    selected: Boolean,
    actions: TripDaySheetActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        day.notes?.lineSequence()?.firstOrNull(String::isNotBlank)?.let { line ->
            Row(
                Modifier.fillMaxWidth().clickable(onClick = actions.onDetails).testTag("day-sheet-note"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.Notes,
                    null,
                    Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    line.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            TripSheetAction(Icons.Default.EditNote, stringResource(R.string.day_sheet_notes), actions.onDetails)
            if (hasRoute) {
                TripSheetAction(
                    // The Activity tool's own icon, so both always match.
                    MapTool.HIKE.icon(),
                    stringResource(R.string.day_sheet_open_activity),
                    actions.onOpenHike,
                )
                TripSheetAction(
                    Icons.Default.Star,
                    stringResource(if (selected) R.string.trip_plan_today_2 else R.string.hike_today_badge),
                    actions.onSetToday,
                    enabled = !selected,
                )
            }
        }
        actions.onSendToWatch?.takeIf { hasRoute && !day.isRestDay }?.let { send ->
            FilledTonalButton(
                onClick = send,
                enabled = !actions.preparingTransfer,
                modifier = Modifier.fillMaxWidth().testTag("day-sheet-send-to-watch"),
            ) {
                if (actions.preparingTransfer) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Watch, null, Modifier.size(18.dp))
                }
                Text(stringResource(R.string.day_sheet_send_to_watch), Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun RowScope.TripSheetAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.weight(1f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(icon, contentDescription = null)
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
internal fun TripStopReviewWarning(day: TripPlanDay) {
    if (day.stopReviewRequired) {
        Text(
            stringResource(R.string.stage_review_stay),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

/** Rounds to the nearest 10 kcal: the estimate is not more precise than that. */
internal fun Double.toKcalText(): String = "%,d".format(Locale.getDefault(), (this / 10.0).roundToInt() * 10)
