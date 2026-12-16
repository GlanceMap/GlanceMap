package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapFullHeightRenderer
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapOrientationTelemetry
import com.glancemap.glancemapcompanionapp.map.diagnostics.orientationDiagnosticSample
import com.glancemap.glancemapcompanionapp.map.diagnostics.setPhoneMapSurfaceVisible
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gestures.drive
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import kotlin.math.abs

internal data class PhoneOfflineMapsforgeCallbacks(
    val onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    val onUserCameraInput: () -> Unit = {},
    val onLiveMapPositionChanged: (PhoneMapLiveMetricsPosition) -> Unit,
    val onViewportChanged: (PhoneMapViewport) -> Unit,
    val onPoiSelected: (PhoneMapPoi) -> Unit,
    val onMapTap: (PhoneMapCoordinate) -> Unit,
    /** A confirmed single tap that no overlay (POI marker, GPX) consumed; never a double-tap zoom. */
    val onMapFeatureTap: (PhoneOfflineMapFeatureQuery) -> Unit = {},
    val onMapLongPress: (PhoneMapCoordinate) -> Unit,
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit = { _, _ -> },
    val onMeasurementDragChanged: (Int?) -> Unit = {},
    val onUserPan: (Float) -> Unit,
    val onUserRotation: (Float) -> Unit,
    val onCameraCommandHandled: (Long) -> Unit,
    val onMapError: (PhoneOfflineMapError) -> Unit,
    val onLocationFollowUnavailable: () -> Unit,
)

internal data class PhoneOfflineMapSurfaceState(
    val map: PhoneOfflineMap,
    val themeConfig: PhoneOfflineThemeConfig,
    val initialCamera: PhoneMapCameraSnapshot,
    val transparentBackground: Boolean = false,
    val isInteractive: Boolean = true,
    val measurementEnabled: Boolean = true,
    val cameraOverride: PhoneMapCameraSnapshot? = null,
    val mapSettings: PhoneMapSettings = PhoneMapSettings(),
    val baseLayerOpacity: Float = 1f,
    val terrainDataVersion: Long = 0L,
    val hasTerrainData: Boolean = false,
    val gpxOverlays: List<PhoneMapGpxOverlay>,
    val gpxSettings: PhoneMapGpxSettings = PhoneMapGpxSettings(),
    val routeAnalysis: PhoneMapRouteAnalysis? = null,
    val pointSelectionMarkers: List<PhoneMapPointSelectionMarker> = emptyList(),
    val distanceMeasurement: PhoneMapDistanceMeasurement? = null,
    val pois: List<PhoneMapPoi>,
    val poiSettings: PhoneMapPoiSettings = PhoneMapPoiSettings(),
    val mapMode: PhoneMapMode,
    val gestureMapMode: PhoneMapMode = mapMode,
    val cameraCommand: PhoneMapCameraCommand?,
    val compassPresentation: PhoneMapCompassPresentation = phoneMapCompassPresentation(mapMode, null),
    val location: PhoneMapLocation? = null,
    val locationMarkerFresh: Boolean = false,
    val compassConeTrustworthy: Boolean = false,
    val hasLocationPermission: Boolean = false,
    /** Read through [withLiveMarker] only in the AndroidView update, so a move never recomposes the surface. */
    val liveMarker: State<PhoneMapPointSelectionMarker?>? = null,
) {
    /** The state to draw now: the live marker's current place joins the other markers. */
    fun withLiveMarker(): PhoneOfflineMapSurfaceState {
        val marker = liveMarker?.value ?: return this
        return copy(pointSelectionMarkers = pointSelectionMarkers + marker)
    }
}

internal fun PhoneOfflineMapSurfaceState.isOpacityOnlyChangeFrom(previous: PhoneOfflineMapSurfaceState?): Boolean =
    previous != null &&
        baseLayerOpacity != previous.baseLayerOpacity &&
        copy(baseLayerOpacity = previous.baseLayerOpacity) == previous

internal fun PhoneOfflineMapSurfaceState.hasSameBaseRequestAs(other: PhoneOfflineMapSurfaceState?): Boolean =
    other != null &&
        map.rendererIdentity == other.map.rendererIdentity &&
        themeConfig == other.themeConfig

/** Bearing echoes are camera observations, not changes to tiles, overlays, or location. */
internal fun PhoneOfflineMapSurfaceState.hasOnlyCompassChangesFrom(previous: PhoneOfflineMapSurfaceState?): Boolean =
    previous != null &&
        copy(
            compassPresentation = previous.compassPresentation,
            initialCamera = initialCamera.copy(bearingDegrees = previous.initialCamera.bearingDegrees),
        ) == previous

/** Camera, heading and transparency changes do not change the location layer. */
internal fun PhoneOfflineMapSurfaceState.needsLocationUpdateFrom(previous: PhoneOfflineMapSurfaceState?): Boolean =
    previous == null ||
        map != previous.map ||
        location != previous.location ||
        mapMode.follow != previous.mapMode.follow ||
        gestureMapMode.follow != previous.gestureMapMode.follow ||
        hasLocationPermission != previous.hasLocationPermission ||
        mapSettings.markerStyle != previous.mapSettings.markerStyle ||
        locationMarkerFresh != previous.locationMarkerFresh ||
        compassConeTrustworthy != previous.compassConeTrustworthy

