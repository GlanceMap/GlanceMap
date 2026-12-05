package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxFitCallbacks
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreActiveSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRole
import com.glancemap.glancemapcompanionapp.map.maplibre.mapViewLifecycle
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapLibrePrimaryOverlays
import com.glancemap.glancemapcompanionapp.map.maplibre.synchronizeOnlineMapPresentation
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineCallbackActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.poi.observePoiSelection
import com.glancemap.glancemapcompanionapp.map.poi.observePoiViewport
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.maplibre.android.maps.MapView

internal data class PhoneMapOnlineBasePresentation(
    val common: PhoneMapOfflineSurfaceInputs,
    val runtime: MapRuntime,
    val source: PhoneOnlineMapSource,
    val provider: OnlineMapProvider,
    val activeSource: PhoneMapLibreActiveSource,
    val tiltDegrees: Double,
    val compassSource: PhoneCompassSensorSource,
    val fitSegments: List<PhoneMapRouteSegment>,
    val storageMoveActive: Boolean,
    val routePointSelectionPhase: PhoneMapPointSelectionPhase?,
    val location: PhoneMapLocation?,
    val gestures: PhoneMapOnlineGestureActions,
    val zoomHold: PhoneMapZoomHold,
    val visible: Boolean,
)

internal data class PhoneMapOnlineBaseSlots(
    val runtime: MutableState<MapRuntime>,
    val ui: MutableState<PhoneMapUiState>,
    val settings: MutableState<PhoneMapSettings>,
    val camera: MutableState<PhoneMapCameraState>,
    val gesture: MutableState<PhoneOnlineGestureState>,
    val hasFittedGpx: MutableState<Boolean>,
    val poiCreationActive: MutableState<Boolean>,
    val errors: MutableState<PhoneMapLibreRenderErrorState>,
    val routeAnalysis: State<PhoneMapRouteAnalysis?>,
    val poiSettings: State<PhoneMapPoiSettings>,
    val measurement: State<PhoneMapDistanceMeasurement?>,
)

internal data class PhoneMapOnlineBaseOverlayLive(
    val ui: PhoneMapUiState,
    val hasFittedGpx: Boolean,
    val routeAnalysis: PhoneMapRouteAnalysis?,
    val poiSettings: PhoneMapPoiSettings,
    val measurement: PhoneMapDistanceMeasurement?,
)

internal fun phoneMapOnlineBaseOverlayState(
    common: PhoneMapOfflineSurfaceInputs,
    runtime: MapRuntime,
    fitSegments: List<PhoneMapRouteSegment>,
    live: PhoneMapOnlineBaseOverlayLive,
): PhoneMapLibreOverlayState =
    PhoneMapLibreOverlayState(
        runtime = runtime,
        gpx = common.gpx,
        overlaysVisible = common.handover.baseOverlays,
        hasFittedGpx = live.hasFittedGpx,
        fitSegments = fitSegments,
        routeAnalysis = live.routeAnalysis,
        pois = common.pois,
        poisVisible = live.ui.contentVisibility.pois,
        poiSettings = live.poiSettings,
        selectionMarkers = common.pointSelectionMarkers,
        measurement = live.measurement,
    )

