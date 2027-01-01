package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.camera.DriveOnlineZoomHold
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineCamera
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineLiveMapPosition
import com.glancemap.glancemapcompanionapp.map.camera.SynchronizeComparisonOnlineCamera
import com.glancemap.glancemapcompanionapp.map.camera.SynchronizeOnlineMapControls
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapLibreSurfaceMode
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.conditions.SynchronizePhoneConditions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestures
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineGestureState
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxFitCallbacks
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.MapViewLifecycle
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibrePrimaryOverlays
import com.glancemap.glancemapcompanionapp.map.maplibre.PublishOnlineCameraAfterPlayback
import com.glancemap.glancemapcompanionapp.map.maplibre.SynchronizeOnlineRasterOpacity
import com.glancemap.glancemapcompanionapp.map.maplibre.mapSurface
import com.glancemap.glancemapcompanionapp.map.maplibre.synchronizeOnlineMapPresentation
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapSurfaceState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapsforgeCallbacks
import com.glancemap.glancemapcompanionapp.map.playback.zooming
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiSelection
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiViewport
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun MbtilesRenderer(
    presentation: PhoneMapOfflineRendererPresentation,
    map: PhoneOfflineMap,
    compassSource: PhoneCompassSensorSource,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var prepared by remember(map.rendererIdentity) { mutableStateOf<PreparedMbtiles?>(null) }
    val callbacks by rememberUpdatedState(presentation.callbacks)
    DisposableEffect(map.rendererIdentity, context.cacheDir) {
        var disposed = false
        scope.launch(Dispatchers.IO) {
            val result =
                prepareMbtiles(map.file, context.cacheDir, openMapTilesStyle = {
                    context.assets
                        .open(OPEN_MAP_TILES_STYLE_ASSET)
                        .bufferedReader()
                        .use { it.readText() }
                })
            withContext(NonCancellable) {
                val discard =
                    withContext(Dispatchers.Main) {
                        when {
                            disposed -> true
                            result == null -> {
                                callbacks.onMapError(PhoneOfflineMapError.INVALID)
                                false
                            }
                            else -> {
                                MbtilesCredits.record(map.rendererIdentity, result.credit)
                                prepared = result
                                false
                            }
                        }
                    }
                if (discard) result?.close()
            }
        }
        onDispose {
            disposed = true
            prepared?.let { closing -> scope.launch(Dispatchers.IO + NonCancellable) { closing.close() } }
            prepared = null
        }
    }
    prepared?.let { MbtilesMapContent(presentation, map, compassSource, it) }
}

@Composable
private fun MbtilesMapContent(
    presentation: PhoneMapOfflineRendererPresentation,
    map: PhoneOfflineMap,
    compassSource: PhoneCompassSensorSource,
    prepared: PreparedMbtiles,
) {
    val state = presentation.state
    val runtimeSlot = remember(prepared) { mutableStateOf(MapRuntime()) }
    var runtime by runtimeSlot
    val gestures = remember { mutableStateOf(PhoneOnlineGestureState()) }
    val provider =
        remember(prepared) {
            OnlineMapProvider(
                id = "local-mbtiles",
                displayName = map.displayName,
                attribution =
                    listOfNotNull(
                        prepared.attribution?.takeIf(String::isNotBlank) ?: map.displayName,
                        prepared.styleCredit,
                    ).joinToString(" | "),
                styleUrl =
                    "file://" +
                        prepared.style
                            .toURI()
                            .toASCIIString()
                            .removePrefix("file:"),
            )
        }
    MapViewLifecycle(runtime.mapView) { runtime = runtime.invalidate(it) }
    MbtilesMapEffects(presentation, compassSource, runtime, gestures.value)
    MbtilesRelief(runtime, prepared, map.rendererIdentity, state)
    if (presentation.role == PhoneOfflineMapRendererRole.BASE) SynchronizePhoneConditions(runtime)
    PhoneMapOnlineGestures(
        runtime = runtime,
        enabled = state.isInteractive,
        actions = mbtilesGestureActions(state, gestures, presentation.callbacks),
    )
    MbtilesMapSurface(presentation, provider, prepared.minCameraZoom, runtimeSlot)
}

internal fun mbtilesGestureActions(
    state: PhoneOfflineMapSurfaceState,
    gestures: MutableState<PhoneOnlineGestureState>,
    callbacks: PhoneOfflineMapsforgeCallbacks,
): PhoneMapOnlineGestureActions =
    PhoneMapOnlineGestureActions(
        shouldSuppressPan = {
            // While a flyover keeps its marker centred, two fingers zoom around it and only one finger drags away.
            val zoomsFlyover = gestures.value.isScaleOrRotateActive && state.playback?.follows == true
            zoomsFlyover || gestures.value.shouldSuppressPan(state.gestureMapMode.follow)
        },
        onGestureActiveChanged = { type, active -> gestures.value = gestures.value.withActive(type, active) },
        onUserPan = callbacks.onUserPan,
        onUserRotation = callbacks.onUserRotation,
    )

