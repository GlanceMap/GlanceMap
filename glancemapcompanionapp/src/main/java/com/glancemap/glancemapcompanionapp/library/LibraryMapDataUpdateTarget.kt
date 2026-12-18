package com.glancemap.glancemapcompanionapp.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneMapDataFileKind
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneMapDataFileStatus
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneMapDataUpdateOutcome
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneMapDataUpdateResult
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneMapDataUpdateState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneMapDataUpdates
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import org.mapsforge.core.model.BoundingBox

/** Who asks for the check and what a download of its result starts. */
internal data class LibraryMapDataUpdateTarget(
    val bounds: BoundingBox?,
    val source: PhoneOfflineDemSource,
    val enabled: Boolean,
    val onDownload: (PhoneMapDataRequest) -> Unit,
)

/** "Check for updates" for the files of one map already on the phone. Leaving the dialog stops a running check. */
@Composable
internal fun LibraryMapDataUpdateSection(target: LibraryMapDataUpdateTarget) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updates = remember { PhoneMapDataUpdates.create(context, scope) }
    DisposableEffect(updates) { onDispose(updates::cancel) }
    val state by updates.state.collectAsStateWithLifecycle()
    val bounds = target.bounds
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.testTag("library-map-data-updates")) {
        when (val current = state) {
            PhoneMapDataUpdateState.Idle ->
                TextButton(
                    enabled = target.enabled && bounds != null,
                    onClick = { bounds?.let { updates.check(it, target.source) } },
                    modifier = Modifier.testTag("library-map-data-check-updates"),
                ) { Text(stringResource(R.string.library_map_data_check_updates)) }
            is PhoneMapDataUpdateState.Checking -> UpdateCheckProgress(current, updates::cancel)
            is PhoneMapDataUpdateState.Done ->
                UpdateCheckResult(current.result, target) { bounds?.let { updates.check(it, target.source) } }
        }
    }
}

@Composable
private fun UpdateCheckProgress(
    state: PhoneMapDataUpdateState.Checking,
    onStop: () -> Unit,
) {
    Text(
        stringResource(R.string.library_map_data_checking_updates, state.checked, state.total),
        style = MaterialTheme.typography.bodySmall,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (state.total > 0) {
            LinearProgressIndicator(
                progress = { state.checked.toFloat() / state.total },
                modifier = Modifier.weight(1f),
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.weight(1f))
        }
        TextButton(onClick = onStop, modifier = Modifier.testTag("library-map-data-stop-check")) {
            Text(stringResource(R.string.library_map_data_stop_check))
        }
    }
}

@Composable
private fun UpdateCheckResult(
    result: PhoneMapDataUpdateResult,
    target: LibraryMapDataUpdateTarget,
    onCheckAgain: () -> Unit,
) {
    val changed = result.count(PhoneMapDataFileStatus.CHANGED)
    val nowAvailable = result.count(PhoneMapDataFileStatus.NOW_AVAILABLE)
    val unknown = result.count(PhoneMapDataFileStatus.UNKNOWN)
    val found = changed + nowAvailable
    val text =
        when (result.outcome) {
            PhoneMapDataUpdateOutcome.UP_TO_DATE -> stringResource(R.string.library_map_data_up_to_date)
            PhoneMapDataUpdateOutcome.COULD_NOT_CHECK -> stringResource(R.string.library_map_data_check_failed)
            PhoneMapDataUpdateOutcome.UPDATES ->
                pluralStringResource(R.plurals.library_map_data_updates_found, found, found)
            PhoneMapDataUpdateOutcome.UNKNOWN -> null
        }
    text?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("library-map-data-update-status"),
        )
    }
    if (result.outcome == PhoneMapDataUpdateOutcome.UPDATES) {
        TextButton(
            enabled = target.enabled,
            onClick = { target.onDownload(phoneMapDataUpdateRequest(result)) },
            modifier = Modifier.testTag("library-map-data-download-updates"),
        ) { Text(stringResource(R.string.library_map_data_download_updates)) }
    }
    if (unknown > 0 && result.outcome != PhoneMapDataUpdateOutcome.COULD_NOT_CHECK) {
        Text(
            pluralStringResource(R.plurals.library_map_data_updates_unknown, unknown, unknown),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            enabled = target.enabled,
            onClick = { target.onDownload(phoneMapDataUnknownRequest(result)) },
            modifier = Modifier.testTag("library-map-data-download-unknown"),
        ) { Text(stringResource(R.string.library_map_data_download_unknown)) }
    }
    if (result.outcome == PhoneMapDataUpdateOutcome.COULD_NOT_CHECK) {
        TextButton(onClick = onCheckAgain, enabled = target.enabled) {
            Text(stringResource(R.string.library_map_data_check_updates))
        }
    }
}

/** Downloads only the files with a newer server copy, and files the servers now have. */
internal fun phoneMapDataUpdateRequest(result: PhoneMapDataUpdateResult): PhoneMapDataRequest =
    result.request(
        PhoneMapDataFileStatus.CHANGED,
        retryUnavailable = result.count(PhoneMapDataFileStatus.NOW_AVAILABLE) > 0,
    )

/** Downloads again the files that could not be compared with the server. */
internal fun phoneMapDataUnknownRequest(result: PhoneMapDataUpdateResult): PhoneMapDataRequest {
    val status = PhoneMapDataFileStatus.UNKNOWN
    return result.request(status, retryUnavailable = false)
}

private fun PhoneMapDataUpdateResult.request(
    status: PhoneMapDataFileStatus,
    retryUnavailable: Boolean,
): PhoneMapDataRequest {
    val elevation = ids(PhoneMapDataFileKind.ELEVATION, status)
    val routing = ids(PhoneMapDataFileKind.ROUTING, status)
    val nowAvailable = { kind: PhoneMapDataFileKind ->
        retryUnavailable && ids(kind, PhoneMapDataFileStatus.NOW_AVAILABLE).isNotEmpty()
    }
    return PhoneMapDataRequest(
        includeElevation = elevation.isNotEmpty() || nowAvailable(PhoneMapDataFileKind.ELEVATION),
        includeRouting = routing.isNotEmpty() || nowAvailable(PhoneMapDataFileKind.ROUTING),
        retryUnavailable = retryUnavailable,
        forceDemTileIds = elevation,
        forceRoutingFileNames = routing,
    )
}