@Composable
internal fun phoneMapOnlineBaseRenderer(
    presentation: PhoneMapOnlineBasePresentation,
    slots: PhoneMapOnlineBaseSlots,
    callbacks: PhoneMapOfflineCallbackActions,
) {
    val common = presentation.common
    phoneMapOnlineBaseContent(
        inputs = phoneMapOnlineBaseInputs(presentation, slots),
        actions =
            PhoneMapOnlineBaseActions(
                onMapViewDestroyed = { slots.runtime.value = slots.runtime.value.invalidate(it) },
                onCameraInput = callbacks.onBaseCameraInput,
                onGpxFitted = { slots.hasFittedGpx.value = true },
                onViewportChanged = callbacks.onViewportChanged,
                onPoiSelected = callbacks.onPoiSelected,
                onCameraChanged = callbacks.onBaseCameraChanged,
                onPositionChanged = callbacks.onLivePositionChanged,
                onCameraCommandHandled = callbacks.onCameraCommandHandled,
            ),
    ) {
        phoneMapRendererSurface(
            state =
                PhoneMapRendererSurfaceState(
                    role = PhoneMapLibreRendererRole.BASE,
                    mapMode = slots.ui.value.mapMode,
                    camera = common.cameraState.camera,
                    source = presentation.source,
                    provider = presentation.provider,
                    attribution = null,
                    active = true,
                    visible = presentation.visible,
                    measurement = slots.measurement.value.takeUnless { common.comparisonOwnsSemanticOverlays },
                    activeSource = presentation.activeSource,
                ),
            actions =
                PhoneMapRendererSurfaceActions(
                    runtime = { slots.runtime.value },
                    setRuntime = { slots.runtime.value = it },
                    errors = { slots.errors.value },
                    setErrors = { slots.errors.value = it },
                    measurementEnabled = {
                        slots.settings.value.distanceMeasurementEnabled && !common.comparisonOwnsSemanticOverlays
                    },
                    onTap = callbacks.onMapTap,
                    onLongPress = callbacks.onMapLongPress,
                    onTwoFingerTap = callbacks.onTwoFingerTap,
                    onMeasurementPointMoved = callbacks.onMeasurementPointMoved,
                    onMeasurementDragChanged = callbacks.onMeasurementDragChanged,
                ),
        )
    }
}

private fun phoneMapOnlineBaseInputs(
    presentation: PhoneMapOnlineBasePresentation,
    slots: PhoneMapOnlineBaseSlots,
): PhoneMapOnlineBaseInputs {
    val common = presentation.common
    return PhoneMapOnlineBaseInputs(
        mapView = { slots.runtime.value.mapView },
        runtime = presentation.runtime,
        locationState = common.location,
        currentMapUiState = { slots.ui.value },
        currentMapSettings = { slots.settings.value },
        tiltDegrees = presentation.tiltDegrees,
        currentUserGestureActive = { slots.gesture.value.isActive },
        compassSource = presentation.compassSource,
        compass = common.compassPresentation,
        locationFresh = common.locationMarkerFresh,
        compassConeTrustworthy = common.compassConeTrustworthy,
        showOverlays = common.handover.baseOverlays,
        comparisonOwnsFollow = common.comparisonOwnsFollowAndCommands,
        comparisonOwnsOverlays = common.comparisonOwnsSemanticOverlays,
        comparisonOwnsCamera = common.comparisonOwnsUserCamera,
        currentOverlays = {
            phoneMapOnlineBaseOverlayState(
                common,
                presentation.runtime,
                presentation.fitSegments,
                PhoneMapOnlineBaseOverlayLive(
                    slots.ui.value,
                    slots.hasFittedGpx.value,
                    slots.routeAnalysis.value,
                    slots.poiSettings.value,
                    slots.measurement.value,
                ),
            )
        },
        storageMoveActive = presentation.storageMoveActive,
        pois = common.pois,
        routePointSelectionPhase = presentation.routePointSelectionPhase,
        currentPoiCreationActive = { slots.poiCreationActive.value },
        location = presentation.location,
        gestures = presentation.gestures,
        zoomHold = presentation.zoomHold,
        currentCameraState = { slots.camera.value },
    )
}

internal data class PhoneMapOnlineBaseInputs(
    val mapView: () -> MapView?,
    val runtime: MapRuntime,
    val locationState: MapLocationState,
    val currentMapUiState: () -> PhoneMapUiState,
    val currentMapSettings: () -> PhoneMapSettings,
    val tiltDegrees: Double,
    val currentUserGestureActive: () -> Boolean,
    val compassSource: PhoneCompassSensorSource,
    val compass: PhoneMapCompassPresentation,
    val locationFresh: Boolean,
    val compassConeTrustworthy: Boolean,
    val showOverlays: Boolean,
    val comparisonOwnsFollow: Boolean,
    val comparisonOwnsOverlays: Boolean,
    val comparisonOwnsCamera: Boolean,
    val currentOverlays: () -> PhoneMapLibreOverlayState,
    val storageMoveActive: Boolean,
    val pois: List<PhoneMapPoi>,
    val routePointSelectionPhase: PhoneMapPointSelectionPhase?,
    val currentPoiCreationActive: () -> Boolean,
    val location: PhoneMapLocation?,
    val gestures: PhoneMapOnlineGestureActions,
    val zoomHold: PhoneMapZoomHold,
    val currentCameraState: () -> PhoneMapCameraState,
)

