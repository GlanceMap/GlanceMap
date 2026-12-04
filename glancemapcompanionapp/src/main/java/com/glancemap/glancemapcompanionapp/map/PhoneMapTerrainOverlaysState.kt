package com.glancemap.glancemapcompanionapp.map

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

internal data class PhoneMapTerrainOverlaysState(
    val common: PhoneMapCommonOverlayState,
    val location: PhoneMapLocation?,
    val elevationMeters: Double?,
    val position: PhoneMapLiveMetricsPosition?,
    val mapMode: PhoneMapMode,
    val mapSettings: PhoneMapSettings,
    val isMetric: Boolean,
    val locationMessage: Int?,
    val selection: PhoneMapSelectionOverlayState,
    val poiDialogVisible: Boolean,
)

@Composable
internal fun BoxScope.phoneMapTerrainOverlays(
    state: PhoneMapTerrainOverlaysState,
    commonActions: PhoneMapCommonOverlayActions,
    selectionActions: PhoneMapSelectionOverlayActions,
    onDismissLocation: () -> Unit,
    poiSheet: @Composable () -> Unit,
) {
    phoneMapCommonOverlays(state.common, commonActions)
    phoneMapLiveMetrics(
        location = state.location,
        elevationMeters = state.elevationMeters,
        position = state.position,
        mapMode = state.mapMode,
        mapSettings = state.mapSettings,
        isMetric = state.isMetric,
    )
    state.locationMessage?.let { messageResource ->
        PhoneMapNotice(message = stringResource(messageResource), onDismiss = onDismissLocation)
    }
    phoneMapSelectionOverlays(state.selection, selectionActions)
    if (state.poiDialogVisible) poiSheet()
}
