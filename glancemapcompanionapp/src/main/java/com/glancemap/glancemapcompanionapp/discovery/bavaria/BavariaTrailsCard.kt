package com.glancemap.glancemapcompanionapp.discovery.bavaria

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.TrailButtons

/** In Find trails, where the map shows Bavaria and its trails are not on the phone. */
@Composable
internal fun BavariaTrailsOffer() {
    val trails = BavariaTrails.get(LocalContext.current)
    val state by trails.state.collectAsStateWithLifecycle()
    if (state.hasNews || !state.declined) BavariaTrailsCard(state, trails.actions(canDecline = true))
}

/** Beside the other offline data: what is on the phone, or the offer again once it was declined. */
@Composable
internal fun BavariaTrailsOnPhone() {
    val trails = BavariaTrails.get(LocalContext.current)
    val state by trails.state.collectAsStateWithLifecycle()
    if (state.hasNews || state.declined) BavariaTrailsCard(state, trails.actions(canDecline = false))
}

internal class BavariaTrailsActions(
    val onStart: () -> Unit,
    val onCancel: () -> Unit,
    val onDelete: () -> Unit,
    val onCheck: () -> Unit,
    /** Null where the offer cannot be turned down. */
    val onDecline: (() -> Unit)?,
)

private fun BavariaTrails.actions(canDecline: Boolean): BavariaTrailsActions {
    val onDecline = if (canDecline) ::decline else null
    return BavariaTrailsActions(::start, ::cancel, ::delete, ::checkForNewer, onDecline)
}

@Composable
internal fun BavariaTrailsCard(
    state: BavariaTrailsState,
    actions: BavariaTrailsActions,
) {
    var deleting by remember { mutableStateOf(false) }
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("bavaria-trails"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.bavaria_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleSmall,
            )
            BavariaTrailsText(state)
            BavariaProgress(state.step)
            TrailButtons(bavariaButtons(state, actions) { deleting = true })
        }
    }
    if (deleting) {
        BavariaDeleteDialog(onDismiss = { deleting = false }) {
            deleting = false
            actions.onDelete()
        }
    }
}

@Composable
private fun BavariaTrailsText(state: BavariaTrailsState) {
    val context = LocalContext.current
    val size = { bytes: Long -> Formatter.formatShortFileSize(context, bytes) }
    val file = state.file
    val step = state.step
    val lines =
        listOfNotNull(
            when {
                step is BavariaStep.Downloading ->
                    stringResource(R.string.bavaria_downloading, size(step.bytes), size(step.total))
                step is BavariaStep.Converting -> stringResource(R.string.bavaria_converting)
                step != null -> stringResource(R.string.bavaria_waiting)
                file != null ->
                    stringResource(
                        R.string.bavaria_on_phone,
                        file.trailCount,
                        size(state.bytes),
                        DateUtils.formatDateTime(context, file.publishedAt, DateUtils.FORMAT_SHOW_YEAR),
                    )
                else ->
                    stringResource(R.string.bavaria_offer) + " " +
                        stringResource(R.string.bavaria_size, size(BAVARIA_DOWNLOAD_BYTES), size(BAVARIA_KEPT_BYTES))
            },
            state.problem?.takeIf { step == null }?.let { stringResource(bavariaProblemText(it)) },
            state.check?.takeIf { step == null }?.let { stringResource(bavariaCheckText(it)) },
            stringResource(R.string.bavaria_metered).takeIf {
                step == null && (file == null || state.check == BavariaCheck.NEWER) && context.isOnMeteredNetwork()
            },
        )
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        lines.forEach {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BavariaProgress(step: BavariaStep?) {
    val share =
        when (step) {
            null -> return
            is BavariaStep.Downloading -> step.bytes.toFloat() / step.total
            is BavariaStep.Converting -> step.share
            BavariaStep.Waiting -> null
        }
    val modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    if (share == null) LinearProgressIndicator(modifier) else LinearProgressIndicator({ share }, modifier)
}

/** The main action first. */
@Composable
private fun bavariaButtons(
    state: BavariaTrailsState,
    actions: BavariaTrailsActions,
    onDelete: () -> Unit,
): List<Pair<String, () -> Unit>> {
    val download = stringResource(R.string.common_action_download)
    val stopped = stringResource(R.string.common_action_continue)
    val again = stringResource(R.string.trails_action_retry)
    val cancel = stringResource(R.string.common_action_cancel)
    val check = stringResource(R.string.library_map_data_check_updates)
    val delete = stringResource(R.string.map_content_action_delete)
    val later = stringResource(R.string.bavaria_not_now)
    val start =
        when {
            state.partialBytes > 0 -> stopped
            state.problem != null -> again
            else -> download
        }
    return when {
        state.step != null -> listOf(cancel to actions.onCancel)
        state.partialBytes > 0 -> listOf(start to actions.onStart, cancel to actions.onCancel)
        state.file != null && (state.problem != null || state.check == BavariaCheck.NEWER) ->
            listOf(start to actions.onStart, delete to onDelete)
        state.file != null && state.check == BavariaCheck.RUNNING -> listOf(delete to onDelete)
        state.file != null -> listOf(check to actions.onCheck, delete to onDelete)
        else -> listOfNotNull(start to actions.onStart, actions.onDecline?.let { later to it })
    }
}

private fun bavariaProblemText(problem: BavariaProblem) =
    when (problem) {
        BavariaProblem.NETWORK -> R.string.bavaria_problem_network
        BavariaProblem.SPACE -> R.string.bavaria_problem_space
        BavariaProblem.FILE -> R.string.bavaria_problem_file
    }

private fun bavariaCheckText(check: BavariaCheck) =
    when (check) {
        BavariaCheck.RUNNING -> R.string.bavaria_check_running
        BavariaCheck.NEWEST -> R.string.bavaria_check_newest
        BavariaCheck.NEWER -> R.string.bavaria_check_newer
        BavariaCheck.FAILED -> R.string.bavaria_check_failed
    }

@Composable
private fun BavariaDeleteDialog(
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bavaria_delete_title)) },
        text = { Text(stringResource(R.string.bavaria_delete_text)) },
        confirmButton = { TextButton(onDelete) { Text(stringResource(R.string.map_content_action_delete)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.common_action_cancel)) } },
    )
}