internal data class PhoneMapOnlineBaseActions(
    val onMapViewDestroyed: (MapView) -> Unit,
    val onCameraInput: () -> Unit,
    val onGpxFitted: () -> Unit,
    val onViewportChanged: (PhoneMapViewport) -> Unit,
    val onPoiSelected: (PhoneMapPoi) -> Unit,
    val onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    val onPositionChanged: (PhoneMapLiveMetricsPosition) -> Unit,
    val onCameraCommandHandled: (Long) -> Unit,
)

@Composable
internal fun phoneMapOnlineBaseContent(
    inputs: PhoneMapOnlineBaseInputs,
    actions: PhoneMapOnlineBaseActions,
    surface: @Composable () -> Unit,
) {
    mapViewLifecycle(inputs.mapView(), actions.onMapViewDestroyed)
    synchronizeOnlineMapPresentation(
        runtime = inputs.runtime,
        locationState = inputs.locationState,
        mapMode = inputs.currentMapUiState().mapMode,
        mapSettings = inputs.currentMapSettings(),
        tiltDegrees = inputs.tiltDegrees,
        userGestureActive = inputs.currentUserGestureActive(),
        compassSource = inputs.compassSource,
        compassPresentation = inputs.compass,
        locationMarkerFresh = inputs.locationFresh,
        compassConeTrustworthy = inputs.compassConeTrustworthy,
        showLocationMarker = inputs.showOverlays,
        ownsLocationFollow = !inputs.comparisonOwnsFollow,
        onCameraInput = actions.onCameraInput,
    )
    phoneMapLibrePrimaryOverlays(
        state = inputs.currentOverlays(),
        fitCallbacks = GpxFitCallbacks(onFitted = actions.onGpxFitted, onCameraInput = actions.onCameraInput),
    )
    if (!inputs.comparisonOwnsOverlays) {
        // Loaded POIs remain visible during a storage move, but their files must not be queried.
        observePoiViewport(
            runtime = inputs.runtime,
            isVisible = inputs.currentMapUiState().contentVisibility.pois && !inputs.storageMoveActive,
            onViewportChanged = actions.onViewportChanged,
        )
        observePoiSelection(
            runtime = inputs.runtime,
            pois = inputs.pois,
            isVisible = inputs.currentMapUiState().contentVisibility.pois && !inputs.storageMoveActive,
            onPoiSelected = actions.onPoiSelected,
        )
    }
    phoneMapOnlineBaseCameraAndSurface(inputs, actions, surface)
}

@Composable
private fun phoneMapOnlineBaseCameraAndSurface(
    inputs: PhoneMapOnlineBaseInputs,
    actions: PhoneMapOnlineBaseActions,
    surface: @Composable () -> Unit,
) {
    observeOnlineCamera(
        runtime = inputs.runtime,
        onCameraChanged = actions.onCameraChanged,
        onUserCameraInput = actions.onCameraInput,
        userInputEnabled = !inputs.comparisonOwnsCamera,
    )
    observeOnlineLiveMapPosition(
        runtime = inputs.runtime,
        enabled =
            !inputs.comparisonOwnsOverlays &&
                (
                    inputs.currentMapSettings().livePointerEnabled ||
                        inputs.routePointSelectionPhase != null ||
                        inputs.currentPoiCreationActive()
                ),
        location = inputs.location,
        markerAnchor = inputs.currentMapSettings().markerAnchor,
        onPositionChanged = actions.onPositionChanged,
    )
    phoneMapOnlineGestures(inputs.runtime, enabled = !inputs.comparisonOwnsCamera, actions = inputs.gestures)
    synchronizeOnlineMapControls(
        runtime = inputs.runtime,
        command = inputs.currentMapUiState().cameraCommand,
        mapSettings = inputs.currentMapSettings(),
        onCameraCommandHandled = actions.onCameraCommandHandled,
        onCameraInput = actions.onCameraInput,
    )
    driveOnlineZoomHold(inputs.runtime, inputs.zoomHold, actions.onCameraInput)
    synchronizeComparisonOnlineCamera(
        runtime = inputs.runtime,
        camera = inputs.currentCameraState().cameraForSynchronization(PhoneMapCameraRenderer.BASE),
    )
    surface()
}
