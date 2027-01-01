package com.glancemap.glancemapcompanionapp.map.comparison

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineGestureState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreActiveSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRole
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineCallbackActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererSurface
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererSurfaceActions
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererSurfaceState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapComparisonCoordinatorSnapshot(
    val common: PhoneMapOfflineSurfaceInputs,
    val runtime: MapRuntime,
    val tiltDegrees: Double,
    val compassSource: PhoneCompassSensorSource,
    val comparisonActive: Boolean,
    val fitSegments: List<PhoneMapRouteSegment>,
    val comparisonOwnsInitialFit: Boolean,
    val routePointSelectionPhase: PhoneMapPointSelectionPhase?,
    val location: PhoneMapLocation?,
    val storageMoveActive: Boolean,
    val zoomHold: PhoneMapZoomHold,
    val gestures: PhoneMapOnlineGestureActions,
    val camera: () -> PhoneMapCameraSnapshot,
    val provider: OnlineMapProvider,
    val visible: Boolean,
    val activeSource: PhoneMapLibreActiveSource,
)

internal data class PhoneMapComparisonCoordinatorSlots(
    val runtime: MutableState<MapRuntime>,
    val camera: State<PhoneMapCameraState>,
    val ui: MutableState<PhoneMapUiState>,
    val settings: State<PhoneMapSettings>,
    val gesture: State<PhoneOnlineGestureState>,
    val hasFittedGpx: MutableState<Boolean>,
    val analysis: State<PhoneMapRouteAnalysis?>,
    val poiSettings: State<PhoneMapPoiSettings>,
    val measurement: State<PhoneMapDistanceMeasurement?>,
    val poiCreationActive: State<Boolean>,
    val livePosition: MutableState<PhoneMapLiveMetricsPosition?>,
    val errors: MutableState<PhoneMapLibreRenderErrorState>,
)

internal data class PhoneMapComparisonCoordinatorCallbacks(
    val onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    val onCameraInput: () -> Unit,
    val onViewportChanged: (PhoneMapViewport) -> Unit,
    val onPoiSelected: (PhoneMapPoi) -> Unit,
)

internal fun phoneMapComparisonSurfaceState(
    snapshot: PhoneMapComparisonCoordinatorSnapshot,
    slots: PhoneMapComparisonCoordinatorSlots,
    comparison: PhoneMapComparisonLayer.Online,
    attribution: String?,
): PhoneMapRendererSurfaceState =
    PhoneMapRendererSurfaceState(
        role = PhoneMapLibreRendererRole.COMPARISON,
        mapMode = slots.ui.value.mapMode,
        camera = snapshot.camera,
        source = comparison.source,
        provider = snapshot.provider,
        attribution = attribution,
        active = snapshot.comparisonActive,
        visible = snapshot.visible,
        measurement = slots.measurement.value,
        activeSource = snapshot.activeSource,
    )

@Composable
internal fun PhoneMapComparisonSurface(
    snapshot: PhoneMapComparisonCoordinatorSnapshot,
    slots: PhoneMapComparisonCoordinatorSlots,
    callbacks: PhoneMapOfflineCallbackActions,
    comparison: PhoneMapComparisonLayer.Online,
    attribution: String?,
) {
    PhoneMapRendererSurface(
        state = phoneMapComparisonSurfaceState(snapshot, slots, comparison, attribution),
        actions =
            PhoneMapRendererSurfaceActions(
                runtime = { slots.runtime.value },
                setRuntime = { slots.runtime.value = it },
                errors = { slots.errors.value },
                setErrors = { slots.errors.value = it },
                measurementEnabled = { slots.settings.value.distanceMeasurementEnabled && snapshot.comparisonActive },
                onTap = callbacks.onMapTap,
                onLongPress = callbacks.onMapLongPress,
                onTwoFingerTap = callbacks.onTwoFingerTap,
                onMeasurementPointMoved = callbacks.onMeasurementPointMoved,
                onMeasurementDragChanged = callbacks.onMeasurementDragChanged,
            ),
    )
}

internal fun phoneMapComparisonPresentationInputs(
    snapshot: PhoneMapComparisonCoordinatorSnapshot,
    slots: PhoneMapComparisonCoordinatorSlots,
): PhoneMapComparisonPresentationInputs =
    PhoneMapComparisonPresentationInputs(
        mapView = { slots.runtime.value.mapView },
        runtime = snapshot.runtime,
        currentCameraState = { slots.camera.value },
        common = snapshot.common,
        currentMapUiState = { slots.ui.value },
        currentMapSettings = { slots.settings.value },
        tiltDegrees = snapshot.tiltDegrees,
        currentUserGestureActive = { slots.gesture.value.isActive },
        compassSource = snapshot.compassSource,
        comparisonActive = snapshot.comparisonActive,
        currentHasFittedGpx = { slots.hasFittedGpx.value },
        fitSegments = snapshot.fitSegments,
        currentRouteAnalysis = { slots.analysis.value },
        currentPoiSettings = { slots.poiSettings.value },
        currentMeasurement = { slots.measurement.value },
        comparisonOwnsInitialFit = snapshot.comparisonOwnsInitialFit,
    )

internal fun phoneMapComparisonCoordinator(
    snapshot: PhoneMapComparisonCoordinatorSnapshot,
    slots: PhoneMapComparisonCoordinatorSlots,
    callbacks: PhoneMapComparisonCoordinatorCallbacks,
): PhoneMapOnlineComparisonSlots =
    phoneMapOnlineComparisonSlots(
        inputs =
            PhoneMapOnlineComparisonObserverInputs(
                runtime = snapshot.runtime,
                currentMapUiState = { slots.ui.value },
                currentMapSettings = { slots.settings.value },
                routePointSelectionPhase = snapshot.routePointSelectionPhase,
                currentPoiCreationActive = { slots.poiCreationActive.value },
                location = snapshot.location,
                storageMoveActive = snapshot.storageMoveActive,
                pois = snapshot.common.pois,
                zoomHold = snapshot.zoomHold,
                gestures = snapshot.gestures,
            ),
        actions =
            PhoneMapOnlineComparisonObserverActions(
                onCameraChanged = callbacks.onCameraChanged,
                onCameraInput = callbacks.onCameraInput,
                onPositionChanged = { slots.livePosition.value = it },
                onViewportChanged = callbacks.onViewportChanged,
                onPoiSelected = callbacks.onPoiSelected,
                onCameraCommandHandled = { slots.ui.value = slots.ui.value.consumeCommand(it) },
            ),
        presentation = {
            PhoneMapComparisonEffects(
                state = phoneMapComparisonEffectsState(phoneMapComparisonPresentationInputs(snapshot, slots)),
                actions =
                    PhoneMapComparisonEffectsActions(
                        onMapViewDestroyed = { slots.runtime.value = slots.runtime.value.invalidate(it) },
                        onCameraInput = callbacks.onCameraInput,
                        onGpxFitted = { slots.hasFittedGpx.value = true },
                    ),
            )
        },
    )
