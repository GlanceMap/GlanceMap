package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.map.PhoneMapContentDialogState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapNoticeActions
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapNoticeState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapNotices
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapNoticeActions
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneLiveRouteUi
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapPickedStartState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderError
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsViewModel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CoroutineScope

internal data class PhoneMap2DInfoOverlayInputs(
    val services: PhoneMapFileServices,
    val preferences: PhoneMapPreferences,
    val scope: CoroutineScope,
    val routeToolsViewModel: PhoneRouteToolsViewModel,
    val liveRoute: PhoneLiveRouteUi?,
    val location: PhoneMapLocation?,
    val liveElevation: Double?,
    val missingStartupOfflineMap: Boolean,
    val activeRenderErrors: List<PhoneMapLibreRenderError>,
    val hikeMessage: Int?,
    val hikeController: PhoneHikeViewModel?,
    val dialogs: PhoneMapContentDialogState,
    val pickedStart: PhoneMapPickedStartState? = null,
)

internal data class PhoneMap2DInfoOverlaySlots(
    val ui: MutableState<PhoneMapUiState>,
    val mapSettings: MutableState<PhoneMapSettings>,
    val generalSettings: State<PhoneGeneralSettings>,
    val measurement: MutableState<PhoneMapDistanceMeasurement?>,
    val terrainVersion: State<Long>,
    val livePosition: State<PhoneMapLiveMetricsPosition?>,
    val offlineError: MutableState<PhoneOfflineMapError?>,
    val renderErrors: MutableState<PhoneMapLibreRenderErrorState>,
    val locationMessage: MutableState<Int?>,
    val gpxUi: State<PhoneMapGpxUiState>,
    val routeTools: State<PhoneRouteToolsUiState>,
    val routeAnalysis: PhoneMapRouteAnalysisState,
)

internal data class PhoneMap2DInfoOverlayState(
    val metrics: PhoneMapMetricOverlayState,
    val notices: PhoneMapNoticeState,
    val route: PhoneMapRouteOverlayState,
)

internal data class PhoneMap2DInfoOverlayActions(
    val metrics: PhoneMapMetricOverlayActions,
    val notices: PhoneMapNoticeActions,
    val route: PhoneMapRouteOverlayActions,
)

@Composable
internal fun BoxScope.PhoneMap2DInfoOverlays(
    inputs: PhoneMap2DInfoOverlayInputs,
    slots: PhoneMap2DInfoOverlaySlots,
) {
    PhoneMap2DInfoOverlays(
        state = phoneMap2DInfoOverlayState(inputs, slots),
        actions =
            PhoneMap2DInfoOverlayActions(
                metrics =
                    phoneMapMetricOverlayActions(
                        inputs.scope,
                        slots.measurement,
                        slots.mapSettings,
                        inputs.preferences.map::save,
                    ),
                notices =
                    phoneMapNoticeActions(
                        slots.offlineError,
                        slots.renderErrors,
                        slots.locationMessage,
                        inputs.hikeController,
                    ),
                route =
                    phoneMapRouteOverlayActions(
                        slots.ui,
                        slots.routeAnalysis,
                        inputs.dialogs,
                        inputs.hikeController,
                    ),
            ),
    )
}

internal fun phoneMap2DInfoOverlayState(
    inputs: PhoneMap2DInfoOverlayInputs,
    slots: PhoneMap2DInfoOverlaySlots,
): PhoneMap2DInfoOverlayState =
    PhoneMap2DInfoOverlayState(
        metrics =
            PhoneMapMetricOverlayState(
                measurement = slots.measurement.value,
                elevationRepository = inputs.services.data.elevationRepository,
                terrainDataVersion = slots.terrainVersion.value,
                isMetric = slots.generalSettings.value.isMetric,
                onlineElevationRepository = inputs.services.data.onlineElevationRepository,
                liveRoute = inputs.liveRoute,
                location = inputs.location,
                liveElevation = inputs.liveElevation,
                livePosition = slots.livePosition.value,
                mapMode = slots.ui.value.mapMode,
                mapSettings = slots.mapSettings.value,
                pickedStart = inputs.pickedStart,
            ),
        notices =
            PhoneMapNoticeState(
                offlineError = slots.offlineError.value,
                missingStartupOfflineMap = inputs.missingStartupOfflineMap,
                renderErrors = inputs.activeRenderErrors,
                locationMessage = slots.locationMessage.value,
                hikeMessage = inputs.hikeMessage,
            ),
        route =
            PhoneMapRouteOverlayState(
                viewModel = inputs.routeToolsViewModel,
                routeTools = slots.routeTools.value,
                gpxItems = slots.gpxUi.value.items,
                offlineError = slots.offlineError.value,
                locationMessage = slots.locationMessage.value,
                analysis = slots.routeAnalysis.slots.analysis.value,
                isMetric = slots.generalSettings.value.isMetric,
                selectingPointB = slots.routeAnalysis.slots.selectingPointB.value,
                location = inputs.location,
            ),
    )

@Composable
internal fun BoxScope.PhoneMap2DInfoOverlays(
    state: PhoneMap2DInfoOverlayState,
    actions: PhoneMap2DInfoOverlayActions,
) {
    PhoneMapMetricOverlays(state.metrics, actions.metrics)
    PhoneMapNotices(state.notices, actions.notices)
    PhoneMapRouteOverlays(state.route, actions.route)
}
