package com.glancemap.glancemapcompanionapp.map.comparison

import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.map.camera.DriveOnlineZoomHold
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineCamera
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineLiveMapPosition
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.camera.SynchronizeComparisonOnlineCamera
import com.glancemap.glancemapcompanionapp.map.camera.SynchronizeOnlineMapControls
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestures
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxFitCallbacks
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxFitRequest
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.MapViewLifecycle
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreComparisonOverlays
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.SynchronizeOnlineAccuracyCircle
import com.glancemap.glancemapcompanionapp.map.maplibre.synchronizeOnlineMapPresentation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.playback.comparisonPlayback
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiSelection
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiViewport
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapNorthIndicatorMode
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.maplibre.android.maps.MapView

internal data class PhoneMapComparisonEffectsState(
    val mapView: MapView?,
    val runtime: MapRuntime,
    val camera: PhoneMapCameraSnapshot?,
    val location: MapLocationState,
    val mapMode: PhoneMapMode,
    val mapSettings: PhoneMapSettings,
    val tiltDegrees: Double,
    val userGestureActive: Boolean,
    val compassSource: PhoneCompassSensorSource,
    val compass: PhoneMapCompassPresentation,
    val locationFresh: Boolean,
    val compassConeTrustworthy: Boolean,
    val showOverlays: Boolean,
    val opacity: Float,
    val ownsLocationFollow: Boolean,
    val overlays: PhoneMapLibreOverlayState,
    val fitRequest: GpxFitRequest,
)

internal data class PhoneMapComparisonEffectsActions(
    val onMapViewDestroyed: (MapView) -> Unit,
    val onCameraInput: () -> Unit,
    val onGpxFitted: () -> Unit,
)

internal data class PhoneMapComparisonPresentationInputs(
    val mapView: () -> MapView?,
    val runtime: MapRuntime,
    val currentCameraState: () -> PhoneMapCameraState,
    val common: PhoneMapOfflineSurfaceInputs,
    val currentMapUiState: () -> PhoneMapUiState,
    val currentMapSettings: () -> PhoneMapSettings,
    val tiltDegrees: Double,
    val currentUserGestureActive: () -> Boolean,
    val compassSource: PhoneCompassSensorSource,
    val comparisonActive: Boolean,
    val currentHasFittedGpx: () -> Boolean,
    val fitSegments: List<PhoneMapRouteSegment>,
    val currentRouteAnalysis: () -> PhoneMapRouteAnalysis?,
    val currentPoiSettings: () -> PhoneMapPoiSettings,
    val currentMeasurement: () -> PhoneMapDistanceMeasurement?,
    val comparisonOwnsInitialFit: Boolean,
)

internal fun phoneMapComparisonEffectsState(
    inputs: PhoneMapComparisonPresentationInputs,
): PhoneMapComparisonEffectsState =
    PhoneMapComparisonEffectsState(
        mapView = inputs.mapView(),
        runtime = inputs.runtime,
        camera = inputs.currentCameraState().cameraForSynchronization(PhoneMapCameraRenderer.COMPARISON),
        location = inputs.common.location,
        mapMode = inputs.currentMapUiState().mapMode,
        mapSettings = inputs.currentMapSettings(),
        tiltDegrees = inputs.tiltDegrees,
        userGestureActive = inputs.currentUserGestureActive(),
        compassSource = inputs.compassSource,
        compass = inputs.common.compassPresentation,
        locationFresh = inputs.common.locationMarkerFresh,
        compassConeTrustworthy = inputs.common.compassConeTrustworthy,
        showOverlays = inputs.common.handover.comparisonOverlays,
        opacity = if (inputs.comparisonActive) inputs.common.comparisonOpacity else 0f,
        ownsLocationFollow = inputs.common.comparisonOwnsFollowAndCommands,
        overlays =
            PhoneMapLibreOverlayState(
                runtime = inputs.runtime,
                gpx = inputs.common.gpx,
                overlaysVisible = inputs.common.handover.comparisonOverlays,
                hasFittedGpx = inputs.currentHasFittedGpx(),
                fitSegments = inputs.fitSegments,
                routeAnalysis = inputs.currentRouteAnalysis(),
                pois = inputs.common.pois,
                poisVisible = inputs.currentMapUiState().contentVisibility.pois,
                poiSettings = inputs.currentPoiSettings(),
                selectionMarkers = inputs.common.pointSelectionMarkers,
                measurement = inputs.currentMeasurement(),
                playback = inputs.common.comparisonPlayback(),
                weather = inputs.common.weather,
            ),
        fitRequest =
            GpxFitRequest(
                segments = inputs.fitSegments,
                isRequested = inputs.fitSegments.isNotEmpty() && inputs.comparisonActive,
                isOwner = inputs.comparisonOwnsInitialFit,
            ),
    )

internal data class PhoneMapOnlineComparisonSlots(
    val presentation: @Composable () -> Unit,
    val cameraAndPosition: @Composable () -> Unit,
    val pois: @Composable () -> Unit,
    val gestures: @Composable () -> Unit,
    val offlineBaseControls: @Composable () -> Unit,
)

