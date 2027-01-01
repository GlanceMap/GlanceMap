package com.glancemap.glancemapcompanionapp.library

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.icon

/**
 * The details of any GPX, planned or recorded: its figures, its activity, its main action, the other actions two to a
 * row, then, for a recording, its full statistics. A planned route has an estimated time that follows its Hike | Bike
 * switch. A recording can be used like any other GPX, but shows the time it was recorded with, and its activity is a
 * small line that only corrects a wrong type.
 */
@Composable
internal fun LibraryGpxDetails(
    item: PhoneLibraryItem,
    actions: PhoneLibraryActions,
    organization: PhoneLibraryOrganization,
    onDismiss: () -> Unit,
) {
    val recording = item.showsAsRecording()
    val recordedStats = if (recording) item.libraryRouteStats() else null
    if (recordedStats == null) {
        LibraryDetailsSummary(libraryItemSummary(item))
    } else {
        LibraryRecordingSummary(recordedStats)
    }
    when (item) {
        is PhoneLibraryItem.FolderGpx -> LibraryDetailsNote(R.string.library_folder_gpx_description)
        is PhoneLibraryItem.ReceivedGpx -> LibraryDetailsNote(R.string.library_received_description)
        else -> Unit
    }
    if (recording) {
        LibraryRecordingActivity(item, organization, actions.organization)
    } else {
        LibraryActivitySetting(item, organization, actions.organization)
    }
    LibraryGpxMainAction(item, actions, onDismiss)
    LibraryGpxActionGrid(libraryGpxSecondaryActions(item, actions, onDismiss))
    LibrarySnapToTrailsButton(item, organization, actions, onDismiss)
    if (recording) LibraryRecordedStatistics(item)
}

@Composable
internal fun LibraryDetailsSummary(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("library-details-summary"),
    )
}

@Composable
private fun LibraryDetailsNote(
    @StringRes text: Int,
) {
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall)
}

/** Open in Activity for a Library GPX, Import for a received one; a folder GPX has none. */
@Composable
private fun LibraryGpxMainAction(
    item: PhoneLibraryItem,
    actions: PhoneLibraryActions,
    onDismiss: () -> Unit,
) {
    val (icon, label, onClick) =
        when (item) {
            is PhoneLibraryItem.Gpx -> {
                val open = actions.onOpenGpxInNewHikeTab ?: return
                Triple(MapTool.HIKE.icon(), R.string.library_open_in_activity) { open(item) }
            }
            is PhoneLibraryItem.ReceivedGpx ->
                Triple(Icons.Filled.FileDownload, R.string.library_import_route) {
                    actions.onImportGpx(Uri.fromFile(item.file), false, item.exportId)
                }
            else -> return
        }
    Button(
        onClick = {
            onDismiss()
            onClick()
        },
        modifier = Modifier.fillMaxWidth().testTag("library-details-main"),
    ) {
        Icon(icon, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(label))
    }
}

internal data class LibraryGpxAction(
    val icon: ImageVector,
    @StringRes val label: Int,
    val tag: String,
    val onClick: () -> Unit,
)

/**
 * Send to watch, Open in Activity (when it is not already the main action), Appearance and Edit GPX, each only where
 * it applies.
 */
internal fun libraryGpxSecondaryActions(
    item: PhoneLibraryItem,
    actions: PhoneLibraryActions,
    onDismiss: () -> Unit,
): List<LibraryGpxAction> {
    val closing = { action: () -> Unit ->
        {
            onDismiss()
            action()
        }
    }
    // A saved route already has Open in Activity as its main action.
    val openInActivity =
        actions.onOpenGpxInNewHikeTab?.takeIf { item.isNavigableGpx() && item !is PhoneLibraryItem.Gpx }
    return listOfNotNull(
        LibraryGpxAction(
            Icons.Filled.Watch,
            R.string.transfer_title_send_to_watch,
            "library-details-send-watch",
            closing { actions.onSendGpx(listOf(item)) },
        ).takeIf { actions.watchKnown && item.canSendToWatch() },
        openInActivity?.let {
            LibraryGpxAction(
                MapTool.HIKE.icon(),
                R.string.library_open_in_activity,
                "library-details-open-activity",
                closing { it(item) },
            )
        },
        LibraryGpxAction(Icons.Filled.Palette, R.string.gpx_appearance_customize, "library-details-appearance") {
            actions.onGpxAppearance(item)
        },
        LibraryGpxAction(
            Icons.Filled.Edit,
            R.string.library_edit_gpx,
            "library-details-edit-gpx",
            closing { editLibraryGpx(item, actions.onOpenMapTools) },
        ).takeIf { item.editableRouteId() != null },
    )
}

@Composable
private fun LibraryGpxActionGrid(buttons: List<LibraryGpxAction>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        buttons.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { button ->
                    OutlinedButton(
                        onClick = button.onClick,
                        contentPadding = LIBRARY_ACTION_PADDING,
                        modifier = Modifier.weight(1f).testTag(button.tag),
                    ) {
                        Icon(button.icon, contentDescription = null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(button.label),
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** A recording's full statistics under the actions; a planned route has its numbers in the summary line. */
@Composable
private fun LibraryRecordedStatistics(item: PhoneLibraryItem) {
    HorizontalDivider()
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LibraryActivityDetails(item)
    }
}

private val LIBRARY_ACTION_PADDING = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
