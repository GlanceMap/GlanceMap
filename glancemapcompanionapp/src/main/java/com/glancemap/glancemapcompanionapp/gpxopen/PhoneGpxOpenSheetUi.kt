@file:Suppress("TooManyFunctions")

package com.glancemap.glancemapcompanionapp.gpxopen

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.SendToMobile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapCardHeader
import com.glancemap.glancemapcompanionapp.transfer.WatchNode

/** The watch row: hidden without a watch, disabled while the watch can't take files. */
internal data class PhoneGpxOpenWatch(
    val isKnown: Boolean = false,
    val available: List<WatchNode> = emptyList(),
    val selected: WatchNode? = null,
    val isBusy: Boolean = false,
) {
    val target: WatchNode?
        get() = selected?.takeIf { it in available } ?: available.firstOrNull()

    val isReady: Boolean
        get() = isKnown && !isBusy && target != null
}

internal data class PhoneGpxOpenDisplay(
    val isMetric: Boolean,
    val trackColorArgb: Int,
)

internal data class PhoneGpxOpenSheetState(
    val choices: PhoneGpxOpenChoices,
    val watch: PhoneGpxOpenWatch,
    val organization: PhoneLibraryOrganization,
    val display: PhoneGpxOpenDisplay,
    val isSaving: Boolean,
)

internal data class PhoneGpxOpenSheetActions(
    val onChoose: (PhoneGpxOpenChoices) -> Unit,
    val onCreateFolder: (String) -> Unit,
    val onSelectWatch: (WatchNode) -> Unit,
    val onLook: () -> Unit,
    val onConfirm: (PhoneGpxOpenPlan) -> Unit,
    val onDismiss: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhoneGpxOpenBottomSheet(
    sheet: PhoneGpxOpenSheet,
    state: PhoneGpxOpenSheetState,
    actions: PhoneGpxOpenSheetActions,
) {
    ModalBottomSheet(
        onDismissRequest = actions.onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("gpx-open-sheet"),
    ) {
        // Full height in every state, so the sheet never grows or shrinks (and flickers) while it is open.
        Column(Modifier.fillMaxHeight()) {
            when (sheet) {
                PhoneGpxOpenSheet.Loading -> LoadingContent()
                PhoneGpxOpenSheet.Unreadable -> UnreadableContent(actions.onDismiss)
                is PhoneGpxOpenSheet.Ready -> ReadyContent(sheet, state, actions)
            }
        }
    }
}

@Composable
private fun LoadingContent() {
    Column(
        Modifier.fillMaxWidth().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.gpx_open_loading))
    }
}

@Composable
private fun UnreadableContent(onDismiss: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PhoneMapCardHeader(
            icon = Icons.Filled.Warning,
            title = stringResource(R.string.gpx_open_unreadable_title),
            subtitle = stringResource(R.string.gpx_open_unreadable_message),
            onDismiss = null,
        )
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(44.dp)) {
            Text(stringResource(R.string.common_action_close))
        }
    }
}

@Composable
private fun ColumnScope.ReadyContent(
    sheet: PhoneGpxOpenSheet.Ready,
    state: PhoneGpxOpenSheetState,
    actions: PhoneGpxOpenSheetActions,
) {
    val plan = phoneGpxOpenPlan(sheet.files.allInLibrary, state.choices, state.watch.isReady)
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ReadyHeader(sheet, actions.onDismiss)
        PhoneGpxOpenOverview(sheet.files, state.choices, state.display)
        LibraryCard(sheet.files, state, actions)
        if (state.watch.isKnown) WatchCard(state, actions)
    }
    HorizontalDivider(Modifier.padding(top = 12.dp))
    // Both buttons share the taller one's height: a long translation wraps to a second line instead of being cut.
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = actions.onLook,
            enabled = !state.isSaving,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 44.dp)
                    .testTag("gpx-open-look"),
        ) {
            Icon(Icons.Filled.Visibility, contentDescription = null, Modifier.size(18.dp))
            GpxOpenButtonLabel(stringResource(R.string.gpx_open_look), Modifier.padding(start = 6.dp))
        }
        Button(
            onClick = { actions.onConfirm(plan) },
            enabled = plan.enabled && !state.isSaving,
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = 44.dp)
                    .testTag("gpx-open-confirm"),
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                GpxOpenButtonLabel(stringResource(plan.action.label))
            }
        }
    }
}

@Composable
private fun ReadyHeader(
    sheet: PhoneGpxOpenSheet.Ready,
    onDismiss: () -> Unit,
) {
    val single = sheet.files.singleOrNull()
    val skipped =
        sheet.unreadableCount.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.gpx_open_skipped, it, it) }
    PhoneMapCardHeader(
        icon = if (sheet.files.none(PhoneGpxOpenFile::hasTrack)) Icons.Filled.Place else Icons.Filled.Route,
        title =
            single?.displayName
                ?: pluralStringResource(R.plurals.gpx_open_files_title, sheet.files.size, sheet.files.size),
        subtitle = listOfNotNull(single?.fileName, skipped).joinToString(" · ").takeIf(String::isNotEmpty),
        onDismiss = onDismiss,
    )
}