internal fun phoneOfflineBaseLayerOpacityUpdate(
    currentAlpha: Float,
    requestedOpacity: Float,
): Float? {
    val clampedOpacity = requestedOpacity.coerceIn(0f, 1f)
    return clampedOpacity.takeIf { abs(currentAlpha - it) > 0.001f }
}

/** Mapsforge clears its destination canvas; contain that clear before blending over another map. */
internal fun Modifier.phoneOfflineMapCompositing(transparentBackground: Boolean): Modifier {
    if (!transparentBackground) return this
    return graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
}

private fun offlineSurfaceDetail(
    role: PhoneOfflineMapRendererRole,
    renderActive: Boolean,
): String = "surface=offline role=${role.name.lowercase()} render_active=$renderActive"

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
@Composable
internal fun OfflineMapSurface(
    state: PhoneOfflineMapSurfaceState,
    callbacks: PhoneOfflineMapsforgeCallbacks,
    modifier: Modifier = Modifier.fillMaxSize(),
    isVisible: Boolean = true,
    rendererRole: PhoneOfflineMapRendererRole = PhoneOfflineMapRendererRole.BASE,
    zoomHold: PhoneMapZoomHold? = null,
) {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val renderActive = isVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    // A new map or theme reuses this view, so the old layer stays visible until the new one is ready.
    key(rendererRole) {
        val currentCallbacks by rememberUpdatedState(callbacks)
        var holder by remember { mutableStateOf<PhoneOfflineMapsforgeView?>(null) }
        PhoneMapOrientationTelemetry(holder) { holder?.orientationDiagnosticSample() }
        val viewport = rememberPhoneOfflineMapVisibleArea(holder)
        DriveOfflineZoomHold(holder, zoomHold)

        AndroidView(
            factory = { context ->
                PhoneOfflineMapsforgeView(
                    context = context,
                    transparentBackground = state.transparentBackground,
                    rendererRole = rendererRole,
                    callbacks =
                        PhoneOfflineMapsforgeCallbacks(
                            onCameraChanged = { currentCallbacks.onCameraChanged(it) },
                            onUserCameraInput = { currentCallbacks.onUserCameraInput() },
                            onLiveMapPositionChanged = { currentCallbacks.onLiveMapPositionChanged(it) },
                            onViewportChanged = { currentCallbacks.onViewportChanged(it) },
                            onPoiSelected = { currentCallbacks.onPoiSelected(it) },
                            onMapTap = { currentCallbacks.onMapTap(it) },
                            onMapFeatureTap = { currentCallbacks.onMapFeatureTap(it) },
                            onMapLongPress = { currentCallbacks.onMapLongPress(it) },
                            onTwoFingerTap = { first, second -> currentCallbacks.onTwoFingerTap(first, second) },
                            onMeasurementPointMoved = { index, point ->
                                currentCallbacks.onMeasurementPointMoved(index, point)
                            },
                            onMeasurementDragChanged = { currentCallbacks.onMeasurementDragChanged(it) },
                            onUserPan = { currentCallbacks.onUserPan(it) },
                            onUserRotation = { currentCallbacks.onUserRotation(it) },
                            onCameraCommandHandled = { currentCallbacks.onCameraCommandHandled(it) },
                            onMapError = { currentCallbacks.onMapError(it) },
                            onLocationFollowUnavailable = { currentCallbacks.onLocationFollowUnavailable() },
                        ),
                ).also { created ->
                    holder = created
                    created.setPhoneMapSurfaceVisible(isVisible) { offlineSurfaceDetail(rendererRole, renderActive) }
                    created.setRenderActive(renderActive)
                    created.render(state.withLiveMarker())
                }
            },
            update = { activeHolder ->
                activeHolder.setPhoneMapSurfaceVisible(isVisible) { offlineSurfaceDetail(rendererRole, renderActive) }
                activeHolder.setRenderActive(renderActive)
                activeHolder.render(state.withLiveMarker())
            },
            modifier =
                modifier
                    .phoneMapFullHeightRenderer(viewport)
                    .phoneOfflineMapCompositing(state.transparentBackground),
        )

        DisposableEffect(Unit) {
            onDispose { holder?.dispose() }
        }
    }
}

/** While a zoom button is held, zooms this map by a fraction every frame, like a pinch. */
@Composable
private fun DriveOfflineZoomHold(
    holder: PhoneOfflineMapsforgeView?,
    zoomHold: PhoneMapZoomHold?,
) {
    LaunchedEffect(holder, zoomHold) {
        val activeHolder = holder ?: return@LaunchedEffect
        zoomHold?.drive(onStart = {}, zoomBy = activeHolder::zoomBy)
    }
}

/** Feeds what the docked or half-screen panel covers to the renderer without recomposing the surface. */
@Composable
private fun rememberPhoneOfflineMapVisibleArea(holder: PhoneOfflineMapsforgeView?): PhoneMapVisibleArea {
    val viewport = LocalPhoneMapVisibleArea.current
    LaunchedEffect(holder, viewport) {
        val activeHolder = holder ?: return@LaunchedEffect
        snapshotFlow { viewport.bottomInsetPx to viewport.sideInsets }.collect { (insetPx, sideInsets) ->
            activeHolder.setVisibleArea(insetPx, sideInsets)
        }
    }
    return viewport
}
