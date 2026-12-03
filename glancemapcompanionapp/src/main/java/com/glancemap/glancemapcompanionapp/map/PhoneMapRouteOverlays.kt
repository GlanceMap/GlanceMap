package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel

internal data class PhoneMapRouteOverlayState(
    val viewModel: PhoneRouteToolsViewModel,
    val routeTools: PhoneRouteToolsUiState,
    val gpxItems: List<PhoneMapGpxItem>,
    val offlineError: PhoneOfflineMapError?,
    val locationMessage: Int?,
    val analysis: PhoneMapRouteAnalysis?,
    val isMetric: Boolean,
    val selectingPointB: Boolean,
)

internal data class PhoneMapRouteOverlayActions(
    val onRename: (PhoneMapGpxItem) -> Unit,
    val onOpenHike: ((PhoneMapGpxItem) -> Unit)?,
    val onDismissAnalysis: () -> Unit,
    val onSelectPointB: () -> Unit,
)

internal fun phoneMapRouteOverlayActions(
    ui: MutableState<PhoneMapUiState>,
    analysis: PhoneMapRouteAnalysisState,
    dialogs: PhoneMapContentDialogState,
    hikeController: PhoneHikeViewModel?,
): PhoneMapRouteOverlayActions =
    PhoneMapRouteOverlayActions(
        onRename = { item -> dialogs.openRename(PhoneMapManagedContent.Gpx(item)) },
        onOpenHike =
            hikeController?.let { controller ->
                { item ->
                    controller.preview(item)
                    ui.value = ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
                }
            },
        onDismissAnalysis = analysis::clear,
        onSelectPointB = {
            analysis.invalidate()
            analysis.slots.selectingPointB.value = true
        },
    )

@Composable
internal fun BoxScope.phoneMapRouteOverlays(
    state: PhoneMapRouteOverlayState,
    actions: PhoneMapRouteOverlayActions,
) {
    if (state.offlineError == null && state.locationMessage == null) {
        PhoneRouteSavedMessage(
            viewModel = state.viewModel,
            state = state.routeTools,
            gpxItems = state.gpxItems,
            onRename = actions.onRename,
            onOpenHike = actions.onOpenHike,
        )
    }
    state.analysis?.let { analysis ->
        PhoneMapRouteAnalysisPopup(
            analysis = analysis,
            isMetric = state.isMetric,
            selectingPointB = state.selectingPointB,
            onDismiss = actions.onDismissAnalysis,
            onSelectPointB = actions.onSelectPointB,
        )
    }
}
