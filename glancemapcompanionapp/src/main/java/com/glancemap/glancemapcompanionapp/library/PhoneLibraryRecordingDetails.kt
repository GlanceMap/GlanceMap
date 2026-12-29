package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.routes.climbAndDescent

/**
 * Whether the details show this GPX as a recording. A GPX received from the watch has no [gpxKind]; its own file
 * tells, once its figures are read.
 */
internal fun PhoneLibraryItem.showsAsRecording(): Boolean =
    if (this is PhoneLibraryItem.ReceivedGpx) {
        summary?.estimated == false
    } else {
        gpxKind() == PhoneLibraryGpxKind.RECORDING
    }

/** A recording's real time, named as recorded so it never reads like a plan, over its distance and climb. */
@Composable
internal fun LibraryRecordingSummary(stats: LibraryRouteStats) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        stats.durationSeconds?.let { seconds ->
            Text(
                stringResource(R.string.library_route_recorded_time, libraryCompactDuration(seconds)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.testTag("library-details-recorded-time"),
            )
        }
        LibraryDetailsSummary(
            stringResource(
                R.string.library_route_summary,
                libraryDistance(stats.distanceMeters),
                climbAndDescent(stats.ascentMeters?.toDouble(), stats.descentMeters?.toDouble()),
            ),
        )
    }
}

/**
 * "Activity: Hike" on a recording. It was already done as one or the other, so this is a small line to correct a
 * wrong type, not the Hike | Bike switch that re-times a planned route.
 */
@Composable
internal fun LibraryRecordingActivity(
    item: PhoneLibraryItem,
    organization: PhoneLibraryOrganization,
    actions: PhoneLibraryOrganizationActions,
) {
    val current = organization.entry(item).activity ?: PhoneLibraryActivity.HIKE
    var choosing by remember(item.key) { mutableStateOf(false) }
    Box {
        Row(
            Modifier
                .clickable(enabled = actions.enabled, role = Role.DropdownList) { choosing = true }
                .heightIn(min = 48.dp)
                .testTag("library-recording-activity"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.library_recording_activity, stringResource(current.label)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            PhoneLibraryActivity.entries.forEach { activity ->
                DropdownMenuItem(
                    text = { Text(stringResource(activity.label)) },
                    leadingIcon = {
                        if (activity == current) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    onClick = {
                        choosing = false
                        if (activity != current) actions.onActivity(item, activity)
                    },
                    modifier =
                        Modifier.testTag("library-recording-activity-${activity.name}").semantics {
                            role = Role.RadioButton
                            selected = activity == current
                        },
                )
            }
        }
    }
}
