package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapLiveMetrics
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlayActions
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlayState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlays
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlayActions
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlayState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlays
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapNotice
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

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