@Composable
private fun MbtilesMapSurface(
    presentation: PhoneMapOfflineRendererPresentation,
    provider: OnlineMapProvider,
    minCameraZoom: Double,
    runtimeSlot: MutableState<MapRuntime>,
) {
    val state = presentation.state
    val callbacks = presentation.callbacks
    var runtime by runtimeSlot
    val initialCamera =
        if (state.transparentBackground) {
            state.initialCamera
        } else {
            // Below its lowest level the file has nothing to show and the map would open empty.
            state.initialCamera.copy(zoom = state.initialCamera.zoom.coerceAtLeast(minCameraZoom))
        }
    mapSurface(
        mapMode = state.gestureMapMode,
        initialCamera = { initialCamera },
        onlineSource = PhoneOnlineMapSource.OPEN_TOPO,
        onlineProvider = provider,
        surfaceMode =
            if (state.transparentBackground) {
                PhoneMapLibreSurfaceMode.COMPARISON
            } else {
                PhoneMapLibreSurfaceMode.PRIMARY
            },
        isInteractive = state.isInteractive,
        isVisible = presentation.visible,
        isMeasurementEnabled = { state.measurementEnabled },
        onMapTap = callbacks.onMapTap,
        onMapLongPress = callbacks.onMapLongPress,
        onTwoFingerTap = callbacks.onTwoFingerTap,
        onMeasurementPointMoved = callbacks.onMeasurementPointMoved,
        onMeasurementDragChanged = callbacks.onMeasurementDragChanged,
        distanceMeasurement = state.distanceMeasurement,
        onMapViewCreated = { view ->
            runtime = runtime.beginMapView(view, provider.id)
            runtime.generation.renderer
        },
        currentGeneration = { runtime.generation.renderer },
        onStyleReplacementRequested = { renderer, _, nextProvider ->
            val next = runtime.beginStyleReplacement(renderer.mapView, nextProvider.id)
            if (next.generation.renderer == renderer.generation) {
                null
            } else {
                runtime = next
                next.generation.renderer
            }
        },
        isRendererCurrent = { runtime.acceptsRendererCallback(it.generation, it.mapView) },
        onMapReady = { view, map -> runtime = runtime.acceptMapReady(view, map) },
        onStyleReady = { generation, view, map -> runtime = runtime.acceptStyleReady(generation, view, map) },
        onRendererFailure = { callbacks.onMapError(PhoneOfflineMapError.INVALID) },
        onRendererRecovered = { _, _ -> },
    )
}

@Composable
private fun MbtilesMapEffects(
    presentation: PhoneMapOfflineRendererPresentation,
    compassSource: PhoneCompassSensorSource,
    runtime: MapRuntime,
    gestures: PhoneOnlineGestureState,
) {
    val state = presentation.state
    val callbacks = presentation.callbacks
    val playback = state.playback
    synchronizeOnlineMapPresentation(
        runtime = runtime,
        locationState = MapLocationState(state.hasLocationPermission, state.location),
        mapMode = state.mapMode,
        mapSettings = state.mapSettings.copy(hillShadingEnabled = false),
        tiltDegrees = 0.0,
        userGestureActive = gestures.isActive,
        compassSource = compassSource,
        compassPresentation = state.compassPresentation,
        locationMarkerFresh = state.locationMarkerFresh,
        compassConeTrustworthy = state.compassConeTrustworthy,
        onCameraInput = callbacks.onUserCameraInput,
    )
    MbtilesMapOverlays(presentation, runtime)
    SynchronizeOnlineRasterOpacity(runtime, state.baseLayerOpacity)
    ObservePoiViewport(runtime, state.isInteractive && playback?.hidesCamera != true, callbacks.onViewportChanged)
    ObservePoiSelection(runtime, state.pois, state.isInteractive, callbacks.onPoiSelected)
    ObserveOnlineCamera(
        runtime = runtime,
        onCameraChanged = { camera -> if (playback?.hidesCamera != true) callbacks.onCameraChanged(camera) },
        onUserCameraInput = callbacks.onUserCameraInput,
        userInputEnabled = state.isInteractive,
    )
    PublishOnlineCameraAfterPlayback(runtime, playback, callbacks.onCameraChanged)
    ObserveOnlineLiveMapPosition(
        runtime = runtime,
        enabled = state.isInteractive && playback?.hidesCamera != true,
        location = state.location,
        markerAnchor = state.mapSettings.markerAnchor,
        onPositionChanged = callbacks.onLiveMapPositionChanged,
    )
    SynchronizeOnlineMapControls(
        runtime,
        playback.zooming(state.cameraCommand),
        state.mapSettings,
        callbacks.onCameraCommandHandled,
        callbacks.onUserCameraInput,
    )
    DriveOnlineZoomHold(runtime, presentation.zoomHold, callbacks.onUserCameraInput)
    SynchronizeComparisonOnlineCamera(runtime, state.cameraOverride)
}

@Composable
private fun MbtilesMapOverlays(
    presentation: PhoneMapOfflineRendererPresentation,
    runtime: MapRuntime,
) {
    val state = presentation.state
    val gpx =
        GpxOverlayState(
            overlays = state.gpxOverlays,
            segments = state.gpxOverlays.flatMap { it.segments },
            isVisible = true,
            settings = state.gpxSettings,
        )
    PhoneMapLibrePrimaryOverlays(
        PhoneMapLibreOverlayState(
            runtime,
            gpx,
            true,
            true,
            emptyList(),
            state.routeAnalysis,
            state.pois,
            true,
            state.poiSettings,
            state.pointSelectionMarkers,
            state.distanceMeasurement,
            state.playback,
        ),
        GpxFitCallbacks(onFitted = {}, onCameraInput = presentation.callbacks.onUserCameraInput),
    )
}

private const val OPEN_MAP_TILES_STYLE_ASSET = "mbtiles-vector/style.json"
