package com.glancemap.glancemapcompanionapp.map.online

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.camera.DriveOnlineZoomHold
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineCamera
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineLiveMapPosition
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.camera.SynchronizeComparisonOnlineCamera
import com.glancemap.glancemapcompanionapp.map.camera.SynchronizeOnlineMapControls
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.conditions.MaintainPhoneConditions
import com.glancemap.glancemapcompanionapp.map.conditions.SynchronizePhoneConditions
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapOnlineBuildTelemetry
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestures
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineGestureState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxFitCallbacks
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.MapViewLifecycle
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreActiveSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibrePrimaryOverlays
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRole
import com.glancemap.glancemapcompanionapp.map.maplibre.PublishOnlineCameraAfterPlayback
import com.glancemap.glancemapcompanionapp.map.maplibre.SynchronizeOnlineAccuracyCircle
import com.glancemap.glancemapcompanionapp.map.maplibre.synchronizeOnlineMapPresentation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineCallbackActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.playback.PhoneMapPlaybackInput
import com.glancemap.glancemapcompanionapp.map.playback.basePlayback
import com.glancemap.glancemapcompanionapp.map.playback.zooming
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiSelection
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiViewport
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererSurface
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererSurfaceActions
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererSurfaceState
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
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
        playback = common.basePlayback(),
        weather = common.weather,
    )

@Composable
internal fun PhoneMapOnlineBaseRenderer(
    presentation: PhoneMapOnlineBasePresentation,
    slots: PhoneMapOnlineBaseSlots,
    callbacks: PhoneMapOfflineCallbackActions,
) {
    val common = presentation.common
    MaintainPhoneConditions(visible = presentation.visible)
    PhoneMapOnlineBuildTelemetry(slots.settings.value)
    PhoneMapOnlineBaseContent(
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
        PhoneMapRendererSurface(
            state =
                PhoneMapRendererSurfaceState(
                    role = PhoneMapLibreRendererRole.BASE,
                    mapMode = slots.ui.value.mapMode,
                    camera = { common.cameraState().camera },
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
        playback = common.basePlayback(),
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
    val playback: PhoneMapPlaybackInput?,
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
internal fun PhoneMapOnlineBaseContent(
    inputs: PhoneMapOnlineBaseInputs,
    actions: PhoneMapOnlineBaseActions,
    surface: @Composable () -> Unit,
) {
    MapViewLifecycle(inputs.mapView(), actions.onMapViewDestroyed)
    SynchronizePhoneConditions(inputs.runtime)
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
    SynchronizeOnlineAccuracyCircle(
        runtime = inputs.runtime,
        locationState = inputs.locationState,
        mapSettings = inputs.currentMapSettings(),
        showLocationMarker = inputs.showOverlays,
    )
    PhoneMapLibrePrimaryOverlays(
        state = inputs.currentOverlays(),
        fitCallbacks = GpxFitCallbacks(onFitted = actions.onGpxFitted, onCameraInput = actions.onCameraInput),
    )
    if (!inputs.comparisonOwnsOverlays) {
        // Loaded POIs remain visible during a storage move, but their files must not be queried.
        ObservePoiViewport(
            runtime = inputs.runtime,
            isVisible =
                inputs.currentMapUiState().contentVisibility.pois &&
                    !inputs.storageMoveActive &&
                    inputs.playback?.hidesCamera != true,
            onViewportChanged = actions.onViewportChanged,
        )
        ObservePoiSelection(
            runtime = inputs.runtime,
            pois = inputs.pois,
            isVisible = inputs.currentMapUiState().contentVisibility.pois && !inputs.storageMoveActive,
            onPoiSelected = actions.onPoiSelected,
        )
    }
    PhoneMapOnlineBaseCameraAndSurface(inputs, actions, surface)
}

@Composable
private fun PhoneMapOnlineBaseCameraAndSurface(
    inputs: PhoneMapOnlineBaseInputs,
    actions: PhoneMapOnlineBaseActions,
    surface: @Composable () -> Unit,
) {
    ObserveOnlineCamera(
        runtime = inputs.runtime,
        onCameraChanged = { camera -> if (inputs.playback?.hidesCamera != true) actions.onCameraChanged(camera) },
        onUserCameraInput = actions.onCameraInput,
        userInputEnabled = !inputs.comparisonOwnsCamera,
    )
    PublishOnlineCameraAfterPlayback(inputs.runtime, inputs.playback, actions.onCameraChanged)
    ObserveOnlineLiveMapPosition(
        runtime = inputs.runtime,
        enabled =
            !inputs.comparisonOwnsOverlays &&
                inputs.playback?.hidesCamera != true &&
                (
                    inputs.currentMapSettings().livePointerEnabled ||
                        inputs.routePointSelectionPhase != null ||
                        inputs.currentPoiCreationActive()
                ),
        location = inputs.location,
        markerAnchor = inputs.currentMapSettings().markerAnchor,
        onPositionChanged = actions.onPositionChanged,
    )
    PhoneMapOnlineGestures(inputs.runtime, enabled = !inputs.comparisonOwnsCamera, actions = inputs.gestures)
    SynchronizeOnlineMapControls(
        runtime = inputs.runtime,
        command = inputs.playback.zooming(inputs.currentMapUiState().cameraCommand),
        mapSettings = inputs.currentMapSettings(),
        onCameraCommandHandled = actions.onCameraCommandHandled,
        onCameraInput = actions.onCameraInput,
    )
    DriveOnlineZoomHold(inputs.runtime, inputs.zoomHold, actions.onCameraInput)
    // Null while this map leads, so its own moves compose nothing here.
    val followedCamera by remember(inputs.currentCameraState) {
        derivedStateOf { inputs.currentCameraState().cameraForSynchronization(PhoneMapCameraRenderer.BASE) }
    }
    SynchronizeComparisonOnlineCamera(runtime = inputs.runtime, camera = followedCamera)
    surface()
}
