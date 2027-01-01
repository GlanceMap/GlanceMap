package com.glancemap.glancemapcompanionapp.map.routetools

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments
import com.glancemap.glancemapcompanionapp.map.guidance.phoneRouteStats
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStatColumn

/** The Snap to trails buttons, as answers to the card. */
private data class PhoneSnapTrailsCardActions(
    val onCancel: () -> Unit,
    val onSave: () -> Unit,
    val onDownloadFiles: () -> Unit,
    val onContinue: () -> Unit,
    val onGoOnline: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * The Snap to trails card above the Library list ([content]), while a recording is routed, waits for routing
 * files, or is previewed on the map above; a short message once saved. Only [content] shows while idle.
 */
@Composable
internal fun PhoneSnapTrailsSection(
    viewModel: PhoneSnapTrailsViewModel,
    isMetric: Boolean,
    onDownloadFiles: () -> Unit,
    content: @Composable () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val saved = state as? PhoneSnapTrailsUiState.Saved
    val savedText = saved?.let { stringResource(R.string.snap_trails_saved, it.title) }
    LaunchedEffect(saved) {
        if (savedText != null) {
            Toast.makeText(context, savedText, Toast.LENGTH_SHORT).show()
            viewModel.dismiss()
        }
    }
    PhoneSnapTrailsCard(
        state = state,
        isMetric = isMetric,
        actions =
            PhoneSnapTrailsCardActions(
                onCancel = viewModel::cancel,
                onSave = viewModel::save,
                onDownloadFiles = onDownloadFiles,
                onContinue = viewModel::continueAfterDownload,
                onGoOnline = viewModel::goOnline,
                onDismiss = viewModel::dismiss,
            ),
        content = content,
    )
}

@Composable
private fun PhoneSnapTrailsCard(
    state: PhoneSnapTrailsUiState,
    isMetric: Boolean,
    actions: PhoneSnapTrailsCardActions,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        if (state !is PhoneSnapTrailsUiState.Idle && state !is PhoneSnapTrailsUiState.Saved) {
            SnapTrailsCardBody(state, isMetric, actions)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

@Composable
private fun SnapTrailsCardBody(
    state: PhoneSnapTrailsUiState,
    isMetric: Boolean,
    actions: PhoneSnapTrailsCardActions,
) {
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).testTag("snap-trails-card")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.library_snap_to_trails), style = MaterialTheme.typography.titleSmall)
            when (state) {
                is PhoneSnapTrailsUiState.Routing -> SnapTrailsRouting(state, actions)
                is PhoneSnapTrailsUiState.MissingRoutingData -> SnapTrailsMissingData(actions)
                is PhoneSnapTrailsUiState.Preview -> SnapTrailsPreview(state, isMetric, actions)
                is PhoneSnapTrailsUiState.Failed -> {
                    Text(stringResource(state.message), color = MaterialTheme.colorScheme.error)
                    SnapTrailsButtons {
                        TextButton(onClick = actions.onDismiss) { Text(stringResource(R.string.common_action_ok)) }
                    }
                }
                PhoneSnapTrailsUiState.Idle, is PhoneSnapTrailsUiState.Saved -> Unit
            }
        }
    }
}

@Composable
private fun SnapTrailsRouting(
    state: PhoneSnapTrailsUiState.Routing,
    actions: PhoneSnapTrailsCardActions,
) {
    if (state.total > 0) {
        Text(stringResource(R.string.snap_trails_progress, state.done + 1, state.total))
        LinearProgressIndicator(progress = { state.done / state.total.toFloat() }, modifier = Modifier.fillMaxWidth())
    } else {
        Text(stringResource(R.string.snap_trails_working))
        LinearProgressIndicator(Modifier.fillMaxWidth())
    }
    SnapTrailsButtons {
        TextButton(onClick = actions.onCancel, modifier = Modifier.testTag("snap-trails-cancel")) {
            Text(stringResource(R.string.common_action_cancel))
        }
    }
}

