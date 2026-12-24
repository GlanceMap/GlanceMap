package com.glancemap.glancemapcompanionapp.map.terrain

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapLiveMetrics
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureHint
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureInput
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapDistanceMeasurementCard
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
    /** Changes with every frame of a drag, so only the metrics read it. */
    val position: State<PhoneMapLiveMetricsPosition?>,
    val mapMode: PhoneMapMode,
    val mapSettings: PhoneMapSettings,
    val isMetric: Boolean,
    val locationMessage: Int?,
    val selection: PhoneMapSelectionOverlayState,
    val poiDialogVisible: Boolean,
    val measure: PhoneMapTerrainMeasureState? = null,
)

/** Measuring in 3D, and the elevation data its card reads. */
internal data class PhoneMapTerrainMeasureState(
    val input: PhoneMapMeasureInput,
    val elevation: PhoneElevationRepository,
    val onlineElevation: PhoneOnlineElevationRepository,
    val terrainDataVersion: Long,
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
    state.measure?.let { PhoneMapTerrainMeasureOverlays(it, state) }
    PhoneMapTerrainLiveMetrics(state)
    state.locationMessage?.let { messageResource ->
        PhoneMapNotice(message = stringResource(messageResource), onDismiss = onDismissLocation)
    }
    PhoneMapSelectionOverlays(
        // In 3D the pointer only shows where it is read: live elevation or live distance.
        state.selection.copy(
            detachedFromLocation =
                state.mapMode.isDetachedFromLocation &&
                    (state.mapSettings.liveElevationEnabled || state.mapSettings.liveDistanceEnabled),
        ),
        selectionActions,
    )
    if (state.poiDialogVisible) poiSheet()
}

@Composable
private fun BoxScope.PhoneMapTerrainLiveMetrics(state: PhoneMapTerrainOverlaysState) {
    phoneMapLiveMetrics(
        location = state.location,
        elevationMeters = state.elevationMeters,
        position = state.position.value,
        mapMode = state.mapMode,
        mapSettings = state.mapSettings,
        isMetric = state.isMetric,
    )
}

@Composable
private fun BoxScope.PhoneMapTerrainMeasureOverlays(
    measure: PhoneMapTerrainMeasureState,
    state: PhoneMapTerrainOverlaysState,
) {
    measure.input.measurement?.let { measurement ->
        phoneMapDistanceMeasurementCard(
            measurement = measurement,
            elevationRepository = measure.elevation,
            terrainDataVersion = measure.terrainDataVersion,
            isMetric = state.isMetric,
            onClear = measure.input::clear,
            onlineElevationRepository = measure.onlineElevation.takeIf { state.mapSettings.onlineElevationEnabled },
        )
    }
    PhoneMapMeasureHint(
        enabled = state.mapSettings.distanceMeasurementEnabled,
        hasMeasurement = measure.input.measurement != null,
    )
}