internal data class PhoneMapOnlineComparisonObserverInputs(
    val runtime: MapRuntime,
    val currentMapUiState: () -> PhoneMapUiState,
    val currentMapSettings: () -> PhoneMapSettings,
    val routePointSelectionPhase: PhoneMapPointSelectionPhase?,
    val currentPoiCreationActive: () -> Boolean,
    val location: PhoneMapLocation?,
    val storageMoveActive: Boolean,
    val pois: List<PhoneMapPoi>,
    val zoomHold: PhoneMapZoomHold,
    val gestures: PhoneMapOnlineGestureActions,
)

internal data class PhoneMapOnlineComparisonObserverActions(
    val onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    val onCameraInput: () -> Unit,
    val onPositionChanged: (PhoneMapLiveMetricsPosition) -> Unit,
    val onViewportChanged: (PhoneMapViewport) -> Unit,
    val onPoiSelected: (PhoneMapPoi) -> Unit,
    val onCameraCommandHandled: (Long) -> Unit,
)

internal fun phoneMapOnlineComparisonSlots(
    inputs: PhoneMapOnlineComparisonObserverInputs,
    actions: PhoneMapOnlineComparisonObserverActions,
    presentation: @Composable () -> Unit,
): PhoneMapOnlineComparisonSlots =
    PhoneMapOnlineComparisonSlots(
        presentation = presentation,
        cameraAndPosition = {
            ObserveOnlineCamera(inputs.runtime, actions.onCameraChanged, actions.onCameraInput)
            ObserveOnlineLiveMapPosition(
                runtime = inputs.runtime,
                enabled =
                    inputs.currentMapSettings().livePointerEnabled ||
                        inputs.routePointSelectionPhase != null ||
                        inputs.currentPoiCreationActive(),
                location = inputs.location,
                markerAnchor = inputs.currentMapSettings().markerAnchor,
                onPositionChanged = actions.onPositionChanged,
            )
        },
        pois = {
            ObservePoiViewport(
                runtime = inputs.runtime,
                isVisible = inputs.currentMapUiState().contentVisibility.pois && !inputs.storageMoveActive,
                onViewportChanged = actions.onViewportChanged,
            )
            ObservePoiSelection(
                runtime = inputs.runtime,
                pois = inputs.pois,
                isVisible = inputs.currentMapUiState().contentVisibility.pois && !inputs.storageMoveActive,
                onPoiSelected = actions.onPoiSelected,
            )
        },
        gestures = { PhoneMapOnlineGestures(inputs.runtime, enabled = true, actions = inputs.gestures) },
        offlineBaseControls = {
            SynchronizeOnlineMapControls(
                runtime = inputs.runtime,
                command = inputs.currentMapUiState().cameraCommand,
                mapSettings = inputs.currentMapSettings(),
                onCameraCommandHandled = actions.onCameraCommandHandled,
                onCameraInput = actions.onCameraInput,
            )
            DriveOnlineZoomHold(inputs.runtime, inputs.zoomHold, actions.onCameraInput)
        },
    )

@Composable
internal fun PhoneMapOnlineComparisonContent(
    active: Boolean,
    onlineBase: Boolean,
    slots: PhoneMapOnlineComparisonSlots,
    surface: @Composable () -> Unit,
) {
    slots.presentation()
    if (active) {
        if (onlineBase) {
            slots.cameraAndPosition()
            slots.pois()
        } else {
            slots.pois()
            slots.cameraAndPosition()
        }
        slots.gestures()
        if (!onlineBase) slots.offlineBaseControls()
    }
    surface()
}

@Composable
internal fun PhoneMapComparisonEffects(
    state: PhoneMapComparisonEffectsState,
    actions: PhoneMapComparisonEffectsActions,
) {
    MapViewLifecycle(state.mapView, actions.onMapViewDestroyed)
    SynchronizeComparisonOnlineCamera(state.runtime, state.camera)
    synchronizeOnlineMapPresentation(
        runtime = state.runtime,
        locationState = state.location,
        mapMode = state.mapMode,
        mapSettings = state.mapSettings.copy(northIndicatorMode = PhoneMapNorthIndicatorMode.NEVER),
        tiltDegrees = state.tiltDegrees,
        userGestureActive = state.userGestureActive,
        compassSource = state.compassSource,
        compassPresentation = state.compass,
        locationMarkerFresh = state.locationFresh,
        compassConeTrustworthy = state.compassConeTrustworthy,
        showLocationMarker = state.showOverlays,
        terrainOpacity = state.opacity,
        ownsLocationFollow = state.ownsLocationFollow,
        rendererRole = PhoneMapCameraRenderer.COMPARISON,
        onCameraInput = actions.onCameraInput,
    )
    SynchronizeOnlineAccuracyCircle(
        runtime = state.runtime,
        locationState = state.location,
        mapSettings = state.mapSettings,
        showLocationMarker = state.showOverlays,
    )
    PhoneMapLibreComparisonOverlays(
        state = state.overlays,
        fitRequest = state.fitRequest,
        fitCallbacks = GpxFitCallbacks(onFitted = actions.onGpxFitted, onCameraInput = actions.onCameraInput),
        rasterOpacity = state.opacity,
    )
}