@Composable
private fun LibraryCard(
    files: List<PhoneGpxOpenFile>,
    state: PhoneGpxOpenSheetState,
    actions: PhoneGpxOpenSheetActions,
) {
    val choices = state.choices
    if (files.allInLibrary) {
        DestinationCard(selected = false) {
            InLibraryRow(files, state.organization)
            DestinationOptions {
                PhoneGpxOpenSwitch(R.string.gpx_open_show_on_map, choices.showOnMap, "show") {
                    actions.onChoose(choices.copy(showOnMap = it))
                }
                PhoneGpxOpenSwitch(R.string.gpx_open_copy, choices.saveCopy, "copy") {
                    actions.onChoose(choices.copy(saveCopy = it))
                }
            }
        }
        return
    }
    val placesOnly = files.none(PhoneGpxOpenFile::hasTrack)
    DestinationCard(selected = choices.save) {
        DestinationRow(
            tag = "library",
            icon = if (placesOnly) Icons.Filled.Place else Icons.Filled.FolderOpen,
            texts = libraryTexts(files, choices),
            checked = choices.save,
            onCheckedChange = { actions.onChoose(choices.copy(save = it)) },
        )
        if (choices.save) {
            DestinationOptions {
                PhoneGpxOpenSwitch(R.string.gpx_open_show_on_map, choices.showOnMap, "show") {
                    actions.onChoose(choices.copy(showOnMap = it))
                }
                if (!placesOnly) PhoneGpxOpenRouteOptions(files, state, actions)
            }
        }
    }
}

@Composable
private fun libraryTexts(
    files: List<PhoneGpxOpenFile>,
    choices: PhoneGpxOpenChoices,
): Pair<String, String> =
    if (files.none(PhoneGpxOpenFile::hasTrack)) {
        val places = files.sumOf(PhoneGpxOpenFile::poiCount)
        pluralStringResource(R.plurals.gpx_open_save_places, places, places) to
            stringResource(R.string.gpx_open_places_detail)
    } else {
        val detail =
            when {
                !choices.save -> R.string.gpx_open_save_off
                choices.showOnMap -> R.string.gpx_open_save_shown
                else -> R.string.gpx_open_save_hidden
            }
        stringResource(R.string.gpx_open_save) to stringResource(detail)
    }

@Composable
private fun InLibraryRow(
    files: List<PhoneGpxOpenFile>,
    organization: PhoneLibraryOrganization,
) {
    val context = LocalContext.current
    val route = files.singleOrNull()?.existing
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(stringResource(R.string.gpx_open_in_library), style = MaterialTheme.typography.bodyLarge)
            route?.let {
                val folder =
                    organization
                        .folderPath(organization.entry(PhoneLibraryItem.Gpx(it)).folderId)
                        .ifEmpty { stringResource(R.string.library_folder_root) }
                val date =
                    DateUtils.formatDateTime(context, it.importedAtMillis, DateUtils.FORMAT_SHOW_DATE)
                DetailText(stringResource(R.string.gpx_open_in_library_detail, folder, date))
            }
        }
    }
}

@Composable
private fun WatchCard(
    state: PhoneGpxOpenSheetState,
    actions: PhoneGpxOpenSheetActions,
) {
    val watch = state.watch
    val choices = state.choices
    val selected = choices.send && watch.isReady
    DestinationCard(selected = selected) {
        DestinationRow(
            tag = "watch",
            icon = Icons.AutoMirrored.Filled.SendToMobile,
            texts = stringResource(R.string.transfer_title_send_to_watch) to watchDetail(watch),
            checked = selected,
            enabled = watch.isReady,
            onCheckedChange = { actions.onChoose(choices.copy(send = it)) },
        )
        if (selected && watch.available.size > 1) {
            DestinationOptions { PhoneGpxOpenWatchPicker(watch, actions.onSelectWatch) }
        }
    }
}

@Composable
private fun watchDetail(watch: PhoneGpxOpenWatch): String {
    val target = watch.target
    return when {
        watch.isBusy -> stringResource(R.string.gpx_open_watch_busy)
        target == null -> stringResource(R.string.gpx_open_watch_missing)
        else -> stringResource(R.string.gpx_open_watch_ready, target.displayName)
    }
}

@Composable
private fun DestinationCard(
    selected: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
@Suppress("LongParameterList") // One tick row; grouping its few values would only hide them.
private fun DestinationRow(
    tag: String,
    icon: ImageVector,
    texts: Pair<String, String>,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .testTag("gpx-open-$tag")
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(texts.first, style = MaterialTheme.typography.bodyLarge)
            DetailText(texts.second)
        }
    }
}

@Composable
private fun DetailText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DestinationOptions(content: @Composable ColumnScope.() -> Unit) {
    HorizontalDivider()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), content = content)
}

@Composable
private fun GpxOpenButtonLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text, modifier, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}