@Composable
private fun SnapTrailsMissingData(actions: PhoneSnapTrailsCardActions) {
    // Like the new route card: once the download was opened, its button tries again.
    var downloadOpened by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.snap_trails_online_offer))
    SnapTrailsButtons {
        TextButton(onClick = actions.onCancel) { Text(stringResource(R.string.common_action_cancel)) }
        if (downloadOpened) {
            OutlinedButton(onClick = actions.onContinue) { Text(stringResource(R.string.route_builder_retry)) }
        } else {
            OutlinedButton(
                onClick = {
                    downloadOpened = true
                    actions.onDownloadFiles()
                },
            ) { Text(stringResource(R.string.route_builder_download_files)) }
        }
        Button(onClick = actions.onGoOnline, modifier = Modifier.testTag("snap-trails-go-online")) {
            Text(stringResource(R.string.route_builder_go_online))
        }
    }
}

@Composable
private fun SnapTrailsPreview(
    state: PhoneSnapTrailsUiState.Preview,
    isMetric: Boolean,
    actions: PhoneSnapTrailsCardActions,
) {
    Text(state.title, style = MaterialTheme.typography.bodyMedium)
    state.summary?.let { summary ->
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            phoneRouteStats(summary, isMetric).forEach { PhoneMapPopupStatColumn(it, Modifier.weight(1f)) }
        }
    }
    Text(
        stringResource(R.string.snap_trails_on_trails, state.result.snappedPercent),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("snap-trails-percent"),
    )
    SnapTrailsButtons {
        TextButton(onClick = actions.onCancel, enabled = !state.isSaving) {
            Text(stringResource(R.string.common_action_cancel))
        }
        Button(onClick = actions.onSave, enabled = !state.isSaving, modifier = Modifier.testTag("snap-trails-save")) {
            Text(stringResource(R.string.common_action_save))
        }
    }
}

@Composable
private fun SnapTrailsButtons(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { content() }
}

/** The preview's lines while it is open: the recording faded, the snapped route over it. */
@Composable
internal fun rememberPhoneSnapTrailsOverlays(settings: PhoneMapGpxSettings): List<PhoneMapGpxOverlay> {
    val viewModel: PhoneSnapTrailsViewModel = viewModel(factory = PhoneSnapTrailsViewModel.Factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val preview = state as? PhoneSnapTrailsUiState.Preview
    val recordedName = stringResource(R.string.library_filter_recorded)
    return remember(preview?.recorded, preview?.result, preview?.title, recordedName, settings) {
        preview?.let { phoneSnapTrailsOverlays(it, recordedName, settings) }.orEmpty()
    }
}

internal fun phoneSnapTrailsOverlays(
    preview: PhoneSnapTrailsUiState.Preview,
    recordedName: String,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val plain = settings.copy(colorMode = PhoneMapGpxColorMode.SOLID)
    val faded =
        plain.copy(
            trackColorArgb = SNAP_RECORDED_COLOR,
            trackOpacityPercent = SNAP_RECORDED_OPACITY,
            directionArrowsEnabled = false,
        )
    val snapped = plain.copy(trackColorArgb = SNAP_ROUTE_COLOR, trackOpacityPercent = 100)
    return listOf(
        PhoneMapGpxOverlay(
            SNAP_RECORDED_OVERLAY_ID,
            recordedName,
            PhoneMapGpxTrack(SNAP_RECORDED_OVERLAY_ID, preview.recorded).toRouteSegments(),
            settings = faded,
        ),
        PhoneMapGpxOverlay(
            SNAP_ROUTE_OVERLAY_ID,
            preview.title,
            PhoneMapGpxTrack(SNAP_ROUTE_OVERLAY_ID, preview.result.points).toRouteSegments(),
            settings = snapped,
        ),
    )
}

private const val SNAP_RECORDED_OVERLAY_ID = "snap-trails/recorded"
private const val SNAP_ROUTE_OVERLAY_ID = "snap-trails/route"
private val SNAP_RECORDED_COLOR = 0xFF8A8F8B.toInt()
private const val SNAP_RECORDED_OPACITY = 55
private val SNAP_ROUTE_COLOR = 0xFFB5440F.toInt()
