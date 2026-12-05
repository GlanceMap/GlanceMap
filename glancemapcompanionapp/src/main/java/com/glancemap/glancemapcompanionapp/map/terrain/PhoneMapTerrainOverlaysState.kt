package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.map.PhoneMapCommonOverlayActions
import com.glancemap.glancemapcompanionapp.map.PhoneMapCommonOverlayState
import com.glancemap.glancemapcompanionapp.map.PhoneMapCommonOverlays
import com.glancemap.glancemapcompanionapp.map.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.PhoneMapNotice
import com.glancemap.glancemapcompanionapp.map.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.phoneMapLiveMetrics
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlayActions
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlayState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlays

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
internal fun BoxScope.PhoneMapTerrainOverlays(
    state: PhoneMapTerrainOverlaysState,
    commonActions: PhoneMapCommonOverlayActions,
    selectionActions: PhoneMapSelectionOverlayActions,
    onDismissLocation: () -> Unit,
    poiSheet: @Composable () -> Unit,
) {
    PhoneMapCommonOverlays(state.common, commonActions)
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
    PhoneMapSelectionOverlays(state.selection, selectionActions)
    if (state.poiDialogVisible) poiSheet()
}
