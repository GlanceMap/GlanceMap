package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapLiveMetrics
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneLiveRouteCard
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneLiveRouteUi
import com.glancemap.glancemapcompanionapp.map.location.LocalPhoneMapPickedStart
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureHint
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapDistanceMeasurementCard
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import kotlinx.coroutines.CoroutineScope

internal data class PhoneMapMetricOverlayState(
    val measurement: PhoneMapDistanceMeasurement?,
    val elevationRepository: PhoneElevationRepository,
    val terrainDataVersion: Long,
    val isMetric: Boolean,
    val onlineElevationRepository: PhoneOnlineElevationRepository?,
    val liveRoute: PhoneLiveRouteUi?,
    val location: PhoneMapLocation?,
    val liveElevation: Double?,
    val livePosition: PhoneMapLiveMetricsPosition?,
    val mapMode: PhoneMapMode,
    val mapSettings: PhoneMapSettings,
    val pickedStart: PhoneMapPickedStartState? = null,
)

internal data class PhoneMapMetricOverlayActions(
    val saveScope: CoroutineScope,
    val onClearMeasurement: () -> Unit,
    val onTurnOffMeasurement: () -> Unit,
    val onCloseLiveRoute: () -> Unit,
)

internal fun phoneMapMetricOverlayActions(
    scope: CoroutineScope,
    measurement: MutableState<PhoneMapDistanceMeasurement?>,
    settings: MutableState<PhoneMapSettings>,
    saveSettings: (PhoneMapSettings) -> PhoneMapSettings,
): PhoneMapMetricOverlayActions =
    PhoneMapMetricOverlayActions(
        saveScope = scope,
        onClearMeasurement = { measurement.value = null },
        onTurnOffMeasurement = {
            settings.value = saveSettings(settings.value.copy(distanceMeasurementEnabled = false))
        },
        onCloseLiveRoute = { settings.value = saveSettings(settings.value.copy(liveRoutingEnabled = false)) },
    )

@Composable
internal fun BoxScope.PhoneMapMetricOverlays(
    state: PhoneMapMetricOverlayState,
    actions: PhoneMapMetricOverlayActions,
) {
    state.measurement?.let { measurement ->
        phoneMapDistanceMeasurementCard(
            measurement = measurement,
            elevationRepository = state.elevationRepository,
            terrainDataVersion = state.terrainDataVersion,
            isMetric = state.isMetric,
            onClear = actions.onClearMeasurement,
            onlineElevationRepository =
                state.onlineElevationRepository.takeIf { state.mapSettings.onlineElevationEnabled },
        )
    }
    PhoneMapMeasureHint(
        enabled = state.mapSettings.distanceMeasurementEnabled,
        hasMeasurement = state.measurement != null,
        onTurnOff = actions.onTurnOffMeasurement,
    )
    PhoneLiveRouteCard(
        state = state.liveRoute,
        isMetric = state.isMetric,
        onClose = actions.onCloseLiveRoute,
        saveScope = actions.saveScope,
        startPoint = state.pickedStart,
    )
    CompositionLocalProvider(LocalPhoneMapPickedStart provides state.pickedStart) {
        phoneMapLiveMetrics(
            location = state.location,
            elevationMeters = state.liveElevation,
            position = state.livePosition,
            mapMode = state.mapMode,
            mapSettings = state.mapSettings,
            isMetric = state.isMetric,
        )
    }
}
