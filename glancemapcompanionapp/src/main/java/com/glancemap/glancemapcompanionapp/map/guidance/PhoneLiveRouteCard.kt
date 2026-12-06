package com.glancemap.glancemapcompanionapp.map.guidance

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.libraryCompactDuration
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapElevation
import com.glancemap.glancemapcompanionapp.map.measure.formatPhoneMapMeasuredDistance
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapStartPointRow
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceActionRow
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapResultCard
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteSelectionPreview
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun BoxScope.PhoneLiveRouteCard(
    state: PhoneLiveRouteUi?,
    isMetric: Boolean,
    onClose: () -> Unit,
    saveScope: CoroutineScope,
    startPoint: PhoneMapPickedStartState? = null,
) {
    val saveAction = rememberLiveRouteSaveAction(state?.preview, saveScope)
    if (state == null) return
    // While the next route is found, the last one stays with its buttons off, so the card keeps its place.
    val preview = state.preview ?: state.previousPreview
    val title = stringResource(R.string.map_layer_live_routing)
    PhoneMapResultCard(
        title = title,
        onClose = onClose,
        closeLabel = stringResource(R.string.map_live_route_close),
        stats = preview?.let { phoneRouteStats(it.summary, isMetric) }.orEmpty(),
        primaryAction =
            state.enableOnlineFallback?.let {
                PhoneMapPopupAction(stringResource(R.string.map_live_route_enable_online_fallback), onClick = it)
            },
        compact = true,
        modifier =
            Modifier.semantics {
                paneTitle = title
                liveRegion = LiveRegionMode.Polite
            },
        content = {
            val waitingForGps = state.status == R.string.map_live_route_waiting_for_gps
            // "Waiting GPS" sits in one row with Pick point; a picked start keeps its row until changed.
            startPoint?.let { PhoneMapStartPointRow(it, it.control(gpsAvailable = !waitingForGps)) }
            if (preview != null && state.preview == null) {
                LiveRouteCalculating()
                PhoneMapPlaceActionRow(
                    actions = listOf(PhoneMapPopupAction(stringResource(R.string.map_live_route_lock), {}, false)),
                    primary = PhoneMapPopupAction(stringResource(R.string.map_live_route_save), {}, false),
                )
            } else if (preview != null) {
                LiveRouteEndpointWarning(preview.targetGapMeters, isMetric)
                val lockLabel = if (state.isLocked) R.string.map_live_route_unlock else R.string.map_live_route_lock
                val lockAction =
                    state.toggleLock?.let {
                        PhoneMapPopupAction(label = stringResource(lockLabel), onClick = it)
                    }
                PhoneMapPlaceActionRow(actions = listOfNotNull(lockAction), primary = saveAction)
            } else if (state.isCalculating) {
                LiveRouteCalculating()
            } else {
                // The start-point row already says "Waiting GPS".
                LiveRouteStatus(state.status.takeUnless { waitingForGps && startPoint != null })
            }
        },
    )
}

@Composable
private fun LiveRouteStatus(status: Int?) {
    status?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyMedium) }
}

/**
 * The live route card shows on the bare map and beside the split Layers panel, where its toggle is,
 * so turning it on answers at once. Other open tools and a full-screen panel still hide it.
 */
internal fun MapToolPanelState.showsLiveRoute(): Boolean {
    val besideLayers = activeTool == MapTool.LAYER && mode == MapToolPanelMode.SPLIT
    return mode == MapToolPanelMode.CLOSED || besideLayers
}

@Composable
private fun rememberLiveRouteSaveAction(
    preview: PhoneLiveRoutePreview?,
    scope: CoroutineScope,
): PhoneMapPopupAction? {
    val context = LocalContext.current.applicationContext
    var saving by remember { mutableStateOf(false) }
    var savedFileName by remember { mutableStateOf<String?>(null) }
    var failedFileName by remember { mutableStateOf<String?>(null) }
    val output = preview?.output ?: return null
    val fileName = output.fileName
    val label =
        when {
            saving -> R.string.map_live_route_saving
            savedFileName == fileName -> R.string.map_live_route_saved
            failedFileName == fileName -> R.string.map_live_route_retry_save
            else -> R.string.map_live_route_save
        }
    return PhoneMapPopupAction(
        label = stringResource(label),
        enabled = !saving && savedFileName != fileName,
        onClick = {
            if (!saving && savedFileName != fileName) {
                saving = true
                scope.launch {
                    try {
                        val result =
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    RouteLibraryRepository(context).saveGeneratedRoute(output)
                                    RouteLibraryUpdates.notifyChanged()
                                }
                            }
                        result
                            .onSuccess {
                                savedFileName = fileName
                                failedFileName = null
                            }.onFailure { error ->
                                if (error is CancellationException || error !is Exception) throw error
                                failedFileName = fileName
                            }
                    } finally {
                        saving = false
                    }
                }
            }
        },
    )
}

/** Distance, ascent, descent and time of a routed line, in one row. */
@Composable
internal fun phoneRouteStats(
    summary: PhoneRouteSelectionPreview,
    isMetric: Boolean,
): List<PhoneMapPopupStat> =
    listOf(
        PhoneMapPopupStat(
            stringResource(R.string.map_popup_stat_distance),
            formatPhoneMapMeasuredDistance(summary.distanceMeters, isMetric),
        ),
        PhoneMapPopupStat(
            stringResource(R.string.activity_ascent),
            formatPhoneMapElevation(summary.elevationGainMeters ?: Double.NaN, isMetric),
        ),
        PhoneMapPopupStat(
            stringResource(R.string.activity_descent),
            formatPhoneMapElevation(summary.elevationLossMeters ?: Double.NaN, isMetric),
        ),
        PhoneMapPopupStat(
            stringResource(R.string.map_route_analyzer_eta_header),
            summary.estimatedDurationSeconds.takeIf(Double::isFinite)?.let(::libraryCompactDuration) ?: "—",
        ),
    )

@Composable
private fun LiveRouteCalculating() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(stringResource(R.string.map_live_route_calculating), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LiveRouteEndpointWarning(
    gapMeters: Double,
    isMetric: Boolean,
) {
    if (gapMeters >= LIVE_ROUTE_TARGET_GAP_METERS) {
        Text(
            text =
                stringResource(
                    R.string.map_live_route_target_gap,
                    formatPhoneMapMeasuredDistance(gapMeters, isMetric),
                ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
