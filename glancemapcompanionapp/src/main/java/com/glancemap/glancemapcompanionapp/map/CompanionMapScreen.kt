@file:Suppress("TooManyFunctions")

package com.glancemap.glancemapcompanionapp.map

import android.annotation.SuppressLint
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.PointF
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryContent
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryQuery
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoverySearchActions
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryViewModel
import com.glancemap.glancemapcompanionapp.discovery.discoveryCurrentLocationQuery
import com.glancemap.glancemapcompanionapp.ensureMapLibreConfigured
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenFile
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenFocusEffect
import com.glancemap.glancemapcompanionapp.gpxopen.PhoneGpxOpenPreviewCard
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeMapEffects
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePanKind
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.checkpointCallout
import com.glancemap.glancemapcompanionapp.hike.phoneHikeInspectionEndsOnPanelChange
import com.glancemap.glancemapcompanionapp.hike.phoneHikeMapMarkers
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganizationStore
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLibreBasemapOpacity
import com.glancemap.glancemapcompanionapp.map.maplibre.fitGpxTrackBounds
import com.glancemap.glancemapcompanionapp.map.maplibre.mapLibreOnlineStyle
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapGpxFitIsStillEligible
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapHillshadeOpacity
import com.glancemap.glancemapcompanionapp.map.maplibre.prepareOnlineAttribution
import com.glancemap.glancemapcompanionapp.map.maplibre.renderDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.maplibre.renderGpxOverlays
import com.glancemap.glancemapcompanionapp.map.maplibre.renderPointSelectionMarkers
import com.glancemap.glancemapcompanionapp.map.maplibre.renderRouteAnalysisMarkers
import com.glancemap.glancemapcompanionapp.map.maplibre.setOnlineHillshade
import com.glancemap.glancemapcompanionapp.routes.MissionTripMapLayer
import com.glancemap.glancemapcompanionapp.weather.weatherMapSelectionCard
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.gestures.MoveGestureDetector
import org.maplibre.android.gestures.RotateGestureDetector
import org.maplibre.android.gestures.StandardScaleGestureDetector
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import java.time.ZoneId
import kotlin.math.log2
import kotlin.math.pow

internal val defaultPhoneMapCamera =
    PhoneMapCameraSnapshot(latitude = 20.0, longitude = 0.0, zoom = PHONE_MAP_DEFAULT_ZOOM)
private const val PHONE_MAP_LIVE_METRICS_REFRESH_MS = 320L
private const val PHONE_POI_SELECTION_PREVIEW_DELAY_MS = 700L

/** Lets a moving 3D camera settle before POIs load around it. */
private const val PHONE_WORLDWIND_POI_VIEWPORT_DELAY_MS = 300L
private const val PHONE_STORAGE_OPERATION_STOP_TIMEOUT_MS = 5_000L
private const val PHONE_STORAGE_OPERATION_POLL_DELAY_MS = 50L
private const val PHONE_STORAGE_RENDER_STOP_DELAY_MS = 100L
private const val PHONE_MAP_FEATURE_DIAGNOSTICS_TAG = "PhoneMapFeature"
private const val PHONE_MAP_NANOS_PER_MILLISECOND = 1_000_000L

private fun PhoneOfflineStorageMigrationPhase.isPhoneStorageMigrationActive(): Boolean =
    this in
        setOf(
            PhoneOfflineStorageMigrationPhase.COPYING,
            PhoneOfflineStorageMigrationPhase.VERIFYING,
            PhoneOfflineStorageMigrationPhase.SWITCHING,
            PhoneOfflineStorageMigrationPhase.CLEANUP,
        )

private fun storageChangeIsNoOp(
    target: PhoneOfflineStorageLocation,
    current: PhoneOfflineStorageLocation,
    storage: PhoneOfflineStorage,
    pending: PhoneOfflineStorageMigrationJournal?,
): Boolean = target == current && !storage.needsCanonicalMigration() && (pending == null || pending.target != target)

private fun isPhoneMapRouteAnalysisAvailable(
    inspectionEnabled: Boolean,
    gpxTracksVisible: Boolean,
    routeToolsOpen: Boolean,
    poiCreationActive: Boolean,
    poiCreationPointSet: Boolean,
): Boolean =
    listOf(
        inspectionEnabled,
        gpxTracksVisible,
        !routeToolsOpen,
        !poiCreationActive,
        !poiCreationPointSet,
    ).all { condition -> condition }

private fun phoneStorageOperationsActive(
    bundleViewModel: PhoneOfflineBundleViewModel,
    fileTransferViewModel: FileTransferViewModel,
): Boolean =
    listOf(
        bundleViewModel.uiState.value.download is PhoneOfflineBundleDownloadState.Downloading,
        fileTransferViewModel.uiState.value.isTransferring,
        fileTransferViewModel.isImportingRefuges.value,
        fileTransferViewModel.isDownloadingRouting.value,
    ).any { it }

internal data class MapRuntime(
    val generation: PhoneMapLibreGeneration = PhoneMapLibreGeneration(),
    val mapView: MapView? = null,
    val map: MapLibreMap? = null,
    val basemapOpacity: MapLibreBasemapOpacity? = null,
    val providerId: String? = null,
) {
    fun beginMapView(
        createdMapView: MapView,
        providerId: String,
    ): MapRuntime =
        MapRuntime(
            generation = generation.nextRenderer(),
            mapView = createdMapView,
            providerId = providerId,
        )

    fun acceptMapReady(
        callbackMapView: MapView,
        callbackMap: MapLibreMap,
    ): MapRuntime =
        if (mapView === callbackMapView && !callbackMapView.isDestroyed) {
            copy(map = callbackMap)
        } else {
            this
        }

    fun beginStyleReplacement(
        changedMapView: MapView,
        providerId: String,
    ): MapRuntime =
        if (mapView === changedMapView && !changedMapView.isDestroyed) {
            copy(generation = generation.nextRenderer(), map = null, basemapOpacity = null, providerId = providerId)
        } else {
            this
        }

    fun acceptStyleReady(
        callbackGeneration: Long,
        callbackMapView: MapView,
        callbackMap: MapLibreMap,
    ): MapRuntime =
        if (
            generation.accepts(callbackGeneration) &&
            mapView === callbackMapView &&
            !callbackMapView.isDestroyed
        ) {
            copy(
                generation = generation.onStyleReady(callbackGeneration),
                map = callbackMap,
                basemapOpacity = callbackMap.style?.let(::MapLibreBasemapOpacity),
            )
        } else {
            this
        }

    fun invalidate(disposedMapView: MapView? = null): MapRuntime =
        if (disposedMapView == null || mapView === disposedMapView) {
            MapRuntime(generation = generation.nextRenderer())
        } else {
            this
        }

    fun isCurrentIn(latestRuntime: MapRuntime): Boolean =
        generation == latestRuntime.generation &&
            mapView === latestRuntime.mapView &&
            map === latestRuntime.map

    fun isRendererCurrentIn(latestRuntime: MapRuntime): Boolean =
        generation.renderer == latestRuntime.generation.renderer &&
            mapView === latestRuntime.mapView &&
            map === latestRuntime.map

    fun acceptsRendererCallback(
        callbackGeneration: Long,
        callbackMapView: MapView,
    ): Boolean =
        phoneMapLibreRendererCallbackIsCurrent(
            callbackGeneration = callbackGeneration,
            currentGeneration = generation.renderer,
            callbackRenderer = callbackMapView,
            currentRenderer = mapView,
        )

    fun withCurrentLoadedStyle(
        latestRuntime: () -> MapRuntime,
        action: (MapLibreMap, MapView, Style) -> Unit,
    ) {
        val activeMap = map
        val activeMapView = mapView
        if (generation.styleRevision == 0L || activeMap == null || activeMapView == null) return
        activeMap.getStyle { currentStyle ->
            val latest = latestRuntime()
            val isCurrentLoadedStyle =
                !activeMapView.isDestroyed &&
                    activeMap === latest.map &&
                    activeMapView === latest.mapView &&
                    generation.renderer == latest.generation.renderer &&
                    isCurrentIn(latest) &&
                    currentStyle === activeMap.style &&
                    currentStyle.isFullyLoaded
            if (isCurrentLoadedStyle) {
                action(activeMap, activeMapView, currentStyle)
            } else if (!activeMapView.isDestroyed && generation.renderer != latest.generation.renderer) {
                val activeRenderer =
                    (activeMapView.tag as? PhoneMapLibreViewSession)?.renderer?.identity
                PhoneMapLibreStyleReplayDiagnostics.skippedStaleGeneration(
                    PhoneMapLibreRenderBoundary(
                        context = activeMapView.context,
                        role = activeRenderer?.role ?: PhoneMapLibreRendererRole.BASE,
                        transition =
                            PhoneMapLibreRendererTransition(
                                oldGeneration = generation.renderer,
                                newGeneration = latest.generation.renderer,
                                oldProviderId = providerId,
                                newProviderId = latest.providerId,
                            ),
                        mapView = activeMapView,
                        detail = "reason=loaded_style_callback_stale",
                    ),
                )
            }
        }
    }
}

private fun offlineMapDiagnosticRenderer(
    map: PhoneOfflineMap,
    role: PhoneOfflineMapRendererRole,
    rendererRefs: Map<PhoneOfflineMapRendererRole, PhoneOfflineMapRendererRef>,
): PhoneMapDiagnosticRenderer {
    val offlineMapId = map.opaqueDiagnosticId()
    val renderer = rendererRefs[role]?.takeIf { ref -> ref.identity.offlineMapId == offlineMapId }
    return if (renderer == null) {
        PhoneMapDiagnosticRenderer("mapsforge-$offlineMapId", 0L, PhoneMapDiagnosticRendererStatus.PENDING)
    } else {
        PhoneMapDiagnosticRenderer(
            identity = "mapsforge-${renderer.identity.rendererId}",
            generation = renderer.identity.generation,
            status =
                when (renderer.status) {
                    PhoneOfflineMapRendererStatus.ACTIVE -> PhoneMapDiagnosticRendererStatus.ACTIVE
                    PhoneOfflineMapRendererStatus.DISPOSED -> PhoneMapDiagnosticRendererStatus.DISPOSED
                },
        )
    }
}

private fun mapLibreDiagnosticRenderer(
    identity: String,
    generation: Long,
    mapView: MapView?,
): PhoneMapDiagnosticRenderer =
    PhoneMapDiagnosticRenderer(
        identity = identity,
        generation = generation,
        status =
            when {
                mapView == null -> PhoneMapDiagnosticRendererStatus.PENDING
                mapView.isDestroyed -> PhoneMapDiagnosticRendererStatus.DISPOSED
                else -> PhoneMapDiagnosticRendererStatus.ACTIVE
            },
    )

internal data class PhoneOnlineCameraSyncSkipKey(
    val reason: String,
    val follow: PhoneMapFollowMode,
    val orientation: PhoneMapOrientation,
)

internal fun shouldRecordPhoneOnlineCameraSyncSkip(
    previous: PhoneOnlineCameraSyncSkipKey?,
    current: PhoneOnlineCameraSyncSkipKey,
): Boolean = previous != current

private data class MapLocationState(
    val hasPermission: Boolean,
    val location: PhoneMapLocation?,
)

private data class GpxOverlayState(
    val overlays: List<PhoneMapGpxOverlay>,
    val segments: List<PhoneMapRouteSegment>,
    val isVisible: Boolean,
    val settings: PhoneMapGpxSettings,
)

@Composable
private fun rememberGpxOverlayState(
    gpxOverlays: List<PhoneMapGpxOverlay>,
    routePreview: PhoneMapGpxOverlay?,
    showTracks: Boolean,
    settings: PhoneMapGpxSettings,
): GpxOverlayState =
    remember(gpxOverlays, routePreview, showTracks, settings) {
        val overlays =
            gpxOverlays.filterNot { it.id == PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID } +
                listOfNotNull(routePreview)
        GpxOverlayState(
            overlays = overlays,
            segments = overlays.flatMap(PhoneMapGpxOverlay::segments),
            isVisible = showTracks || routePreview != null,
            settings = settings,
        )
    }

private data class GpxFitCallbacks(
    val onFitted: () -> Unit,
    val onCameraInput: () -> Unit,
)

private data class GpxFitRequest(
    val segments: List<PhoneMapRouteSegment>,
    val isRequested: Boolean,
    val isOwner: Boolean,
)

private data class PhoneMapLibreRendererRef(
    val identity: PhoneMapLibreRendererIdentity,
    val generation: Long,
    val mapView: MapView,
    val source: PhoneOnlineMapSource,
    val providerId: String,
) {
    fun isCurrentIn(
        runtime: MapRuntime,
        activeSource: PhoneMapLibreActiveSource,
        expectedRole: PhoneMapLibreRendererRole,
    ): Boolean =
        identity.role == expectedRole &&
            runtime.acceptsRendererCallback(generation, mapView) &&
            source == activeSource.source &&
            providerId == activeSource.providerId
}

private data class PhoneMapLibreRenderFailure(
    val renderer: PhoneMapLibreRendererRef,
    val category: PhoneMapLibreErrorCategory,
)

private data class PhoneMapViewCallbacks(
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit = { _, _ -> },
    val onMeasurementDragChanged: (Int?) -> Unit = {},
    val onMapTap: (PhoneMapCoordinate) -> Unit,
    val onMapLongPress: (PhoneMapCoordinate) -> Unit,
    val onCreated: (MapView) -> Long,
    val currentGeneration: () -> Long,
    val onStyleReplacementRequested: (
        PhoneMapLibreRendererRef,
        PhoneOnlineMapSource,
        OnlineMapProvider,
    ) -> Long?,
    val isRendererCurrent: (PhoneMapLibreRendererRef) -> Boolean,
    val onMapReady: (MapView, MapLibreMap) -> Unit,
    val onStyleReady: (Long, MapView, MapLibreMap) -> Unit,
    val onRendererFailure: (PhoneMapLibreRenderFailure) -> Unit,
    val onRendererRecovered: (PhoneMapLibreRendererRef, PhoneMapLibreErrorCategory) -> Unit,
)

private data class PhoneMapViewRendererCallbacks(
    val isCurrent: (PhoneMapLibreRendererRef) -> Boolean,
    val onStyleReplacementRequested: (
        PhoneMapLibreRendererRef,
        PhoneOnlineMapSource,
        OnlineMapProvider,
    ) -> Long?,
    val onFailure: (PhoneMapLibreRenderFailure) -> Unit,
    val onRecovered: (PhoneMapLibreRendererRef, PhoneMapLibreErrorCategory) -> Unit,
)

private data class PhoneMapViewGestures(
    val onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    val onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit,
    val onMeasurementDragChanged: (Int?) -> Unit,
    val onMapTap: (PhoneMapCoordinate) -> Unit,
    val onMapLongPress: (PhoneMapCoordinate) -> Unit,
)

private data class PhoneMapViewLatestState(
    val mapMode: PhoneMapMode,
    val distanceMeasurement: PhoneMapDistanceMeasurement?,
    val isMeasurementEnabled: () -> Boolean,
    val gestures: PhoneMapViewGestures,
    val rendererCallbacks: PhoneMapViewRendererCallbacks,
)

private data class PhoneMapLibreStyleKey(
    val source: PhoneOnlineMapSource,
    val provider: OnlineMapProvider,
    val additionalAttribution: String?,
)

private class PhoneMapLibreViewSession(
    initialRenderer: PhoneMapLibreRendererRef,
    private val cleanup: PhoneMapTouchDetectorCleanup,
    private val callbacks: PhoneMapViewCallbacks,
    private val onRendererChanged: (PhoneMapLibreRendererRef) -> Unit,
    initialStyle: PhoneMapLibreStyleKey,
    initialCamera: PhoneMapCameraSnapshot,
) {
    val mapView = initialRenderer.mapView
    var renderer = initialRenderer
        private set
    private var desiredStyle = initialStyle
    private var requestedStyle: PhoneMapLibreStyleKey? = null
    private var map: MapLibreMap? = null
    private var initialCameraApplied = false
    private var currentInitialCamera = initialCamera
    private var styleRequestId = 0L
    private var disposed = false

    fun resetMeasurementGesture() = cleanup.resetMeasurementGesture()

    fun updateStyle(
        style: PhoneMapLibreStyleKey,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        if (disposed || mapView.isDestroyed) return
        currentInitialCamera = initialCamera
        if (style != desiredStyle && !replaceStyle(style)) return
        applyRequestedStyle()
    }

    private fun replaceStyle(style: PhoneMapLibreStyleKey): Boolean {
        val previous = renderer
        val nextGeneration =
            callbacks.onStyleReplacementRequested(previous, style.source, style.provider) ?: return false
        rendererBoundary(previous, nextGeneration, style.provider.id).log("renderer_replacement_requested")
        val disposalBoundary =
            rendererBoundary(
                previous,
                nextGeneration,
                detail = "reason=provider_style_replaced renderer=${previous.identity.rendererId}",
            )
        PhoneMapLibreRenderDiagnostics.rendererDisposalBegin(disposalBoundary)
        PhoneMapLibreRenderDiagnostics.rendererDisposalComplete(previous.identity, disposalBoundary)
        val identity =
            PhoneMapLibreRenderDiagnostics.rendererCreated(
                role = previous.identity.role,
                generation = nextGeneration,
                source = style.source,
                providerId = style.provider.id,
                boundary =
                    rendererBoundary(
                        previous,
                        nextGeneration,
                        style.provider.id,
                        "reason=provider_style_replaced",
                    ),
            )
        renderer =
            PhoneMapLibreRendererRef(
                identity = identity,
                generation = nextGeneration,
                mapView = mapView,
                source = style.source,
                providerId = style.provider.id,
            )
        onRendererChanged(renderer)
        desiredStyle = style
        requestedStyle = null
        return true
    }

    fun mapReady(activeMap: MapLibreMap) {
        if (disposed || mapView.isDestroyed || !callbacks.isRendererCurrent(renderer)) return
        map = activeMap
        activeMap.phoneMapVisibleBottomInsetPx = visibleBottomInsetPx
        activeMap.removeOnCameraMoveListener(viewportCameraListener)
        activeMap.addOnCameraMoveListener(viewportCameraListener)
        mapView.removeOnLayoutChangeListener(viewportLayoutListener)
        mapView.addOnLayoutChangeListener(viewportLayoutListener)
        callbacks.onMapReady(mapView, activeMap)
        applyRequestedStyle()
    }

    private var visibleBottomInsetPx = 0
    private val viewportTelemetry = PhoneMapViewportTelemetry { "maplibre_${renderer.identity.rendererId}" }
    private var lastViewportCamera: List<Any?>? = null

    // Padding updates for the visible area also report camera moves; count only real camera changes.
    private val viewportCameraListener =
        MapLibreMap.OnCameraMoveListener {
            val camera = map?.cameraPosition ?: return@OnCameraMoveListener
            val key = listOf(camera.target, camera.zoom, camera.bearing, camera.tilt)
            if (key != lastViewportCamera) {
                lastViewportCamera = key
                viewportTelemetry.onCameraMoved()
            }
        }
    private val viewportLayoutListener =
        View.OnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
            viewportTelemetry.onRendererSize(view.width, view.height, visibleBottomInsetPx)
        }

    /** The docked panel covers this much of the full-height map (see [PhoneMapVisibleArea]). */
    fun updateVisibleBottomInset(insetPx: Int) {
        if (visibleBottomInsetPx == insetPx) return
        visibleBottomInsetPx = insetPx
        val activeMap = map?.takeUnless { disposed || mapView.isDestroyed } ?: return
        activeMap.phoneMapVisibleBottomInsetPx = insetPx
        var paddingChanged = false
        viewportTelemetry.ownCameraMove {
            paddingChanged = activeMap.phoneMapLastMarkerAnchor?.let(activeMap::applyPhoneMapMarkerAnchor) == true
        }
        viewportTelemetry.onInsetApplied(insetPx, paddingChanged)
    }

    fun disposeListeners() {
        if (disposed) return
        disposed = true
        map?.removeOnCameraMoveListener(viewportCameraListener)
        mapView.removeOnLayoutChangeListener(viewportLayoutListener)
        viewportTelemetry.dispose()
        cleanup.dispose()
    }

    fun rendererDisposalBegin(reason: String) {
        PhoneMapLibreRenderDiagnostics.rendererDisposalBegin(
            boundary =
                rendererBoundary(
                    renderer,
                    renderer.generation + 1L,
                    detail = "reason=$reason renderer=${renderer.identity.rendererId}",
                ),
        )
    }

    fun rendererDisposalComplete(reason: String) {
        PhoneMapLibreRenderDiagnostics.rendererDisposalComplete(
            identity = renderer.identity,
            boundary =
                rendererBoundary(
                    renderer,
                    renderer.generation + 1L,
                    detail = "reason=$reason renderer=${renderer.identity.rendererId}",
                ),
        )
    }

    private fun rendererBoundary(
        sourceRenderer: PhoneMapLibreRendererRef,
        nextGeneration: Long,
        nextProviderId: String? = null,
        detail: String? = null,
    ): PhoneMapLibreRenderBoundary =
        PhoneMapLibreRenderBoundary(
            context = mapView.context,
            role = sourceRenderer.identity.role,
            transition =
                PhoneMapLibreRendererTransition(
                    oldGeneration = sourceRenderer.generation,
                    newGeneration = nextGeneration,
                    oldProviderId = sourceRenderer.providerId,
                    newProviderId = nextProviderId,
                ),
            mapView = mapView,
            detail = detail,
        )

    private fun applyRequestedStyle() {
        val activeMap = map ?: return
        if (disposed || mapView.isDestroyed || requestedStyle == desiredStyle) return
        val style = desiredStyle
        val rendererGeneration = renderer.generation
        val rendererIdentity = renderer.identity
        val requestId = ++styleRequestId
        requestedStyle = style
        PhoneMapLibreRenderDiagnostics.styleLoadStarted(
            identity = rendererIdentity,
            boundary =
                rendererBoundary(
                    renderer,
                    rendererGeneration,
                    rendererIdentity.providerId,
                    "renderer=${rendererIdentity.rendererId}",
                ),
        )
        activeMap.setStyle(style.provider.mapLibreOnlineStyle(style.additionalAttribution)) { loadedStyle ->
            if (
                !lifecycleIsAlive() ||
                !isStyleRequestCurrent(requestId, rendererGeneration, rendererIdentity) ||
                !isActiveLoadedStyle(activeMap, loadedStyle)
            ) {
                logStaleStyleCallback(rendererIdentity, rendererGeneration, requestId)
                return@setStyle
            }
            loadedStyle.prepareOnlineAttribution(style.provider, style.additionalAttribution)
            if (!initialCameraApplied) {
                activeMap.moveCamera(
                    currentInitialCamera.toMapLibreCameraUpdate(
                        activeMap = activeMap,
                        pixelRatio = mapView.pixelRatio.toDouble(),
                    ),
                )
                initialCameraApplied = true
            }
            PhoneMapLibreRenderDiagnostics.styleLoadCompleted(rendererIdentity)
            callbacks.onStyleReady(rendererGeneration, mapView, activeMap)
            PhoneMapLibreStyleReplayDiagnostics.started(
                rendererIdentity,
                rendererBoundary(renderer, rendererGeneration, rendererIdentity.providerId),
            )
            callbacks.onRendererRecovered(renderer, PhoneMapLibreErrorCategory.MAP_LOAD)
        }
    }

    private fun logStaleStyleCallback(
        requestedIdentity: PhoneMapLibreRendererIdentity,
        requestedGeneration: Long,
        requestId: Long,
    ) {
        PhoneMapLibreStyleReplayDiagnostics.skippedStaleGeneration(
            PhoneMapLibreRenderBoundary(
                context = mapView.context,
                role = requestedIdentity.role,
                transition =
                    PhoneMapLibreRendererTransition(
                        oldGeneration = requestedGeneration,
                        newGeneration = renderer.generation,
                        oldProviderId = requestedIdentity.providerId,
                        newProviderId = renderer.identity.providerId,
                    ),
                mapView = mapView,
                detail =
                    "reason=style_callback_stale styleRequestId=$requestId " +
                        "currentStyleRequestId=$styleRequestId renderer=${requestedIdentity.rendererId}",
            ),
        )
    }

    private fun lifecycleIsAlive() = !disposed && !mapView.isDestroyed

    private fun isStyleRequestCurrent(
        requestId: Long,
        generation: Long,
        identity: PhoneMapLibreRendererIdentity,
    ): Boolean =
        requestId == styleRequestId &&
            renderer.generation == generation &&
            renderer.identity == identity &&
            callbacks.isRendererCurrent(renderer)

    private fun isActiveLoadedStyle(
        activeMap: MapLibreMap,
        loadedStyle: Style,
    ): Boolean = map === activeMap && activeMap.style === loadedStyle && loadedStyle.isFullyLoaded
}

internal fun MapRuntime.recordStyleReplayPartApplied(part: PhoneMapLibreStyleReplayPart) {
    val activeMapView = mapView ?: return
    val identity = (activeMapView.tag as? PhoneMapLibreViewSession)?.renderer?.identity
    if (activeMapView.isDestroyed || identity == null || identity.generation != generation.renderer) {
        val activeIdentity = identity
        PhoneMapLibreStyleReplayDiagnostics.skippedStaleGeneration(
            PhoneMapLibreRenderBoundary(
                context = activeMapView.context,
                role = activeIdentity?.role ?: PhoneMapLibreRendererRole.BASE,
                transition =
                    PhoneMapLibreRendererTransition(
                        oldGeneration = generation.renderer,
                        newGeneration = activeIdentity?.generation,
                        oldProviderId = providerId,
                        newProviderId = activeIdentity?.providerId,
                    ),
                mapView = activeMapView,
                detail = "type=${part.value} reason=renderer_identity_mismatch",
            ),
        )
        return
    }
    PhoneMapLibreStyleReplayDiagnostics.partApplied(
        identity,
        part,
        PhoneMapLibreRenderBoundary(
            context = activeMapView.context,
            role = identity.role,
            transition =
                PhoneMapLibreRendererTransition(
                    oldGeneration = identity.generation,
                    newGeneration = identity.generation,
                    oldProviderId = identity.providerId,
                    newProviderId = identity.providerId,
                ),
            mapView = activeMapView,
            detail = "renderer=${identity.rendererId}",
        ),
    )
}

private sealed interface PhoneMapManagedContent {
    val displayName: String

    data class OfflineMap(
        val map: PhoneOfflineMap,
    ) : PhoneMapManagedContent {
        override val displayName: String = map.displayName
    }

    data class Gpx(
        val item: PhoneMapGpxItem,
    ) : PhoneMapManagedContent {
        override val displayName: String = item.displayName
    }

    data class Poi(
        val source: PhoneMapPoiSource,
    ) : PhoneMapManagedContent {
        override val displayName: String = source.fileName
    }
}

private fun PhoneMapManagedContent.renameValue(): String =
    when (this) {
        is PhoneMapManagedContent.OfflineMap -> map.displayName.removeKnownExtension(".map")
        is PhoneMapManagedContent.Gpx -> item.displayName.removeKnownExtension(".gpx")
        is PhoneMapManagedContent.Poi -> source.fileName.removeKnownExtension(".poi")
    }

private fun String.removeKnownExtension(extension: String): String =
    takeIf { endsWith(extension, ignoreCase = true) }
        ?.dropLast(extension.length)
        ?: this

/** Keeps Compose-owned MapLibre, permission, and GPX overlay sequencing in one visible flow. */
@Suppress("CyclomaticComplexMethod", "FunctionNaming", "LongMethod", "LongParameterList")
@Composable
internal fun CompanionMapScreen(
    gpxSources: List<PhoneMapGpxSource>,
    gpxSourcesLoading: Boolean,
    initiallyEnabledGpxId: String?,
    pois: List<PhoneMapPoi>,
    poiSources: List<PhoneMapPoiSource>,
    onPoiViewportChanged: (PhoneMapViewport) -> Unit,
    onPoiVisibilityChanged: (Boolean) -> Unit,
    onPoiSourceVisibilityChanged: (String, Boolean) -> Unit,
    onRenamePoiSource: suspend (String, String) -> String,
    onDeletePoiSource: suspend (String) -> Unit,
    onPoiDataChanged: () -> Unit,
    onRenameRoute: suspend (String, String) -> Unit,
    onDeleteRoute: suspend (String) -> Unit,
    onRouteSaved: () -> Unit,
    onPlannedRouteFinished: ((String?) -> Unit)? = null,
    onPlanAcrossDays: ((String?) -> Unit)? = null,
    openedGpxFiles: List<PhoneGpxOpenFile> = emptyList(),
    onOpenMenu: () -> Unit,
    mapGpsOff: Boolean = false,
    isVisible: Boolean = true,
    initialTool: MapTool? = null,
    initialToolSettings: Boolean = false,
    initialDiscoveryRequest: Long? = null,
    weatherPointSelection: Boolean = false,
    onWeatherPointSelected: (PhoneMapCoordinate, String?) -> Unit = { _, _ -> },
    onCancelWeatherPoint: () -> Unit = {},
    navigation: MapNavigationActions = MapNavigationActions(),
    hikeController: PhoneHikeViewModel? = null,
    hikeContent: @Composable () -> Unit = {},
    hikeHeaderAction: @Composable () -> Unit = {},
    libraryContent: @Composable (MapToolsPanelState, MapToolsPanelActions) -> Unit = { _, _ -> },
    libraryHeaderContent: @Composable () -> Unit = {},
    missionLayer: MissionTripMapLayer? = null,
    /** A long-press that may land on a mission night's moon; true when the Mission tab took it. */
    onMissionLongPress: (point: PhoneMapCoordinate, reachMeters: Double) -> Boolean = { _, _ -> false },
) {
    val context = LocalContext.current
    val migrationTextResources = LocalResources.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val mapActive = isVisible && lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val coroutineScope = rememberCoroutineScope()
    val hikeUi = hikeController?.state?.collectAsStateWithLifecycle()?.value ?: remember { PhoneHikeUiState() }
    var hikeMapViewport by remember { mutableStateOf(IntSize.Zero) }
    // The map size and tool panel layout the camera was last kept for.
    var keptMapViewport by remember { mutableStateOf<Pair<IntSize, PhoneMapPanelLayoutKey?>>(IntSize.Zero to null) }
    val offlineMapStore = remember(context) { PhoneOfflineMapStore(context.applicationContext) }
    val bundleStore = remember(context) { PhoneOfflineBundleStore(context.applicationContext) }
    val elevationStore = remember(context) { PhoneElevationStore(context.applicationContext) }
    val elevationFolderSource = remember(context) { PhoneElevationFolderSource(context.applicationContext) }
    val routingFolderSource = remember(context) { PhoneRoutingFolderSource(context.applicationContext) }
    val elevationRepository = remember(context) { PhoneElevationRepository(context.applicationContext) }
    val onlineElevationRepository = remember(context) { PhoneOnlineElevationRepository(context.applicationContext) }
    val offlineStorage = remember(context) { PhoneOfflineStorage(context.applicationContext) }
    val userPoiStore = remember(context) { PhoneMapUserPoiStore(context.applicationContext) }
    val mapFolderSource =
        remember(context, offlineMapStore) {
            PhoneOfflineMapFolderSource(context.applicationContext, offlineMapStore)
        }
    val gpxFolderSource = remember(context) { PhoneGpxFolderSource(context.applicationContext) }
    val gpxSettingsPreferences = remember(context) { PhoneMapGpxSettingsPreferences(context.applicationContext) }
    val gpxCustomizationPreferences = remember(context) { PhoneGpxCustomizationPreferences(context.applicationContext) }
    val initialGpxCustomization = remember(gpxCustomizationPreferences) { gpxCustomizationPreferences.load() }
    val gpxCustomization by gpxCustomizationPreferences.changes.collectAsStateWithLifecycle(initialGpxCustomization)
    val libraryOrganizationStore = remember(context) { PhoneLibraryOrganizationStore(context.applicationContext) }
    val libraryOrganization by libraryOrganizationStore.changes.collectAsStateWithLifecycle(PhoneLibraryOrganization())
    val compassSensorSource = remember(context) { PhoneCompassSensorSource(context.applicationContext) }
    val sensorCapabilities = remember(context) { resolvePhoneSensorCapabilities(context.applicationContext) }
    val compassSettingsPreferences =
        remember(context) { PhoneCompassSettingsPreferences(context.applicationContext) }
    val mapLocationSource = remember(context) { PhoneMapLocationSource(context.applicationContext) }
    val generalSettingsPreferences =
        remember(context) { PhoneGeneralSettingsPreferences(context.applicationContext) }
    val recordingSettingsPreferences =
        remember(context) { PhoneRecordingSettingsPreferences(context.applicationContext) }
    val offlineThemePreferences = remember(context) { PhoneOfflineThemePreferences(context.applicationContext) }
    val mapSettingsPreferences = remember(context) { PhoneMapSettingsPreferences(context.applicationContext) }
    val mapSourcePreferences = remember(context) { PhoneMapSourcePreferences(context.applicationContext) }
    val poiSettingsPreferences = remember(context) { PhoneMapPoiSettingsPreferences(context.applicationContext) }
    val bundleViewModel: PhoneOfflineBundleViewModel = viewModel()
    val bundleUiState by bundleViewModel.uiState.collectAsStateWithLifecycle()
    val fileTransferViewModel: FileTransferViewModel = viewModel()
    val gpxViewModel: PhoneMapGpxViewModel = viewModel()
    val routeToolsViewModel: PhoneRouteToolsViewModel = viewModel()
    val recordingState by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val guidanceState by PhoneGuidanceSessionStore.state.collectAsStateWithLifecycle()
    val recordingSettings by PhoneRecordingSettingsState.state.collectAsStateWithLifecycle()
    val discoveryViewModel: TrailDiscoveryViewModel = viewModel()
    val discoverySaveState by discoveryViewModel.saveState.collectAsStateWithLifecycle()
    val discoveryMapSelection by discoveryViewModel.mapSelection.state.collectAsStateWithLifecycle()
    var discoveryOpen by rememberSaveable { mutableStateOf(initialDiscoveryRequest != null) }
    var discoveryPickingPoint by rememberSaveable { mutableStateOf(false) }
    var discoveryNearMePending by rememberSaveable { mutableStateOf(false) }
    var discoverySearchPoint by remember { mutableStateOf<PhoneMapCoordinate?>(null) }
    var discoveredPreview by remember { mutableStateOf<PublishedTrail?>(null) }
    LaunchedEffect(discoverySaveState.revision) {
        if (discoverySaveState.revision > 0) onRouteSaved()
    }
    val searchViewModel: PhoneMapSearchViewModel = viewModel()
    val searchState by searchViewModel.controller.state.collectAsStateWithLifecycle()
    var onlinePlaceSearchEnabled by remember(generalSettingsPreferences) {
        mutableStateOf(generalSettingsPreferences.isOnlineSearchEnabled())
    }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchSelection by rememberSaveable(stateSaver = phoneMapSearchResultSaver) {
        mutableStateOf<PhoneMapSearchResult?>(null)
    }
    DisposableEffect(searchViewModel) {
        onDispose { searchViewModel.controller.cancel() }
    }
    val gpxUiState by gpxViewModel.uiState.collectAsStateWithLifecycle()
    val hikeTrackId =
        hikeUi.model
            ?.route
            ?.trackId
            ?.removePrefix("gpx/")
    val hikeTrackEnabled = gpxUiState.isTrackEnabled(hikeTrackId)
    val routeToolsState by routeToolsViewModel.uiState.collectAsStateWithLifecycle()
    val compassState by compassSensorSource.state.collectAsStateWithLifecycle()
    val mapSourceLocation by mapLocationSource.location.collectAsStateWithLifecycle()
    var mapRuntime by remember { mutableStateOf(MapRuntime()) }
    var comparisonMapRuntime by remember { mutableStateOf(MapRuntime()) }
    val activeMapRuntime = if (mapActive) mapRuntime else MapRuntime()
    val activeComparisonMapRuntime = if (mapActive) comparisonMapRuntime else MapRuntime()
    val offlineRendererRefs by PhoneOfflineMapRendererDiagnostics.rendererRefs.collectAsStateWithLifecycle()
    val phoneDebugCaptureState = PhoneDebugCapture.state.collectAsState()
    // Log counters change per entry; the map only needs capture lifecycle changes.
    val captureSessionId by remember { derivedStateOf { phoneDebugCaptureState.value.sessionId } }
    val captureActive by remember { derivedStateOf { phoneDebugCaptureState.value.active } }
    LaunchedEffect(context) {
        // Restore any service-owned REC or phone-guidance session; this never creates a new session.
        PhoneRecordingService.request(context, PhoneRecordingService.ACTION_RESTORE)
    }
    LaunchedEffect(recordingSettingsPreferences) {
        PhoneRecordingSettingsState.publish(recordingSettingsPreferences.load())
    }
    LaunchedEffect(recordingState.message) {
        if (recordingState.message == PhoneRecordingMessage.SAVED) onRouteSaved()
    }
    var mapUiState by rememberSaveable(stateSaver = phoneMapUiStateSaver) {
        val initialState = PhoneMapUiState(toolPanel = mapSettingsPreferences.loadToolPanelSizing())
        mutableStateOf(initialTool?.let { initialState.openToolPage(it, initialToolSettings) } ?: initialState)
    }
    var mapSettings by remember(mapSettingsPreferences) {
        mutableStateOf(mapSettingsPreferences.load())
    }
    var terrainPreview by remember { mutableStateOf<PhoneWorldWindPreview?>(null) }
    val preferredLocationProfile =
        preferredPhoneMapLocationRequestProfile(
            followMode = mapUiState.mapMode.follow,
            liveRoutingEnabled = mapSettings.liveRoutingEnabled && terrainPreview == null,
        )
    val rawMapLocation =
        (recordingState.latestLocation.takeIf { recordingState.locationUpdatesActive } ?: mapSourceLocation)
            .takeUnless { mapUiState.mapMode.isOffline }
    // Like the watch, a stale fix from before this map session neither places the marker nor moves the camera.
    var hasAcceptedMapLocation by remember { mutableStateOf(false) }
    val mapLocation =
        rawMapLocation.takeIf {
            shouldShowPhoneMapStartupLocation(
                location = it,
                hasAcceptedLocation = hasAcceptedMapLocation,
                nowElapsedRealtimeMillis = SystemClock.elapsedRealtime(),
                expectedIntervalMillis =
                    recordingState.locationIntervalMillis ?: preferredLocationProfile.expectedIntervalMillis,
            )
        }
    LaunchedEffect(mapLocation != null, mapUiState.mapMode.isOffline) {
        // GPS-off stops tracking, so the next session must start from a fresh fix again.
        if (mapUiState.mapMode.isOffline) {
            hasAcceptedMapLocation = false
        } else if (mapLocation != null) {
            hasAcceptedMapLocation = true
        }
    }
    val settingsPage = initialToolSettings || initialTool == MapTool.SETTINGS
    var handledInitialTool by rememberSaveable { mutableStateOf(initialTool) }
    var handledToolSettings by rememberSaveable { mutableStateOf(initialToolSettings) }
    LaunchedEffect(initialTool, initialToolSettings) {
        if (initialTool != handledInitialTool || initialToolSettings != handledToolSettings) {
            handledInitialTool = initialTool
            handledToolSettings = initialToolSettings
            if (initialTool != null) mapUiState = mapUiState.openToolPage(initialTool, initialToolSettings)
        }
    }
    LaunchedEffect(initialDiscoveryRequest) {
        if (initialDiscoveryRequest != null) {
            discoveryOpen = true
            mapUiState = mapUiState.openToolPage(MapTool.GPX, featureSettings = false)
        }
    }
    LaunchedEffect(discoveryOpen, mapUiState.toolPanel.activeTool, mapUiState.toolPanel.mode) {
        if (
            !discoveryOpen ||
            mapUiState.toolPanel.activeTool != MapTool.GPX ||
            mapUiState.toolPanel.mode == MapToolPanelMode.CLOSED
        ) {
            discoveryPickingPoint = false
            discoveryNearMePending = false
        }
    }
    LaunchedEffect(onlinePlaceSearchEnabled, poiSources) {
        searchViewModel.controller.setContext(onlinePlaceSearchEnabled, poiSources.enabledFileNames())
    }
    // Waits for the GPX list, so the reveal can turn the hike track on instead of toggling nothing.
    LaunchedEffect(hikeUi.revealOnMap, gpxUiState.hasLoaded) {
        if (hikeUi.revealOnMap && gpxUiState.hasLoaded) {
            mapUiState = mapUiState.copy(contentVisibility = mapUiState.contentVisibility.copy(gpxTracks = true))
            if (!hikeTrackEnabled) hikeTrackId?.let(gpxViewModel::toggle)
            hikeController?.consumeMapReveal()
        }
    }
    // Leaving the Hike panel ends profile inspection, so its cursor marker leaves the map too.
    val hikePanelOpen =
        mapUiState.toolPanel.activeTool == MapTool.HIKE && mapUiState.toolPanel.mode != MapToolPanelMode.CLOSED
    var wasHikePanelOpen by remember { mutableStateOf(hikePanelOpen) }
    LaunchedEffect(hikePanelOpen) {
        if (phoneHikeInspectionEndsOnPanelChange(wasHikePanelOpen, hikePanelOpen)) hikeController?.stopInspecting()
        wasHikePanelOpen = hikePanelOpen
    }
    LaunchedEffect(hikeUi.pickingCheckpoint, mapUiState.toolPanel) {
        if (hikeUi.pickingCheckpoint) {
            if (mapUiState.toolPanel.activeTool != MapTool.HIKE ||
                mapUiState.toolPanel.mode == MapToolPanelMode.CLOSED
            ) {
                hikeController?.cancelCheckpoint()
            } else if (mapUiState.toolPanel.mode == MapToolPanelMode.EXPANDED) {
                mapUiState = mapUiState.copy(toolPanel = mapUiState.toolPanel.collapse())
            }
        }
    }
    var mapSourcePreference by remember(mapSourcePreferences) {
        mutableStateOf(mapSourcePreferences.load())
    }
    val selectedOnlineSource =
        effectiveOnlineMapSource(
            preferred = mapSourcePreference.onlineSource,
            isAvailable = PhoneMapRendererCatalog::isOnlineSourceAvailable,
        )
    val selectedOnlineProvider =
        PhoneMapRendererCatalog.providerForOnlineSource(selectedOnlineSource)
            ?: PhoneMapRendererCatalog.mainOnlineRasterProvider
    var onlineGestureState by remember { mutableStateOf(PhoneOnlineGestureState()) }
    var generalSettings by remember(generalSettingsPreferences) {
        mutableStateOf(generalSettingsPreferences.load())
    }
    var compassSettings by remember(compassSettingsPreferences) {
        mutableStateOf(compassSettingsPreferences.load())
    }
    var distanceMeasurement by rememberSaveable(stateSaver = phoneMapDistanceMeasurementSaver) {
        mutableStateOf<PhoneMapDistanceMeasurement?>(null)
    }
    var gpxSettings by remember(gpxSettingsPreferences) { mutableStateOf(gpxSettingsPreferences.load()) }
    var offlineMaps by remember { mutableStateOf(emptyList<PhoneOfflineMap>()) }
    var offlineMapsLoaded by remember { mutableStateOf(false) }
    var offlineMapDiscoveryFinished by remember { mutableStateOf(false) }
    var offlineMapLoadingCount by remember { mutableIntStateOf(0) }

    suspend fun <T> withOfflineMapLoading(action: suspend () -> T): T {
        offlineMapLoadingCount += 1
        return try {
            action()
        } finally {
            offlineMapLoadingCount -= 1
        }
    }

    var hasSelectedMapFolder by remember(mapFolderSource) {
        mutableStateOf(mapFolderSource.hasSelectedFolder())
    }
    var hasSelectedGpxFolder by remember(gpxFolderSource) {
        mutableStateOf(gpxFolderSource.hasSelectedFolder())
    }
    var gpxFolderScan by remember { mutableStateOf(PhoneGpxFolderScanResult()) }
    var gpxFolderScanLoaded by remember { mutableStateOf(false) }
    var hasSelectedElevationFolder by remember(elevationFolderSource) {
        mutableStateOf(elevationFolderSource.hasSelectedFolder())
    }
    var elevationFolderSync by remember { mutableStateOf(PhoneElevationFolderSyncResult()) }
    var hasSelectedRoutingFolder by remember(routingFolderSource) {
        mutableStateOf(routingFolderSource.hasSelectedFolder())
    }
    var routingFolderSync by remember { mutableStateOf(PhoneRoutingFolderSyncResult()) }
    var routingDataVersion by remember { mutableStateOf(0L) }
    var offlineThemeConfig by remember(offlineThemePreferences) {
        mutableStateOf(offlineThemePreferences.load())
    }
    var mapToolbarHidden by rememberSaveable(mapSettings.fullscreenEnabled) { mutableStateOf(false) }
    val mapToolbarVisible = !mapSettings.fullscreenEnabled || !mapToolbarHidden
    var comparisonThemeConfig by remember(offlineThemePreferences) {
        mutableStateOf(offlineThemePreferences.loadComparison())
    }

    fun currentBaseThemeConfig(): PhoneOfflineThemeConfig =
        if (mapSettings.nightModeEnabled) {
            PhoneOfflineThemeCatalog.resolve(
                PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID,
                PhoneOfflineThemeCatalog.MAPSFORGE_DARK_STYLE_ID,
            )
        } else {
            offlineThemeConfig
        }
    val effectiveBaseThemeConfig = currentBaseThemeConfig()
    val changeBaseTheme: (PhoneOfflineThemeConfig) -> Unit = { config ->
        offlineThemeConfig = offlineThemePreferences.save(config)
        if (mapSettings.nightModeEnabled) {
            mapSettings = mapSettingsPreferences.save(mapSettings.copy(nightModeEnabled = false))
        }
    }
    var poiSettings by remember(poiSettingsPreferences) {
        mutableStateOf(poiSettingsPreferences.load())
    }
    var cameraState by rememberSaveable(stateSaver = phoneMapCameraStateSaver) {
        mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera))
    }
    val mapCamera = cameraState.camera
    var terrainPreviewRequested by rememberSaveable { mutableStateOf(false) }
    val terrainCenter = remember { arrayOfNulls<GeoPoint>(1) }
    val terrainTilt = rememberSaveable { doubleArrayOf(PHONE_WORLDWIND_DEFAULT_TILT_DEGREES) }
    val terrainTiltControl = remember { PhoneWorldWindTiltControl() }
    val storageMigration = remember(context) { PhoneOfflineStorageMigration(context.applicationContext) }
    var storageMigrationState by remember(storageMigration) {
        mutableStateOf(
            storageMigration.pending()?.let { journal ->
                PhoneOfflineStorageMigrationState(
                    phase =
                        if (journal.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                            journal.phase == PhoneOfflineStorageMigrationPhase.VERIFYING
                        ) {
                            PhoneOfflineStorageMigrationPhase.CANCELLED
                        } else {
                            journal.phase
                        },
                    source = journal.source,
                    target = journal.target,
                    message =
                        migrationTextResources.getString(
                            R.string.storage_migration_a_previous_data_move_can_be_resumed,
                        ),
                )
            } ?: PhoneOfflineStorageMigrationState(),
        )
    }
    var terrainDataVersion by remember { mutableStateOf(0L) }
    var storageMigrationJob by remember(storageMigration) { mutableStateOf<Job?>(null) }
    var hasElevationData by remember { mutableStateOf(false) }
    var liveMapElevation by remember { mutableStateOf<Double?>(null) }
    var liveMapPosition by remember { mutableStateOf<PhoneMapLiveMetricsPosition?>(null) }
    var showOfflineThemeSelector by remember { mutableStateOf(false) }
    var showOfflineBundleDownload by rememberSaveable { mutableStateOf(false) }
    var elevationBundleAreaId by remember { mutableStateOf<String?>(null) }
    var offlineMapError by remember { mutableStateOf<PhoneOfflineMapError?>(null) }
    var missingStartupOfflineMap by rememberSaveable { mutableStateOf(false) }
    var mapLibreRenderErrors by remember { mutableStateOf(PhoneMapLibreRenderErrorState()) }
    var mapLocationMessage by remember { mutableStateOf<Int?>(null) }
    var hasLocationPermission by remember(context) { mutableStateOf(context.hasPhoneMapLocationPermission()) }
    val completedBundle =
        (bundleUiState.download as? PhoneOfflineBundleDownloadState.Completed)?.bundle
    // The watch never fits GPX tracks at startup; startup GPX centering is owned by phoneMapStartCenterMemory.
    var hasFittedGpxOverlay by rememberSaveable { mutableStateOf(true) }
    var startCenterMemory by rememberSaveable(stateSaver = phoneMapStartCenterMemorySaver) {
        mutableStateOf(PhoneMapStartCenterMemory())
    }
    var selectedPoi by remember { mutableStateOf<PhoneMapPoi?>(null) }
    var identifiedMapFeature by remember { mutableStateOf<PhoneOfflineMapFeature?>(null) }
    var selectedCheckpointId by remember { mutableStateOf<String?>(null) }
    // The tapped feature's pin outlives its card unless the setting ties them together.
    var tappedFeaturePin by remember { mutableStateOf<PhoneMapCoordinate?>(null) }
    val checkpointTapTolerancePx = with(LocalDensity.current) { PHONE_MAP_CHECKPOINT_TAP_TOLERANCE.toPx() }
    val mapTapGuardMarginPx = with(LocalDensity.current) { PHONE_MAP_MODE_BUTTON_TAP_GUARD_DP.dp.toPx() }
    val mapTapGuard = remember(mapTapGuardMarginPx) { PhoneMapTapGuard(mapTapGuardMarginPx) }
    var idleMapTap by remember { mutableStateOf<PhoneMapIdleTap?>(null) }
    var mapFeatureJob by remember { mutableStateOf<Job?>(null) }
    var poiCreationActive by rememberSaveable { mutableStateOf(false) }
    var poiCreationPoint by remember { mutableStateOf<PhoneMapCoordinate?>(null) }
    var poiCreationDialogVisible by remember { mutableStateOf(false) }
    var poiNameInput by remember { mutableStateOf("") }
    var poiCreationBusy by remember { mutableStateOf(false) }
    var poiCreationError by remember { mutableStateOf(false) }
    var contentRenameTarget by remember { mutableStateOf<PhoneMapManagedContent?>(null) }
    var contentDeleteTarget by remember { mutableStateOf<PhoneMapManagedContent?>(null) }
    var contentNameInput by remember { mutableStateOf("") }
    var contentActionError by remember { mutableStateOf<String?>(null) }
    var contentActionBusy by remember { mutableStateOf(false) }
    var savedRouteAnalysisSelection by rememberSaveable(stateSaver = phoneMapRouteAnalysisSelectionSaver) {
        mutableStateOf<PhoneMapRouteAnalysisSavedSelection?>(null)
    }
    var routeAnalysis by remember { mutableStateOf<PhoneMapRouteAnalysis?>(null) }
    var routeAnalysisSelectingPointB by rememberSaveable { mutableStateOf(false) }
    var routeAnalysisTrackRevision by remember { mutableStateOf<PhoneMapRouteAnalysisTrackRevision?>(null) }
    var routeAnalysisRequestState by remember { mutableStateOf(PhoneMapRouteAnalysisRequestState()) }
    var routeAnalysisPendingRequest by remember { mutableStateOf<PhoneMapRouteAnalysisRequest?>(null) }
    var routeAnalysisJob by remember { mutableStateOf<Job?>(null) }
    val cancelRouteAnalysisJob = {
        routeAnalysisJob?.cancel()
        routeAnalysisJob = null
        routeAnalysisPendingRequest = null
    }
    val invalidateRouteAnalysisRequest = {
        cancelRouteAnalysisJob()
        routeAnalysisRequestState = routeAnalysisRequestState.invalidate()
    }
    val clearRouteAnalysis = {
        invalidateRouteAnalysisRequest()
        routeAnalysis = null
        savedRouteAnalysisSelection = null
        routeAnalysisTrackRevision = null
        routeAnalysisSelectingPointB = false
    }
    var draggedMeasurementEndpoint by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(distanceMeasurement == null) {
        if (distanceMeasurement == null) draggedMeasurementEndpoint = null
    }
    val onMeasurementDragChanged: (Int?) -> Unit = { draggedMeasurementEndpoint = it }
    val pointSelectionMarkers =
        phoneMapPointSelectionMarkers(poiCreationPoint, routeToolsState) +
            phoneMapDistanceMeasurementMarkers(distanceMeasurement, draggedMeasurementEndpoint) +
            listOfNotNull(
                (
                    searchSelection?.point ?: discoverySearchPoint?.takeIf {
                        discoveryOpen && mapUiState.toolPanel.activeTool == MapTool.GPX
                    }
                )?.let {
                    PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.SEARCH, it)
                },
                tappedFeaturePin?.takeIf { selectedPoi == null }?.let { pin ->
                    PhoneMapPointSelectionMarker(PhoneMapPointSelectionMarkerKind.SELECTED_PLACE, pin)
                },
            ) +
            remember(hikeUi.model, hikeUi.plan, mapUiState.contentVisibility.gpxTracks, hikeTrackEnabled) {
                if (mapUiState.contentVisibility.gpxTracks &&
                    hikeTrackEnabled
                ) {
                    phoneHikeMapMarkers(hikeUi)
                } else {
                    emptyList()
                }
            } +
            missionLayer
                ?.markers
                .orEmpty()
                .takeIf { mapUiState.contentVisibility.gpxTracks }
                .orEmpty()
    val routePointSelectionPhase = routeToolsState.pointSelectionPhase()
    val currentLocationAvailable = mapLocation != null && hasLocationPermission
    // Another map prompt only hides the builder; its points stay and it returns afterwards.
    val routeBuilderVisible =
        routeToolsState.isMapBuilder() &&
            !weatherPointSelection &&
            !hikeUi.pickingCheckpoint &&
            !discoveryPickingPoint &&
            !poiCreationActive &&
            !poiCreationDialogVisible &&
            poiCreationPoint == null
    val routeBuilder = remember(routeToolsViewModel) { PhoneRouteBuilderController(routeToolsViewModel) }
    val routeBuilderScreen =
        PhoneRouteBuilderScreen(
            state = routeToolsState,
            gpxItems = gpxUiState.items,
            gpxSettings = gpxSettings,
            generalSettings = generalSettings,
            currentLocation =
                mapLocation?.takeIf { currentLocationAvailable }?.let { GeoPoint(it.latitude, it.longitude) },
            panelOpen = mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS,
        )
    val trackOverlays =
        rememberPhoneMapTrackOverlays(
            PhoneMapTrackOverlayInputs(
                items = gpxUiState.items,
                showTracks = mapUiState.contentVisibility.gpxTracks,
                showSavedActivities = recordingSettings.showSavedActivities,
                customization = gpxCustomization,
                settings = gpxSettings,
                organization = libraryOrganization,
                discoverySelection = discoveryMapSelection,
                discoveredPreview =
                    discoveredPreview.takeIf {
                        discoveryOpen && mapUiState.toolPanel.activeTool == MapTool.GPX
                    },
                recording = recordingState,
                hike = hikeUi.model.takeIf { hikeTrackEnabled },
                missionOverlays = missionLayer?.overlays,
                openedFiles = openedGpxFiles,
            ),
        )
    val savedGpxGeometry = trackOverlays.savedGeometry
    val savedGpxFitSegments = trackOverlays.fitSegments
    val gpxOverlays = trackOverlays.overlays
    val switchToOfflineMap: (PhoneOfflineMap) -> Unit = { selectedMap ->
        mapUiState = mapUiState.nextComparisonSelectionRequest()
        mapSourcePreference = mapSourcePreferences.saveOffline(selectedMap)
        missingStartupOfflineMap = false
        if (cameraState.publisher == PhoneMapCameraRenderer.BASE) {
            mapRuntime.map
                ?.cameraSnapshotOrNull(mapRuntime.mapView?.pixelRatio?.toDouble() ?: 1.0)
                ?.let { cameraState = PhoneMapCameraState(it) }
        }
        liveMapPosition = null
        mapRuntime = mapRuntime.invalidate()
        mapUiState =
            mapUiState
                .changeBaseSource(PhoneMapSource.Offline(selectedMap))
                .clearUnavailableComparison(offlineMaps)
        offlineMapError = null
        mapLocationMessage = null
    }
    val activateOnlineMap: (PhoneOnlineMapSource, Boolean) -> Unit =
        activateOnlineMap@{ requestedSource, persistSelection ->
            val onlineSource =
                requestedSource.takeIf(PhoneMapRendererCatalog::isOnlineSourceAvailable)
                    ?: return@activateOnlineMap
            if (persistSelection) {
                mapSourcePreference = mapSourcePreferences.saveOnline(onlineSource)
            }
            missingStartupOfflineMap = false
            liveMapPosition = null
            mapUiState =
                mapUiState
                    .nextComparisonSelectionRequest()
                    .copy(source = PhoneMapSource.Online)
                    .let { state ->
                        val comparisonLayer =
                            state.comparison.layer.takeUnless { layer ->
                                layer == PhoneMapComparisonLayer.Online(onlineSource)
                            }
                        if (comparisonLayer == state.comparison.layer) {
                            state
                        } else {
                            state.selectComparisonLayer(comparisonLayer)
                        }
                    }.clearUnavailableComparison(offlineMaps)
            offlineMapError = null
            mapLocationMessage = null
        }
    val selectOnlineMap: (PhoneOnlineMapSource) -> Unit = { requestedSource ->
        activateOnlineMap(requestedSource, true)
    }
    val switchToOnlineMap = {
        mapSourcePreference = mapSourcePreferences.restoreOnline()
        activateOnlineMap(selectedOnlineSource, false)
    }
    phoneMapCompassLifecycle(compassSensorSource, enabled = mapActive && !mapUiState.mapMode.isOffline)
    val guidanceNeedsLocation =
        guidanceState.session != null &&
            !guidanceState.paused &&
            guidanceState.guidance?.mode != TrailGuidanceMode.FINISHED
    val mapLocationProfile =
        selectPhoneMapLocationRequestProfile(
            mapActive = mapActive,
            gpsEnabled = !mapUiState.mapMode.isOffline,
            hasLocationPermission = hasLocationPermission,
            recordingServiceOwnsLocation =
                recordingState.session.acceptsFixes || recordingState.locationUpdatesActive || guidanceNeedsLocation,
            preferredProfile = preferredLocationProfile,
        )
    phoneMapLocationLifecycle(
        source = mapLocationSource,
        profile = mapLocationProfile,
        hasLocationPermission = hasLocationPermission,
        onPermissionChanged = { hasLocationPermission = it },
    )
    val markerTrustExpectedIntervalMillis =
        recordingState.locationIntervalMillis ?: mapLocationProfile?.expectedIntervalMillis ?: 10_000L
    val visualLocation =
        rememberPhoneMapVisualLocation(
            rawLocation = mapLocation,
            enabled = mapActive && hasLocationPermission && !mapUiState.mapMode.isOffline && terrainPreview == null,
            sourceKey = recordingState.locationUpdatesActive,
            following = mapUiState.mapMode.follow != PhoneMapFollowMode.FREE,
            expectedIntervalMillis = markerTrustExpectedIntervalMillis,
        )
    val markerTrustNowElapsedRealtimeMillis =
        rememberPhoneMapMarkerTrustNow(
            mapActive = mapActive,
            location = mapLocation,
            expectedGpsIntervalMillis = markerTrustExpectedIntervalMillis,
            compassSampleElapsedRealtimeMillis = compassState.sampleElapsedRealtimeMillis,
        )
    val locationMarkerFresh =
        isPhoneMapLocationFreshForMarker(
            location = mapLocation,
            nowElapsedRealtimeMillis = markerTrustNowElapsedRealtimeMillis,
            expectedIntervalMillis = markerTrustExpectedIntervalMillis,
        )
    val gpsRingState =
        rememberPhoneGpsRingState(
            PhoneGpsRingInput(
                locationOff = mapUiState.mapMode.isOffline,
                hasLocationPermission = hasLocationPermission,
                fixElapsedRealtimeMillis = mapLocation?.fixElapsedRealtimeMillis,
                accuracyMeters = mapLocation?.accuracyMeters,
                expectedIntervalMillis = markerTrustExpectedIntervalMillis,
            ),
        )
    val compassConeTrustworthy =
        rememberPhoneCompassConeVisibility(
            locationFresh = locationMarkerFresh,
            compassTrustworthy =
                isPhoneCompassTrustworthyForCone(
                    state = compassState,
                    nowElapsedRealtimeMillis = markerTrustNowElapsedRealtimeMillis,
                ),
        )
    LaunchedEffect(compassSettings) {
        compassSensorSource.configure(compassSettings)
    }
    LaunchedEffect(mapSettings.northReferenceMode, rawMapLocation) {
        compassSensorSource.setNorthReferenceMode(mapSettings.northReferenceMode)
        compassSensorSource.updateLocation(rawMapLocation)
    }
    LaunchedEffect(elevationStore) {
        hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
    }
    val currentLiveMapPosition by rememberUpdatedState(liveMapPosition)
    val currentMapLocation by rememberUpdatedState(mapLocation)
    val currentOfflineMaps by rememberUpdatedState(offlineMaps)
    LaunchedEffect(
        gpxUiState.items,
        mapUiState.contentVisibility.gpxTracks,
        gpxSettings.inspectionEnabled,
        routeToolsState.isOpen,
        poiCreationActive,
        poiCreationPoint != null,
    ) {
        val currentItems = gpxUiState.items
        val routeAnalysisAvailable =
            isPhoneMapRouteAnalysisAvailable(
                inspectionEnabled = gpxSettings.inspectionEnabled,
                gpxTracksVisible = mapUiState.contentVisibility.gpxTracks,
                routeToolsOpen = routeToolsState.isOpen,
                poiCreationActive = poiCreationActive,
                poiCreationPointSet = poiCreationPoint != null,
            )
        val pendingRequest = routeAnalysisPendingRequest
        if (
            pendingRequest != null &&
            (
                !routeAnalysisAvailable ||
                    !pendingRequest.hasSameCandidateTracks(currentItems)
            )
        ) {
            invalidateRouteAnalysisRequest()
        }
        if (
            routeAnalysis != null &&
            (
                !gpxSettings.inspectionEnabled ||
                    routeAnalysisTrackRevision?.isAvailableIn(
                        currentItems,
                        mapUiState.contentVisibility.gpxTracks,
                    ) != true
            )
        ) {
            clearRouteAnalysis()
        }
    }
    val gpxSourcesReady =
        !gpxSourcesLoading &&
            gpxFolderScanLoaded &&
            !gpxUiState.isLoading &&
            gpxViewModel.loadedSources == (gpxSources to gpxFolderScan.files)
    LaunchedEffect(
        savedRouteAnalysisSelection,
        gpxUiState.items,
        gpxSourcesReady,
        routeAnalysisRequestState.generation,
        routeAnalysisPendingRequest != null,
        gpxSettings,
        generalSettings,
        mapUiState.contentVisibility.gpxTracks,
    ) {
        val selection = savedRouteAnalysisSelection ?: return@LaunchedEffect
        if (!gpxSettings.inspectionEnabled || !mapUiState.contentVisibility.gpxTracks) {
            clearRouteAnalysis()
            return@LaunchedEffect
        }
        if (!gpxSourcesReady || routeAnalysis != null || routeAnalysisPendingRequest != null) return@LaunchedEffect
        val generation = routeAnalysisRequestState.generation
        val itemsSnapshot = gpxUiState.items
        val settingsSnapshot = gpxSettings
        val generalSettingsSnapshot = generalSettings
        val restored =
            withContext(Dispatchers.Default) {
                restorePhoneMapRouteAnalysis(selection, itemsSnapshot, settingsSnapshot, generalSettingsSnapshot)
            }
        val settingsStillCurrent = settingsSnapshot == gpxSettings && generalSettingsSnapshot == generalSettings
        val tracksStillCurrent =
            gpxViewModel.loadedSources == (gpxSources to gpxFolderScan.files) &&
                gpxViewModel.uiState.value.items === itemsSnapshot
        if (!phoneMapRouteAnalysisRestoreIsCurrent(
                selection,
                savedRouteAnalysisSelection,
                generation,
                routeAnalysisRequestState,
            ) ||
            !settingsStillCurrent ||
            !tracksStillCurrent
        ) {
            return@LaunchedEffect
        }
        if (restored == null) {
            clearRouteAnalysis()
        } else if (restored.trackRevision.isAvailableIn(
                gpxViewModel.uiState.value.items,
                mapUiState.contentVisibility.gpxTracks,
            )
        ) {
            routeAnalysis = restored.analysis
            routeAnalysisTrackRevision = restored.trackRevision
        }
    }
    LaunchedEffect(
        mapActive,
        mapSettings.liveElevationEnabled,
        mapSettings.onlineElevationEnabled,
        mapUiState.mapMode.isDetachedFromLocation,
        terrainDataVersion,
    ) {
        if (!mapActive) return@LaunchedEffect
        if (!mapSettings.liveElevationEnabled || !mapUiState.mapMode.isDetachedFromLocation) {
            liveMapElevation = null
            return@LaunchedEffect
        }

        var lastElevationSampleTarget: PhoneMapCoordinate? = null
        var onlineElevationJob: Job? = null
        var lastDemElevation: Double? = null
        while (isActive) {
            val target = currentLiveMapPosition?.target
            if (target == null) {
                onlineElevationJob?.cancel()
                liveMapElevation = null
                lastElevationSampleTarget = null
                lastDemElevation = null
                delay(PHONE_MAP_LIVE_METRICS_REFRESH_MS)
                continue
            }
            val previousTarget = lastElevationSampleTarget
            val movedMeters =
                if (previousTarget == null) {
                    Double.POSITIVE_INFINITY
                } else {
                    phoneMapDistanceMeters(previousTarget, target)
                }
            val shouldResampleElevation =
                previousTarget == null ||
                    movedMeters >= PHONE_MAP_LIVE_ELEVATION_RESAMPLE_DISTANCE_METERS
            if (shouldResampleElevation) {
                onlineElevationJob?.cancel()
                liveMapElevation = null
                val sampledElevation =
                    withContext(Dispatchers.IO) {
                        elevationRepository.elevationAt(target.latitude, target.longitude)
                    }
                lastDemElevation = sampledElevation
                if (phoneMapElevationTargetIsCurrent(target, currentLiveMapPosition?.target)) {
                    liveMapElevation = phoneMapLiveElevation(sampledElevation, target, currentMapLocation)
                }
                lastElevationSampleTarget = target
                if (sampledElevation == null && mapSettings.onlineElevationEnabled) {
                    onlineElevationJob =
                        launch {
                            val onlineElevation =
                                phoneMapElevationAt(target, elevationRepository, onlineElevationRepository)
                            if (phoneMapElevationTargetIsCurrent(target, currentLiveMapPosition?.target)) {
                                lastDemElevation = onlineElevation
                                liveMapElevation = phoneMapLiveElevation(onlineElevation, target, currentMapLocation)
                            }
                            if (onlineElevation == null) {
                                delay(PHONE_ONLINE_DEM_FAILURE_RETRY_MS)
                                if (phoneMapElevationTargetIsCurrent(target, currentLiveMapPosition?.target)) {
                                    lastElevationSampleTarget = null
                                }
                            }
                        }
                }
            }
            if (phoneMapElevationTargetIsCurrent(lastElevationSampleTarget ?: target, currentLiveMapPosition?.target)) {
                liveMapElevation = phoneMapLiveElevation(lastDemElevation, target, currentMapLocation)
            }
            delay(PHONE_MAP_LIVE_METRICS_REFRESH_MS)
        }
    }
    val compassPresentation =
        remember(mapUiState.mapMode, compassState.headingDegrees, compassState.isRenderable) {
            phoneMapCompassPresentation(
                mapMode = mapUiState.mapMode,
                headingDegrees = compassState.headingDegrees.takeIf { compassState.isRenderable },
            )
        }
    val locationState =
        MapLocationState(
            hasPermission = hasLocationPermission && !mapUiState.mapMode.isOffline,
            location = mapLocation,
        )
    val navigateToOfflineFeature =
        rememberOfflineFeatureNavigation(
            context = context,
            inputs =
                PhoneOfflineFeatureNavigation(
                    location = mapLocation,
                    locationAvailable = hasLocationPermission && !mapUiState.mapMode.isOffline && locationMarkerFresh,
                    general = generalSettings,
                    gpx = gpxSettings,
                ),
            onRouteSaved = onRouteSaved,
        )
    // Read here, not inside the condition below: a composable call that only runs sometimes makes
    // Compose rebuild what follows, including the map views, so the map blinked.
    val layerPreferences = rememberPhoneLayerPreferences()
    val liveRoute =
        rememberPhoneLiveRoute(
            PhoneLiveRouteInputs(
                enabled = mapSettings.liveRoutingEnabled,
                visible =
                    mapActive &&
                        // The Layers panel holds the toggle, so the card shows the moment it is turned on.
                        mapUiState.toolPanel.showsLiveRoute() &&
                        !mapUiState.mapMode.isOffline &&
                        !storageMigrationState.phase.isPhoneStorageMigrationActive() &&
                        terrainPreview == null &&
                        !routeToolsState.isOpen &&
                        !weatherPointSelection &&
                        !hikeUi.pickingCheckpoint &&
                        !discoveryPickingPoint &&
                        !poiCreationActive &&
                        !poiCreationDialogVisible &&
                        !searchOpen &&
                        searchSelection == null &&
                        selectedPoi == null &&
                        identifiedMapFeature == null &&
                        distanceMeasurement == null &&
                        routeAnalysis == null &&
                        (
                            !mapSettings.distanceMeasurementEnabled ||
                                layerPreferences.state.measureHintSeen
                        ),
                location = mapLocation.takeIf { locationState.hasPermission && locationMarkerFresh },
                target = liveMapPosition?.target.takeIf { mapUiState.mapMode.isDetachedFromLocation },
                routingDataVersion = routingDataVersion,
                gpx = gpxSettings,
                general = generalSettings,
            ),
        )
    val gpxOverlayState =
        rememberGpxOverlayState(
            gpxOverlays = gpxOverlays,
            routePreview =
                rememberPhoneRouteToolsPreviewOverlay(routeToolsState, gpxSettings) ?: liveRoute?.preview?.overlay,
            showTracks = mapUiState.contentVisibility.gpxTracks || trackOverlays.hasTemporaryOverlays,
            settings = gpxSettings,
        )
    val selectLocalMapLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                withOfflineMapLoading {
                    val imported =
                        withContext(Dispatchers.IO) {
                            offlineMapStore.import(context.contentResolver, uri)
                        }
                    when (imported) {
                        is PhoneOfflineMapImportResult.Success -> {
                            val importedMap = imported.map
                            offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                            switchToOfflineMap(importedMap)
                        }

                        is PhoneOfflineMapImportResult.Failure -> {
                            offlineMapError = imported.error
                        }
                    }
                }
            }
        }
    val selectElevationLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenMultipleDocuments(),
        ) { uris ->
            if (uris.isEmpty()) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val imported =
                    withContext(Dispatchers.IO) {
                        elevationStore.import(context.contentResolver, uris)
                    }
                if (imported > 0) {
                    hasElevationData = true
                    terrainDataVersion += 1L
                    elevationRepository.invalidate()
                }
            }
        }
    val selectElevationFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val selectionError =
                    withContext(Dispatchers.IO) { elevationFolderSource.selectFolder(treeUri) }
                if (selectionError != null) {
                    elevationFolderSync = PhoneElevationFolderSyncResult(error = selectionError)
                    return@launch
                }
                elevationFolderSync = withContext(Dispatchers.IO) { elevationFolderSource.syncSelectedFolder() }
                hasSelectedElevationFolder = elevationFolderSource.hasSelectedFolder()
                hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
                terrainDataVersion += 1L
                elevationRepository.invalidate()
            }
        }
    val selectRoutingFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val selectionError =
                    withContext(Dispatchers.IO) { routingFolderSource.selectFolder(treeUri) }
                if (selectionError != null) {
                    routingFolderSync = PhoneRoutingFolderSyncResult(error = selectionError)
                    return@launch
                }
                routingFolderSync = withContext(Dispatchers.IO) { routingFolderSource.syncSelectedFolder() }
                routingDataVersion += 1L
                hasSelectedRoutingFolder = routingFolderSource.hasSelectedFolder()
            }
        }
    val selectMapFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                withOfflineMapLoading {
                    val selectionError =
                        withContext(Dispatchers.IO) { mapFolderSource.selectFolder(treeUri) }
                    if (selectionError != null) {
                        offlineMapError = selectionError
                        return@withOfflineMapLoading
                    }
                    val syncResult = withContext(Dispatchers.IO) { mapFolderSource.syncSelectedFolder() }
                    offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                    hasSelectedMapFolder = mapFolderSource.hasSelectedFolder()
                    offlineMapError = syncResult.error
                }
            }
        }
    val selectGpxFolderLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocumentTree(),
        ) { treeUri ->
            if (treeUri == null) return@rememberLauncherForActivityResult
            coroutineScope.launch {
                val selectionError = withContext(Dispatchers.IO) { gpxFolderSource.selectFolder(treeUri) }
                if (selectionError != null) {
                    gpxFolderScan = PhoneGpxFolderScanResult(error = selectionError)
                    return@launch
                }
                gpxFolderScan = withContext(Dispatchers.IO) { gpxFolderSource.scanSelectedFolder() }
                hasSelectedGpxFolder = gpxFolderSource.hasSelectedFolder()
            }
        }
    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { permissions ->
            hasLocationPermission = permissions.values.any { granted -> granted }
            if (discoveryNearMePending && !hasLocationPermission) {
                discoveryNearMePending = false
                mapLocationMessage = R.string.discovery_location_permission
            }
        }

    val startMap = (mapUiState.source as? PhoneMapSource.Offline)?.map
    val startMapIdentity = startMap?.rendererIdentity
    val startBounds by produceState<PhoneMapStartBounds?>(null, startMapIdentity) {
        value =
            PhoneMapStartBounds(
                startMapIdentity,
                startMap?.let { map ->
                    withContext(Dispatchers.IO) { readPhoneMapStartBounds(map) }
                },
            )
    }
    val startBoundsReady =
        startBounds?.mapIdentity == startMapIdentity &&
            startBounds != null &&
            (startMap == null || startBounds?.bounds != null)
    val startCenterContextKey =
        remember(savedGpxGeometry, startMap?.selectionIdentity) {
            phoneMapStartCenterContextKey(savedGpxGeometry.map(PhoneMapGpxOverlay::id), startMap?.selectionIdentity)
        }
    val startCenterGpxCenter =
        remember(savedGpxGeometry, startBounds) { phoneMapGpxStartCenter(savedGpxGeometry, startBounds?.bounds) }
    var startupFallback by rememberSaveable { mutableStateOf(PhoneMapStartupFallback.WAITING) }
    LaunchedEffect(mapUiState.mapMode.isOffline) {
        if (mapUiState.mapMode.isOffline) startupFallback = PhoneMapStartupFallback.WAITING
    }
    LaunchedEffect(mapUiState.mapMode, mapLocation, hasAcceptedMapLocation) {
        val locationAvailable = mapLocation != null || hasAcceptedMapLocation
        val userDetached = mapUiState.mapMode.follow == PhoneMapFollowMode.FREE
        if (!mapUiState.mapMode.isOffline && (locationAvailable || userDetached)) {
            startupFallback = PhoneMapStartupFallback.CANCELLED
        }
    }
    LaunchedEffect(
        mapActive,
        mapUiState.mapMode.isOffline,
        mapUiState.mapMode.follow,
        mapLocation != null,
        hasAcceptedMapLocation,
        hasLocationPermission,
        startupFallback,
    ) {
        val locationAvailable = mapLocation != null || hasAcceptedMapLocation
        val canTrack = mapActive && !mapUiState.mapMode.isOffline && hasLocationPermission
        val waitingForFix = !locationAvailable && mapUiState.mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION
        if (canTrack && waitingForFix && startupFallback == PhoneMapStartupFallback.WAITING) {
            delay(15_000L)
            startupFallback = PhoneMapStartupFallback.READY
        }
    }
    val startCenteringEnabled = mapUiState.mapMode.isOffline || startupFallback == PhoneMapStartupFallback.READY
    LaunchedEffect(startCenteringEnabled, startBoundsReady, startCenterContextKey, startCenterGpxCenter, mapActive) {
        if (!startCenteringEnabled) {
            startCenterMemory = startCenterMemory.reset()
            return@LaunchedEffect
        }
        val locationAvailable = mapLocation != null || hasAcceptedMapLocation
        val followWithoutFix = !locationAvailable && mapUiState.mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION
        val fallbackReady =
            mapActive && startCenterGpxCenter != null && startupFallback == PhoneMapStartupFallback.READY
        val canApplyOnlineFallback = followWithoutFix && fallbackReady
        if (!startBoundsReady || (!mapUiState.mapMode.isOffline && !canApplyOnlineFallback)) {
            return@LaunchedEffect
        }
        val (memory, action) =
            startCenterMemory.resolve(
                contextKey = startCenterContextKey,
                hasGpx = savedGpxGeometry.isNotEmpty(),
                gpxCenter = startCenterGpxCenter,
            )
        startCenterMemory = memory
        if (action is PhoneMapStartCenterAction.Center) {
            mapUiState = mapUiState.requestStartCenter(action.target, action.zoom)
            if (!mapUiState.mapMode.isOffline) startupFallback = PhoneMapStartupFallback.CANCELLED
        }
    }
    LaunchedEffect(mapUiState.mapMode.isOffline, startCenterContextKey, mapCamera, mapUiState.cameraCommand) {
        if (mapUiState.mapMode.isOffline && mapUiState.cameraCommand == null) {
            startCenterMemory =
                startCenterMemory.saveViewport(
                    contextKey = startCenterContextKey,
                    center = PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude),
                    zoom = mapCamera.zoom,
                )
        }
    }

    LaunchedEffect(offlineMapStore, mapFolderSource) {
        val startupPreference = mapSourcePreference
        val startupSource = mapUiState.source
        var startupSelectionRequested = false
        val startupSelectionIsCurrent = {
            mapSourcePreference == startupPreference &&
                mapUiState.source == startupSource
        }
        try {
            loadPhoneOfflineMapsOnStartup(
                discover = {
                    withOfflineMapLoading {
                        withContext(Dispatchers.IO) { offlineMapStore.discover() }
                    }
                },
                synchronizeFolder = { withContext(Dispatchers.IO) { mapFolderSource.syncSelectedFolder() } },
                onDiscovered = { installedMaps ->
                    offlineMaps = installedMaps
                    offlineMapDiscoveryFinished = true
                    if (startupSelectionIsCurrent()) {
                        val selection =
                            resolvePhoneMapOfflineStartupSelection(startupPreference, startupSource, installedMaps)
                        val comparison = mapUiState.comparison.layer as? PhoneMapComparisonLayer.Offline
                        val comparisonAvailable =
                            comparison == null ||
                                installedMaps.any { it.selectionIdentity == comparison.map.selectionIdentity }
                        if (selection.map != null && comparisonAvailable) {
                            startupSelectionRequested = true
                            switchToOfflineMap(selection.map)
                        }
                    }
                },
                onSynchronized = { syncResult, discoveredMaps ->
                    offlineMaps = discoveredMaps
                    hasSelectedMapFolder = mapFolderSource.hasSelectedFolder()
                    offlineMapError = syncResult.error
                    if (!startupSelectionRequested && startupSelectionIsCurrent()) {
                        val selection =
                            resolvePhoneMapOfflineStartupSelection(startupPreference, startupSource, discoveredMaps)
                        if (selection.map != null) switchToOfflineMap(selection.map)
                        if (selection.missingMap) {
                            activateOnlineMap(selectedOnlineSource, false)
                            missingStartupOfflineMap = true
                            offlineMapError = PhoneOfflineMapError.MISSING
                        }
                    }
                    mapUiState = mapUiState.refreshOfflineMapSelections(offlineMaps)
                },
                onFinished = {
                    offlineMapDiscoveryFinished = true
                    offlineMapsLoaded = true
                },
            )
        } catch (error: java.io.IOException) {
            PhoneDebugCapture.log(
                "PhoneOfflineMapImport",
                "event=offline_map_startup_failed exception=${error.javaClass.simpleName}",
            )
            offlineMapError = PhoneOfflineMapError.FILE_NOT_READABLE
        } catch (error: SecurityException) {
            PhoneDebugCapture.log(
                "PhoneOfflineMapImport",
                "event=offline_map_startup_failed exception=${error.javaClass.simpleName}",
            )
            offlineMapError = PhoneOfflineMapError.FOLDER_PERMISSION_LOST
        }
    }
    LaunchedEffect(offlineMaps, offlineMapsLoaded) {
        mapUiState = mapUiState.refreshOfflineMapSelections(offlineMaps.takeIf { offlineMapsLoaded })
    }
    LaunchedEffect(gpxFolderSource) {
        gpxFolderScan = withContext(Dispatchers.IO) { gpxFolderSource.scanSelectedFolder() }
        hasSelectedGpxFolder = gpxFolderSource.hasSelectedFolder()
        gpxFolderScanLoaded = true
    }
    LaunchedEffect(elevationFolderSource) {
        elevationFolderSync = withContext(Dispatchers.IO) { elevationFolderSource.syncSelectedFolder() }
        hasSelectedElevationFolder = elevationFolderSource.hasSelectedFolder()
        hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
        terrainDataVersion += 1L
        elevationRepository.invalidate()
    }
    LaunchedEffect(routingFolderSource) {
        routingFolderSync = withContext(Dispatchers.IO) { routingFolderSource.syncSelectedFolder() }
        routingDataVersion += 1L
        hasSelectedRoutingFolder = routingFolderSource.hasSelectedFolder()
    }
    LaunchedEffect(mapUiState.contentVisibility.pois) {
        onPoiVisibilityChanged(mapUiState.contentVisibility.pois)
        if (!mapUiState.contentVisibility.pois) selectedPoi = null
    }
    LaunchedEffect(pois) {
        if (selectedPoi?.id !in pois.map(PhoneMapPoi::id).toSet()) selectedPoi = null
    }
    LaunchedEffect(pois.size, captureSessionId, captureActive) {
        if (captureActive) {
            PhoneDebugCapture.log(
                PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                "event=poi_result_state results=${pois.size}",
            )
        }
    }
    LaunchedEffect(
        selectedPoi?.id,
        poiSettings.popupAutoCloseEnabled,
        poiSettings.popupTimeoutSeconds,
    ) {
        if (selectedPoi == null || !poiSettings.popupAutoCloseEnabled) return@LaunchedEffect
        delay(poiSettings.popupTimeoutSeconds * 1_000L)
        selectedPoi = null
    }
    LaunchedEffect(mapUiState.source) {
        mapFeatureJob?.cancel()
        identifiedMapFeature = null
        tappedFeaturePin = null
        selectedCheckpointId = null
    }
    LaunchedEffect(identifiedMapFeature, poiSettings.tapPinClosesWithPopup) {
        if (identifiedMapFeature == null && poiSettings.tapPinClosesWithPopup) tappedFeaturePin = null
    }
    LaunchedEffect(
        identifiedMapFeature,
        poiSettings.popupAutoCloseEnabled,
        poiSettings.popupTimeoutSeconds,
    ) {
        if (identifiedMapFeature == null || !poiSettings.popupAutoCloseEnabled) return@LaunchedEffect
        delay(poiSettings.popupTimeoutSeconds * 1_000L)
        identifiedMapFeature = null
    }
    LaunchedEffect(poiCreationPoint) {
        val selectedPoint = poiCreationPoint ?: return@LaunchedEffect
        if (!poiCreationDialogVisible) {
            delay(PHONE_POI_SELECTION_PREVIEW_DELAY_MS)
            if (poiCreationPoint == selectedPoint) poiCreationDialogVisible = true
        }
    }
    LaunchedEffect(completedBundle) {
        if (completedBundle != null) {
            offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
            hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
            terrainDataVersion += 1L
            elevationRepository.invalidate()
            onPoiDataChanged()
        }
    }
    LaunchedEffect(
        mapActive,
        gpxSources,
        gpxFolderScan.files,
        initiallyEnabledGpxId,
        gpxSourcesLoading,
        gpxFolderScanLoaded,
    ) {
        if (mapActive && !gpxSourcesLoading && gpxFolderScanLoaded) {
            gpxViewModel.synchronize(gpxSources, gpxFolderScan.files, initiallyEnabledGpxId)
        }
    }
    // A previous map session's saved route must never be attached to a newly requested mission day.
    val initialPlannedSavedRouteId = remember(onPlannedRouteFinished != null) { routeToolsState.savedRouteId }
    LaunchedEffect(routeToolsState.savedRouteId) {
        val isPreviousPlannedResult =
            onPlannedRouteFinished != null && routeToolsState.savedRouteId == initialPlannedSavedRouteId
        if (routeToolsState.savedRouteId != null && !isPreviousPlannedResult) {
            onRouteSaved()
            onPlannedRouteFinished?.invoke(routeToolsState.savedRouteId)
            if (onPlannedRouteFinished != null) routeToolsViewModel.cancel()
            if (mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS) mapUiState = mapUiState.closeTool()
        }
    }
    PhoneRouteBuilderEffects(
        viewModel = routeToolsViewModel,
        screen = routeBuilderScreen,
        onClosePanel = { mapUiState = mapUiState.closeTool() },
        onLeft = { onPlannedRouteFinished?.invoke(null) },
    )
    LaunchedEffect(routePointSelectionPhase) {
        if (routePointSelectionPhase != null && mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS) {
            mapUiState = mapUiState.collapseTool()
        }
    }
    LaunchedEffect(mapSettings.distanceMeasurementEnabled) {
        if (!mapSettings.distanceMeasurementEnabled) distanceMeasurement = null
    }
    LaunchedEffect(
        mapActive,
        mapUiState.mapMode,
        mapSettings.autoRecenterEnabled,
        mapSettings.autoRecenterDelaySeconds,
    ) {
        if (!mapActive) return@LaunchedEffect
        if (!mapSettings.autoRecenterEnabled || !mapUiState.mapMode.canAutoRecenter) return@LaunchedEffect
        delay(mapSettings.autoRecenterDelaySeconds * 1_000L)
        if (mapUiState.mapMode.canAutoRecenter) {
            mapUiState = mapUiState.copy(mapMode = mapUiState.mapMode.recenterOnLocation())
            mapLocationMessage = null
        }
    }

    val onMapModePressed = {
        if (mapUiState.mapMode.isOffline) {
            mapUiState = mapUiState.toggleMapOrientation()
            cameraState = cameraState.copy(camera = cameraState.camera.forMapMode(mapUiState.mapMode))
        } else if (mapUiState.mapMode.isDetachedFromLocation) {
            if (!hasLocationPermission) {
                locationPermissionLauncher.launch(phoneMapLocationPermissions)
            } else if (mapLocation == null) {
                mapLocationMessage = R.string.map_location_waiting
            } else {
                mapUiState = mapUiState.copy(mapMode = mapUiState.mapMode.recenterOnLocation())
                mapLocationMessage = null
            }
        } else {
            mapUiState = mapUiState.toggleMapOrientation()
        }
    }

    val onToggleOfflineMode = {
        val mode = mapUiState.mapMode.toggleOfflineMode()
        mapUiState = mapUiState.copy(mapMode = mode)
        cameraState = cameraState.copy(camera = cameraState.camera.forMapMode(mode))
        mapLocationMessage = null
        if (!mode.isOffline && !hasLocationPermission) locationPermissionLauncher.launch(phoneMapLocationPermissions)
    }

    LaunchedEffect(mapGpsOff) {
        if (mapUiState.mapMode.isOffline != mapGpsOff) onToggleOfflineMode()
    }

    val onToggleAutoRecenter = {
        val enabled = !mapSettings.autoRecenterEnabled
        mapSettings = mapSettingsPreferences.save(mapSettings.copy(autoRecenterEnabled = enabled))
        Toast
            .makeText(
                context,
                if (enabled) R.string.map_auto_center_enabled else R.string.map_auto_center_disabled,
                Toast.LENGTH_SHORT,
            ).show()
    }

    val onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit = onStorageChangeRequested@{ target ->
        val current = offlineStorage.location()
        val pendingMigration = storageMigration.pending()
        val migrationInProgress = storageMigrationJob?.isCompleted == false
        if (migrationInProgress || storageChangeIsNoOp(target, current, offlineStorage, pendingMigration)) {
            return@onStorageChangeRequested
        }
        val selectedOfflineMapName = (mapUiState.source as? PhoneMapSource.Offline)?.map?.displayName
        storageMigrationJob =
            coroutineScope.launch {
                try {
                    storageMigrationState =
                        PhoneOfflineStorageMigrationState(
                            phase = PhoneOfflineStorageMigrationPhase.COPYING,
                            source = current,
                            target = target,
                            canCancel =
                                pendingMigration == null ||
                                    pendingMigration.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                                    pendingMigration.phase == PhoneOfflineStorageMigrationPhase.VERIFYING,
                            checking = true,
                        )
                    liveMapPosition = null
                    bundleViewModel.cancel()
                    fileTransferViewModel.cancelTransfer()
                    fileTransferViewModel.cancelPoiImport(context)
                    fileTransferViewModel.cancelRoutingDownload(context)
                    if (selectedOfflineMapName != null) {
                        mapUiState = mapUiState.changeBaseSource(PhoneMapSource.Online)
                        mapRuntime = mapRuntime.invalidate()
                    }
                    val operationsStopped =
                        withTimeoutOrNull(PHONE_STORAGE_OPERATION_STOP_TIMEOUT_MS) {
                            while (phoneStorageOperationsActive(bundleViewModel, fileTransferViewModel)) {
                                delay(PHONE_STORAGE_OPERATION_POLL_DELAY_MS)
                            }
                        } != null
                    if (!operationsStopped) {
                        storageMigrationState =
                            PhoneOfflineStorageMigrationState(
                                phase = PhoneOfflineStorageMigrationPhase.FAILED,
                                source = current,
                                target = target,
                                message =
                                    migrationTextResources.getString(
                                        R.string.storage_migration_active_data_operations_did_not_stop_in,
                                    ),
                            )
                        return@launch
                    }
                    delay(PHONE_STORAGE_RENDER_STOP_DELAY_MS)
                    val result =
                        storageMigration.move(target) { progress ->
                            withContext(Dispatchers.Main.immediate) {
                                storageMigrationState =
                                    PhoneOfflineStorageMigrationState(
                                        phase = progress.phase,
                                        source = progress.source,
                                        target = progress.target,
                                        copiedFiles = progress.copiedFiles,
                                        totalFiles = progress.totalFiles,
                                        requiredSpaceBytes = progress.requiredSpaceBytes,
                                        availableSpaceBytes = progress.availableSpaceBytes,
                                        copiedBytes = progress.copiedBytes,
                                        totalBytes = progress.totalBytes,
                                        canCancel =
                                            progress.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                                                progress.phase == PhoneOfflineStorageMigrationPhase.VERIFYING,
                                    )
                            }
                        }
                    when (result) {
                        is PhoneOfflineStorageMigrationResult.Success -> {
                            storageMigrationState =
                                PhoneOfflineStorageMigrationState(
                                    phase = PhoneOfflineStorageMigrationPhase.COMPLETE,
                                    source = result.source,
                                    target = result.target,
                                    copiedFiles = result.copiedFiles,
                                    totalFiles = result.movedFiles,
                                    reusedFiles = result.reusedFiles,
                                    replacedFiles = result.replacedFiles,
                                )
                            bundleViewModel.refreshInstalledBundles()
                            elevationFolderSync =
                                withContext(Dispatchers.IO) { elevationFolderSource.syncSelectedFolder() }
                            hasSelectedElevationFolder = elevationFolderSource.hasSelectedFolder()
                            routingFolderSync = withContext(Dispatchers.IO) { routingFolderSource.syncSelectedFolder() }
                            hasSelectedRoutingFolder = routingFolderSource.hasSelectedFolder()
                            offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                            hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
                            terrainDataVersion += 1L
                            elevationRepository.invalidate()
                            onPoiDataChanged()
                            onRouteSaved()
                            selectedOfflineMapName
                                ?.let { name -> offlineMaps.firstOrNull { map -> map.displayName == name } }
                                ?.let { migratedMap ->
                                    switchToOfflineMap(migratedMap)
                                }
                        }

                        is PhoneOfflineStorageMigrationResult.Failure -> {
                            storageMigrationState =
                                PhoneOfflineStorageMigrationState(
                                    phase = PhoneOfflineStorageMigrationPhase.FAILED,
                                    source = current,
                                    target = target,
                                    message = result.message,
                                )
                        }
                    }
                } catch (cancelled: CancellationException) {
                    if (!coroutineScope.isActive) throw cancelled
                    storageMigrationState =
                        storageMigrationState.copy(
                            phase = PhoneOfflineStorageMigrationPhase.CANCELLED,
                            canCancel = false,
                            message = migrationTextResources.getString(R.string.storage_migration_cancelled_resume),
                        )
                    selectedOfflineMapName
                        ?.let { name -> offlineMaps.firstOrNull { map -> map.displayName == name } }
                        ?.let { originalMap -> switchToOfflineMap(originalMap) }
                } finally {
                    storageMigrationJob = null
                }
            }
    }

    val openContentRename: (PhoneMapManagedContent) -> Unit = { target ->
        contentRenameTarget = target
        contentNameInput = target.renameValue()
        contentActionError = null
    }
    val openContentDelete: (PhoneMapManagedContent) -> Unit = { target ->
        contentDeleteTarget = target
        contentActionError = null
    }
    val renameContent: suspend (PhoneMapManagedContent, String) -> Unit = { target, newName ->
        when (target) {
            is PhoneMapManagedContent.OfflineMap -> {
                val renamed = withContext(Dispatchers.IO) { offlineMapStore.rename(target.map, newName) }
                bundleStore.replaceManagedFileName(
                    oldFileName = target.map.displayName,
                    newFileName = renamed.displayName,
                    isMap = true,
                )
                mapSourcePreference =
                    mapSourcePreferences.replaceOfflineMapName(target.map.displayName, renamed.displayName)
                offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                mapUiState =
                    when (val comparisonLayer = mapUiState.comparison.layer) {
                        is PhoneMapComparisonLayer.Offline -> {
                            if (comparisonLayer.map.selectionIdentity == target.map.selectionIdentity) {
                                mapUiState.selectComparisonLayer(PhoneMapComparisonLayer.Offline(renamed))
                            } else {
                                mapUiState
                            }
                        }
                        else -> mapUiState
                    }
                val selectedMapIdentity = (mapUiState.source as? PhoneMapSource.Offline)?.map?.selectionIdentity
                if (selectedMapIdentity == target.map.selectionIdentity) {
                    switchToOfflineMap(renamed)
                }
                bundleViewModel.refreshInstalledBundles()
            }

            is PhoneMapManagedContent.Gpx -> {
                val folderFile = gpxFolderScan.files.firstOrNull { file -> file.id == target.item.id }
                if (folderFile != null) {
                    withContext(Dispatchers.IO) { gpxFolderSource.rename(folderFile, newName) }
                    gpxFolderScan = withContext(Dispatchers.IO) { gpxFolderSource.scanSelectedFolder() }
                } else {
                    onRenameRoute(target.item.id, newName)
                }
            }

            is PhoneMapManagedContent.Poi -> {
                val renamed = onRenamePoiSource(target.source.fileName, newName)
                bundleStore.replaceManagedFileName(
                    oldFileName = target.source.fileName,
                    newFileName = renamed,
                    isMap = false,
                )
                bundleViewModel.refreshInstalledBundles()
            }
        }
    }
    val deleteContent: suspend (PhoneMapManagedContent) -> Unit = { target ->
        when (target) {
            is PhoneMapManagedContent.OfflineMap -> {
                val selectedMapIdentity = (mapUiState.source as? PhoneMapSource.Offline)?.map?.selectionIdentity
                if (selectedMapIdentity == target.map.selectionIdentity) {
                    switchToOnlineMap()
                }
                withContext(Dispatchers.IO) { offlineMapStore.delete(target.map) }
                mapSourcePreference = mapSourcePreferences.forgetOfflineMapName(target.map.displayName)
                offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                mapUiState = mapUiState.refreshOfflineMapSelections(offlineMaps)
                bundleViewModel.refreshInstalledBundles()
            }

            is PhoneMapManagedContent.Gpx -> {
                val folderFile = gpxFolderScan.files.firstOrNull { file -> file.id == target.item.id }
                if (folderFile != null) {
                    withContext(Dispatchers.IO) { gpxFolderSource.delete(folderFile) }
                    gpxFolderScan = withContext(Dispatchers.IO) { gpxFolderSource.scanSelectedFolder() }
                } else {
                    onDeleteRoute(target.item.id)
                }
            }

            is PhoneMapManagedContent.Poi -> {
                onDeletePoiSource(target.source.fileName)
                bundleViewModel.refreshInstalledBundles()
            }
        }
    }

    val onlineMapTiltDegrees =
        phoneMapTiltDegrees(
            mapSettings.tiltedViewEnabled,
            mapUiState.source,
            selectedOnlineSource,
            mapUiState.comparison.layer,
        )
    val toolsState =
        MapToolsPanelState(
            maps =
                MapToolsMapsState(
                    source = mapUiState.source,
                    onlineSources =
                        PhoneMapRendererCatalog.availableOnlineSources(
                            mapSettings.hiddenOnlineSources,
                            mapSettings.onlineSourceOrder,
                        ),
                    selectedOnlineSource = selectedOnlineSource,
                    offlineMaps = offlineMaps,
                    isLoading = !offlineMapDiscoveryFinished || offlineMapLoadingCount > 0,
                    offlineMapAvailability =
                        offlineMaps.associate { map ->
                            map.displayName to
                                phoneOfflineMapAvailability(
                                    map = map,
                                    fallbackHasElevationData = hasElevationData,
                                    bundles = bundleUiState.installedBundles,
                                    healthByAreaId = bundleUiState.statusByAreaId,
                                )
                        },
                    preferredOfflineMapName = mapSourcePreference.offlineMapName,
                    hasSelectedFolder = hasSelectedMapFolder,
                    hasElevationData = hasElevationData,
                    hasSelectedElevationFolder = hasSelectedElevationFolder,
                    elevationFolderSync = elevationFolderSync,
                    hasSelectedRoutingFolder = hasSelectedRoutingFolder,
                    routingFolderSync = routingFolderSync,
                    offlineDataVersion = terrainDataVersion + routingDataVersion,
                    offlineDataDownloadBusy =
                        when (bundleUiState.download) {
                            is PhoneOfflineBundleDownloadState.Downloading,
                            is PhoneOfflineBundleDownloadState.Paused,
                            is PhoneOfflineBundleDownloadState.Stopped,
                            is PhoneOfflineBundleDownloadState.Failed,
                            -> true
                            else -> false
                        },
                    themeConfig = offlineThemeConfig,
                    settings = mapSettings,
                    compassSettings = compassSettings,
                    compassState = compassState,
                    previewCenter = mapCamera,
                ),
            gpx =
                MapToolsGpxState(
                    items = gpxUiState.items,
                    isLoading = gpxUiState.isLoading,
                    globalVisible = mapUiState.contentVisibility.gpxTracks,
                    settings = gpxSettings,
                    routeLibrarySourceCount = gpxSources.size,
                    hasSelectedFolder = hasSelectedGpxFolder,
                    selectedFolderName = gpxFolderScan.folderName,
                    folderError = gpxFolderScan.error,
                    customization = gpxCustomization,
                    sourcesReady = gpxSourcesReady,
                ),
            poi =
                MapToolsPoiState(
                    sources = poiSources,
                    globalVisible = mapUiState.contentVisibility.pois,
                    settings = poiSettings,
                ),
            layer =
                MapToolsLayerState(
                    base = mapUiState.source,
                    baseOnlineSource = selectedOnlineSource,
                    offlineMaps = offlineMaps,
                    onlineSources =
                        PhoneMapRendererCatalog.availableComparisonOnlineSources(
                            mapSettings.hiddenOnlineSources,
                            mapSettings.onlineSourceOrder,
                        ),
                    comparison = mapUiState.comparison,
                    baseThemeConfig = effectiveBaseThemeConfig,
                    comparisonThemeConfig = comparisonThemeConfig,
                    hasElevationData = hasElevationData,
                    mapSettings = mapSettings,
                    terrain3dEnabled = terrainPreview != null,
                ),
            general =
                MapToolsGeneralState(
                    settings = generalSettings,
                    sensorCapabilities = sensorCapabilities,
                    storageLocation = offlineStorage.location(),
                    externalStorageAvailable = offlineStorage.isExternalAvailable(),
                    storageNeedsCanonicalMigration = offlineStorage.needsCanonicalMigration(),
                    storageMigration = storageMigrationState,
                ),
        )
    val mapActions =
        MapToolsMapsActions(
            onSelectOnline = selectOnlineMap,
            onSwitchToOnline = switchToOnlineMap,
            onSelectOffline = { selectedMap ->
                coroutineScope.launch {
                    val error = withContext(Dispatchers.IO) { offlineMapStore.validate(selectedMap) }
                    if (error == null) {
                        switchToOfflineMap(selectedMap)
                    } else {
                        offlineMapError = error
                    }
                }
            },
            onRenameOfflineMap = { map -> openContentRename(PhoneMapManagedContent.OfflineMap(map)) },
            onDeleteOfflineMap = { map -> openContentDelete(PhoneMapManagedContent.OfflineMap(map)) },
            onDownloadMapData = { map, elevation, routing ->
                val started = bundleViewModel.startForMap(map, elevation, routing, mapSettings.demSource)
                if (started) showOfflineBundleDownload = true
                started
            },
            onDownloadElevationForBundleArea = { areaId ->
                elevationBundleAreaId = areaId
                showOfflineBundleDownload = true
            },
            onImportMap = { selectLocalMapLauncher.launch(arrayOf("application/octet-stream")) },
            onImportElevation = {
                selectElevationLauncher.launch(
                    arrayOf("application/octet-stream", "application/gzip", "application/zip"),
                )
            },
            onOfflineDataChanged = {
                coroutineScope.launch {
                    hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
                    terrainDataVersion += 1L
                    elevationRepository.invalidate()
                }
            },
            onSelectElevationFolder = { selectElevationFolderLauncher.launch(null) },
            onRescanElevationFolder = {
                coroutineScope.launch {
                    elevationFolderSync =
                        withContext(Dispatchers.IO) { elevationFolderSource.syncSelectedFolder() }
                    hasSelectedElevationFolder = elevationFolderSource.hasSelectedFolder()
                    hasElevationData = withContext(Dispatchers.IO) { elevationStore.hasData() }
                    terrainDataVersion += 1L
                    elevationRepository.invalidate()
                }
            },
            onClearElevationFolder = {
                elevationFolderSource.clearSelectedFolder()
                hasSelectedElevationFolder = false
                elevationFolderSync = PhoneElevationFolderSyncResult()
            },
            onSelectRoutingFolder = { selectRoutingFolderLauncher.launch(null) },
            onRescanRoutingFolder = {
                coroutineScope.launch {
                    routingFolderSync =
                        withContext(Dispatchers.IO) { routingFolderSource.syncSelectedFolder() }
                    routingDataVersion += 1L
                    hasSelectedRoutingFolder = routingFolderSource.hasSelectedFolder()
                }
            },
            onClearRoutingFolder = {
                routingFolderSource.clearSelectedFolder()
                hasSelectedRoutingFolder = false
                routingFolderSync = PhoneRoutingFolderSyncResult()
            },
            onSelectFolder = { selectMapFolderLauncher.launch(null) },
            onRescanFolder = {
                coroutineScope.launch {
                    withOfflineMapLoading {
                        val syncResult = withContext(Dispatchers.IO) { mapFolderSource.syncSelectedFolder() }
                        offlineMaps = withContext(Dispatchers.IO) { offlineMapStore.discover() }
                        hasSelectedMapFolder = mapFolderSource.hasSelectedFolder()
                        offlineMapError = syncResult.error
                    }
                }
            },
            onClearFolder = {
                mapFolderSource.clearSelectedFolder()
                hasSelectedMapFolder = false
            },
            onOpenTheme = { showOfflineThemeSelector = true },
            onOpenSettingsSection = { section ->
                mapUiState =
                    mapUiState.copy(
                        toolPanel = mapUiState.toolPanel.showFeatureSettingsSection(section),
                    )
            },
            onSettingsChanged = { settings ->
                val previousDemSource = mapSettings.demSource
                mapSettings = mapSettingsPreferences.save(settings)
                if (previousDemSource != mapSettings.demSource) {
                    terrainDataVersion += 1L
                    elevationRepository.invalidate()
                    hasElevationData = elevationStore.hasData()
                }
            },
            onCompassSettingsChanged = { settings ->
                compassSettings = compassSettingsPreferences.save(settings)
            },
            onCalibrateCompass = compassSensorSource::recalibrate,
        )

    val mapPointerCoordinate =
        liveMapPosition?.target
            ?: PhoneMapCoordinate(
                latitude = mapCamera.latitude,
                longitude = mapCamera.longitude,
            )
    val onSelectRoutePoint: (PhoneMapCoordinate) -> Unit = { point ->
        routeToolsViewModel.selectMapPoint(
            point = GeoPoint(latitude = point.latitude, longitude = point.longitude),
            currentLocation = routeBuilderScreen.currentLocation,
        )
    }
    val onOpenRouteToolsSettings = { mapUiState = mapUiState.openFeatureSettings(MapTool.GPX) }
    val routeToolsActions =
        PhoneRouteToolsActions(
            onChooseToolKind = routeToolsViewModel::chooseToolKind,
            onOnlineRouting = routeToolsViewModel::setOnlineRouting,
            onSelectModificationMode = routeToolsViewModel::chooseModificationMode,
            onSelectRoute = routeToolsViewModel::selectRoute,
            onCoordinatesChanged = routeToolsViewModel::updateCoordinates,
            onResetMapPoints = routeToolsViewModel::resetMapPoints,
            onCreate = { routeToolsViewModel.create(mapLocation) },
            onOpenSettings = onOpenRouteToolsSettings,
            onPlanAcrossDays =
                onPlanAcrossDays?.let { openPlanner ->
                    {
                        val routeId = routeToolsState.selectedRouteId
                        routeToolsViewModel.cancel()
                        openPlanner(routeId)
                    }
                },
            onDismiss = {
                routeToolsViewModel.cancel()
                onPlannedRouteFinished?.invoke(null)
                if (mapUiState.toolPanel.activeTool == MapTool.GPX_TOOLS) mapUiState = mapUiState.closeTool()
            },
        )
    val onOpenRouteTools = {
        // The route builder draws on the 2D map only.
        terrainPreviewRequested = false
        terrainPreview = null
        clearRouteAnalysis()
        poiCreationActive = false
        poiCreationPoint = null
        poiCreationDialogVisible = false
        selectedPoi = null
        identifiedMapFeature = null
        tappedFeaturePin = null
        selectedCheckpointId = null
        distanceMeasurement = null
        routeToolsViewModel.openBuilder(gpxUiState.items)
        mapUiState = mapUiState.closeTool().copy(toolLauncherExpanded = false)
    }
    val routeBuilderActions =
        PhoneRouteBuilderScreenActions(
            onAddPoint = { onSelectRoutePoint(mapPointerCoordinate) },
            onOpenPanel = { mapUiState = mapUiState.openToolPage(MapTool.GPX_TOOLS, featureSettings = false) },
            onOpenSettings = routeToolsActions.onOpenSettings,
            onDismiss = routeToolsActions.onDismiss,
            onCreate = routeToolsActions.onCreate,
            onPlanAcrossDays = routeToolsActions.onPlanAcrossDays,
        )
    val onAddPoi = {
        clearRouteAnalysis()
        selectedPoi = null
        searchOpen = false
        searchViewModel.controller.cancel()
        searchSelection = null
        distanceMeasurement = null
        discoveryPickingPoint = false
        discoveryNearMePending = false
        hikeController?.cancelCheckpoint()
        poiCreationActive = false
        poiCreationPoint = null
        poiCreationDialogVisible = true
        poiNameInput = ""
        poiCreationError = false
        mapUiState = mapUiState.closeTool().copy(toolLauncherExpanded = false)
    }
    val onDistanceMeasurementGesture: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit = { first, second ->
        if (mapSettings.distanceMeasurementEnabled) {
            distanceMeasurement = PhoneMapDistanceMeasurement(first, second)
        }
    }
    val onDistanceMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit = { index, point ->
        if (mapSettings.distanceMeasurementEnabled) {
            distanceMeasurement = distanceMeasurement?.moveEndpoint(index, point)
        }
    }
    val onSelectPoiPoint: (PhoneMapCoordinate) -> Unit = { point ->
        poiCreationActive = false
        poiCreationPoint = point
        poiCreationDialogVisible = false
        poiCreationError = false
    }
    val onSelectDiscoveryPoint: (PhoneMapCoordinate) -> Unit = { point ->
        discoveryPickingPoint = false
        discoveryNearMePending = false
        discoverySearchPoint = point
        searchSelection = null
        selectedPoi = null
        hasFittedGpxOverlay = true
        discoveryViewModel.controller.submit(
            TrailDiscoveryQuery(GeoPoint(point.latitude, point.longitude)),
            discoveryViewModel.settings.value.enabled,
        )
        mapUiState = mapUiState.requestSearchTarget(point, mapCamera.bearingDegrees)
    }
    LaunchedEffect(discoveryNearMePending, hasLocationPermission, mapLocation) {
        if (discoveryNearMePending && hasLocationPermission) {
            val nearby = discoveryCurrentLocationQuery(mapLocation, android.os.SystemClock.elapsedRealtime())
            if (nearby != null) {
                mapLocationMessage = null
                onSelectDiscoveryPoint(PhoneMapCoordinate(nearby.center.latitude, nearby.center.longitude))
            }
        }
    }
    LaunchedEffect(weatherPointSelection) {
        if (weatherPointSelection) {
            clearRouteAnalysis()
            mapToolbarHidden = false
            searchOpen = false
            searchViewModel.controller.cancel()
            hasFittedGpxOverlay = true
            discoveryPickingPoint = false
            discoveryNearMePending = false
            discoveryOpen = false
            poiCreationActive = false
            poiCreationPoint = null
            poiCreationDialogVisible = false
            selectedPoi = null
            searchSelection = null
            mapUiState =
                mapUiState
                    .closeTool()
                    .copy(
                        toolLauncherExpanded = false,
                        mapMode = mapUiState.mapMode.detachFromLocation(mapCamera.bearingDegrees),
                    )
        }
    }
    val onMapTap: (PhoneMapCoordinate) -> Unit = mapTap@{ point ->
        // A tap that just missed the mode button is neither a map tap nor a feature tap.
        if (mapTapGuard.isLastTouchGuarded()) return@mapTap
        // Map tools read or write the data being moved, so the map stays view-only during a move.
        if (storageMigrationState.phase.isPhoneStorageMigrationActive()) return@mapTap
        idleMapTap = null
        mapFeatureJob?.cancel()
        identifiedMapFeature = null
        tappedFeaturePin = null
        selectedCheckpointId = null
        // Only a plain tap, with no tool active, can open a checkpoint's callout.
        val checkpointHit =
            phoneMapCheckpointAtTap(
                hike = hikeUi.takeIf { mapUiState.contentVisibility.gpxTracks && hikeTrackEnabled },
                camera = mapCamera,
                tap = point,
                tolerancePx = checkpointTapTolerancePx,
            )
        if (weatherPointSelection) {
            onWeatherPointSelected(point, null)
        } else if (hikeUi.pickingCheckpoint) {
            hikeController?.checkpointAt(GeoPoint(point.latitude, point.longitude))
        } else if (discoveryPickingPoint) {
            onSelectDiscoveryPoint(point)
        } else if (distanceMeasurement != null) {
            // The measurement stays until its card's Clear button; a map tap leaves it alone.
            return@mapTap
        } else if (poiCreationActive) {
            onSelectPoiPoint(point)
        } else if (routeToolsState.isOpen) {
            onSelectRoutePoint(point)
        } else if (checkpointHit != null) {
            selectedPoi = null
            selectedCheckpointId = checkpointHit
        } else {
            val togglesToolbar = !searchOpen && mapSettings.tapTogglesFullscreen(mapToolbarHidden)
            if (togglesToolbar) {
                mapToolbarHidden = !mapToolbarHidden
                if (mapToolbarHidden) mapUiState = mapUiState.copy(toolLauncherExpanded = false)
            }
            idleMapTap = PhoneMapIdleTap(point, SystemClock.uptimeMillis(), togglesToolbar)
        }
    }
    val onMapFeatureTap: (PhoneOfflineMapFeatureQuery) -> Unit = { query ->
        val tap = idleMapTap
        idleMapTap = null
        if (tap != null && tap.matches(query, SystemClock.uptimeMillis())) {
            mapFeatureJob?.cancel()
            mapFeatureJob =
                coroutineScope.launch {
                    val startedAtNanos = System.nanoTime()
                    val feature =
                        withContext(Dispatchers.IO) {
                            runCatching { identifyPhoneOfflineMapFeature(query) }.getOrNull()
                        }
                    PhoneDebugCapture.log(
                        PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                        "event=map_feature_identify found=${feature != null} " +
                            "kind=${feature?.kind?.name?.lowercase() ?: "none"} zoom=${query.zoom} " +
                            "durationMs=${(System.nanoTime() - startedAtNanos) / PHONE_MAP_NANOS_PER_MILLISECOND}",
                    )
                    if (feature != null && selectedPoi == null) {
                        identifiedMapFeature = feature
                        tappedFeaturePin = PhoneMapCoordinate(feature.location.latitude, feature.location.longitude)
                        // A tap that names something keeps the toolbar as it was.
                        if (tap.toggledToolbar) mapToolbarHidden = !mapToolbarHidden
                    }
                }
        }
    }
    val onHikeAwarePoiSelected: (PhoneMapPoi) -> Unit = { poi ->
        if (weatherPointSelection) {
            onWeatherPointSelected(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude), poi.label)
        } else if (hikeUi.pickingCheckpoint) {
            hikeController?.checkpointAt(
                poi.location,
                poi.label.orEmpty(),
                "poi/${poi.sourceId}/${poi.id}",
                requireOnRoute = false,
            )
        } else if (discoveryPickingPoint) {
            onSelectDiscoveryPoint(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude))
        } else if (poiCreationActive) {
            onSelectPoiPoint(PhoneMapCoordinate(poi.location.latitude, poi.location.longitude))
        } else {
            mapFeatureJob?.cancel()
            identifiedMapFeature = null
            tappedFeaturePin = null
            selectedPoi = poi
        }
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    val handleMapLongPress: (PhoneMapCoordinate) -> Unit = fun(point) {
        if (weatherPointSelection) {
            onWeatherPointSelected(point, null)
            return
        }
        // A moon is grabbed within the same finger reach as a checkpoint callout.
        val missionTakesLongPress = {
            val reachMeters =
                mapCamera.groundResolutionMetersPerPixel
                    ?.takeIf { it > 0.0 && it.isFinite() }
                    ?.let { it * checkpointTapTolerancePx }
            missionLayer != null && reachMeters != null && onMissionLongPress(point, reachMeters)
        }
        // A point pick in progress comes first; the mission check only runs when nothing is picking.
        if (hikeUi.pickingCheckpoint || discoveryPickingPoint || missionTakesLongPress()) {
            if (hikeUi.pickingCheckpoint) {
                hikeController?.checkpointAt(GeoPoint(point.latitude, point.longitude))
            } else if (discoveryPickingPoint) {
                onSelectDiscoveryPoint(point)
            }
            return
        }
        val canAnalyzeRoute =
            isPhoneMapRouteAnalysisAvailable(
                inspectionEnabled = gpxSettings.inspectionEnabled,
                gpxTracksVisible = mapUiState.contentVisibility.gpxTracks,
                routeToolsOpen = routeToolsState.isOpen,
                poiCreationActive = poiCreationActive,
                poiCreationPointSet = poiCreationPoint != null,
            )
        if (canAnalyzeRoute) {
            val phase =
                if (routeAnalysisSelectingPointB) {
                    PhoneMapRouteAnalysisSelectionPhase.POINT_B
                } else {
                    PhoneMapRouteAnalysisSelectionPhase.POINT_A
                }
            val currentAnalysis = routeAnalysis
            val currentTrackRevision = routeAnalysisTrackRevision
            val enabledItems =
                gpxViewModel.uiState.value.items
                    .filter(PhoneMapGpxItem::enabled)
            val candidateItems =
                if (phase == PhoneMapRouteAnalysisSelectionPhase.POINT_B) {
                    enabledItems.filter { item ->
                        item.id == currentAnalysis?.trackId &&
                            currentTrackRevision?.isAvailableIn(listOf(item), gpxTracksVisible = true) == true
                    }
                } else {
                    enabledItems
                }
            if (candidateItems.isEmpty()) {
                if (phase == PhoneMapRouteAnalysisSelectionPhase.POINT_B) {
                    clearRouteAnalysis()
                } else {
                    invalidateRouteAnalysisRequest()
                }
                return
            }
            cancelRouteAnalysisJob()
            val settingsSnapshot = gpxSettings
            val generalSettingsSnapshot = generalSettings
            val (requestState, request) =
                routeAnalysisRequestState.begin(
                    PhoneMapRouteAnalysisRequestInput(
                        phase = phase,
                        press = point,
                        candidateItems = candidateItems,
                        currentAnalysis = currentAnalysis,
                        currentTrackRevision = currentTrackRevision,
                        settings = settingsSnapshot,
                        generalSettings = generalSettingsSnapshot,
                    ),
                )
            routeAnalysisRequestState = requestState
            routeAnalysisPendingRequest = request
            val startedAtNanos = System.nanoTime()
            PhoneDebugCapture.log(
                PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                phoneMapRouteAnalysisDiagnosticLine(
                    PhoneMapRouteAnalysisDiagnosticOutcome.STARTED,
                    request,
                    durationMillis = 0L,
                ),
            )
            val job =
                coroutineScope.launch {
                    try {
                        val result =
                            runCatching {
                                withContext(Dispatchers.Default) { computePhoneMapRouteAnalysisRequest(request) }
                            }.getOrElse { failure ->
                                val outcome =
                                    if (failure is CancellationException) {
                                        PhoneMapRouteAnalysisDiagnosticOutcome.CANCELLED
                                    } else {
                                        PhoneMapRouteAnalysisDiagnosticOutcome.FAILED
                                    }
                                PhoneDebugCapture.log(
                                    PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                                    phoneMapRouteAnalysisDiagnosticLine(
                                        outcome,
                                        request,
                                        (System.nanoTime() - startedAtNanos) / PHONE_MAP_NANOS_PER_MILLISECOND,
                                        stale = routeAnalysisRequestState.generation != request.generation,
                                    ) +
                                        if (outcome == PhoneMapRouteAnalysisDiagnosticOutcome.FAILED) {
                                            " category=analysis_error"
                                        } else {
                                            ""
                                        },
                                )
                                throw failure
                            }
                        var outcome = phoneMapRouteAnalysisDiagnosticOutcome(result, canPublish = false)
                        if (result != null) {
                            val currentItems = gpxViewModel.uiState.value.items
                            val routeAnalysisAvailable =
                                isPhoneMapRouteAnalysisAvailable(
                                    inspectionEnabled = gpxSettings.inspectionEnabled,
                                    gpxTracksVisible = mapUiState.contentVisibility.gpxTracks,
                                    routeToolsOpen = routeToolsState.isOpen,
                                    poiCreationActive = poiCreationActive,
                                    poiCreationPointSet = poiCreationPoint != null,
                                )
                            val canPublish =
                                routeAnalysisRequestState.canPublish(
                                    request = request,
                                    result = result,
                                    current =
                                        PhoneMapRouteAnalysisRequestCurrentState(
                                            phase =
                                                if (routeAnalysisSelectingPointB) {
                                                    PhoneMapRouteAnalysisSelectionPhase.POINT_B
                                                } else {
                                                    PhoneMapRouteAnalysisSelectionPhase.POINT_A
                                                },
                                            analysis = routeAnalysis,
                                            trackRevision = routeAnalysisTrackRevision,
                                            items = currentItems,
                                            routeAnalysisAvailable = routeAnalysisAvailable,
                                            gpxTracksVisible = mapUiState.contentVisibility.gpxTracks,
                                            settings = gpxSettings,
                                            generalSettings = generalSettings,
                                        ),
                                )
                            outcome = phoneMapRouteAnalysisDiagnosticOutcome(result, canPublish)
                            if (canPublish) {
                                if (phase == PhoneMapRouteAnalysisSelectionPhase.POINT_A) selectedPoi = null
                                routeAnalysis = result.analysis
                                savedRouteAnalysisSelection = result.savedSelection()
                                routeAnalysisTrackRevision = result.trackRevision
                                routeAnalysisSelectingPointB = false
                            }
                        }
                        PhoneDebugCapture.log(
                            PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                            phoneMapRouteAnalysisDiagnosticLine(
                                outcome,
                                request,
                                (System.nanoTime() - startedAtNanos) / PHONE_MAP_NANOS_PER_MILLISECOND,
                            ),
                        )
                    } finally {
                        if (routeAnalysisPendingRequest === request) {
                            routeAnalysisPendingRequest = null
                            routeAnalysisJob = null
                        }
                    }
                }
            routeAnalysisJob = job
        }
    }
    // Map tools read or write the data being moved, so the map stays view-only during a move.
    val onMapLongPress: (PhoneMapCoordinate) -> Unit = { point ->
        if (!storageMigrationState.phase.isPhoneStorageMigrationActive()) handleMapLongPress(point)
    }
    val savePoi = {
        val point = poiCreationPoint
        if (point != null && !poiCreationBusy) {
            poiCreationBusy = true
            coroutineScope.launch {
                val result =
                    runCatching {
                        withContext(Dispatchers.IO) {
                            userPoiStore.create(
                                latitude = point.latitude,
                                longitude = point.longitude,
                                name = poiNameInput,
                            )
                        }
                    }
                poiCreationBusy = false
                result
                    .onSuccess {
                        poiCreationPoint = null
                        poiCreationDialogVisible = false
                        poiNameInput = ""
                        poiCreationError = false
                        onPoiDataChanged()
                    }.onFailure {
                        poiCreationError = true
                    }
            }
        }
    }
    val onToolPanelBack = {
        if (settingsPage && mapUiState.toolPanel.featureSettingsSection == MapToolFeatureSettingsSection.ROOT) {
            mapUiState = mapUiState.leaveSettingsPage(returnsToGeneral = initialToolSettings)
            onOpenMenu()
        } else {
            mapUiState = mapUiState.onMapBack()
        }
    }
    val onMapBack = {
        when {
            weatherPointSelection -> onCancelWeatherPoint()
            discoveryPickingPoint || discoveryNearMePending -> {
                discoveryPickingPoint = false
                discoveryNearMePending = false
            }
            settingsPage -> onToolPanelBack()
            hikeUi.pickingCheckpoint -> hikeController?.cancelCheckpoint()
            searchOpen -> {
                searchOpen = false
                searchViewModel.controller.cancel()
            }
            searchSelection != null -> searchSelection = null
            routeAnalysis != null ||
                savedRouteAnalysisSelection != null ||
                routeAnalysisJob != null ||
                routeAnalysisSelectingPointB -> clearRouteAnalysis()
            poiCreationDialogVisible -> {
                if (!poiCreationBusy) {
                    poiCreationDialogVisible = false
                    poiCreationPoint = null
                    poiCreationError = false
                }
            }
            poiCreationPoint != null -> {
                poiCreationPoint = null
                poiCreationDialogVisible = false
                poiCreationError = false
            }
            poiCreationActive -> poiCreationActive = false
            routeBuilderVisible &&
                mapUiState.toolPanel.mode == MapToolPanelMode.CLOSED &&
                !mapUiState.toolLauncherExpanded -> routeBuilder.close(routeToolsActions.onDismiss)
            else -> onToolPanelBack()
        }
    }

    BackHandler(
        enabled =
            weatherPointSelection ||
                hikeUi.pickingCheckpoint ||
                searchOpen ||
                searchSelection != null ||
                mapUiState.toolPanel.mode != MapToolPanelMode.CLOSED ||
                mapUiState.toolLauncherExpanded ||
                poiCreationActive ||
                poiCreationDialogVisible ||
                poiCreationPoint != null ||
                (isVisible && routeBuilderVisible) ||
                routeAnalysis != null ||
                savedRouteAnalysisSelection != null ||
                routeAnalysisJob != null ||
                routeAnalysisSelectingPointB,
    ) {
        onMapBack()
    }
    val waitingForOfflineMaps =
        shouldWaitForPhoneOfflineMapStartup(
            startupComplete = offlineMapsLoaded,
            source = mapUiState.source,
            comparison = mapUiState.comparison.layer,
            installedMaps = offlineMaps,
        )
    val comparisonOverlayAlpha = mapUiState.comparison.overlayAlpha()
    val storageMoveActive = storageMigrationState.phase.isPhoneStorageMigrationActive()
    val selectedOfflineComparison = mapUiState.comparison.layer as? PhoneMapComparisonLayer.Offline
    // Offline map files are renamed and deleted during a move; the selection returns once it ends.
    val offlineComparison = selectedOfflineComparison.takeUnless { storageMoveActive }
    val offlineComparisonSelectionGeneration = mapUiState.comparison.selectionGeneration
    val offlineComparisonActive = offlineComparison != null && comparisonOverlayAlpha > 0f
    val onlineComparison =
        (mapUiState.comparison.layer as? PhoneMapComparisonLayer.Online)
            ?.takeIf { comparison -> PhoneMapRendererCatalog.isOnlineSourceAvailable(comparison.source) }
    val onlineComparisonProvider =
        onlineComparison?.let { comparison ->
            PhoneMapRendererCatalog.providerForOnlineSource(comparison.source)
        }
    val onlineComparisonRendererProvider =
        onlineComparisonProvider ?: PhoneMapRendererCatalog.mainOnlineRasterProvider
    val onlineComparisonActive = onlineComparisonProvider != null && comparisonOverlayAlpha > 0f
    val handover =
        rememberPhoneMapComparisonHandover(
            comparisonOwns = offlineComparisonActive || onlineComparisonActive,
            comparisonCoversBase =
                mapUiState.source is PhoneMapSource.Offline && terrainPreview == null && comparisonOverlayAlpha >= 1f,
        )
    val activeOnlineBaseSource = selectedOnlineSource.takeIf { mapUiState.source == PhoneMapSource.Online }
    val activeOnlineBaseProviderId = selectedOnlineProvider.id.takeIf { activeOnlineBaseSource != null }
    val activeOnlineComparisonSource = onlineComparison?.source
    val activeOnlineComparisonProviderId = onlineComparisonProvider?.id
    val terrainAttributionLabel = stringResource(R.string.map_tools_maps_terrain_attribution)
    // The 3D view drapes the base map only, so an offline overlay is credited in 2D alone.
    val visibleOfflineMaps =
        listOfNotNull(
            (mapUiState.source as? PhoneMapSource.Offline)?.map?.takeIf { handover.baseVisible },
            offlineComparison?.map?.takeIf { terrainPreview == null && offlineComparisonActive },
        )
    val offlineMapCreditKey = visibleOfflineMaps.map(PhoneOfflineMap::rendererIdentity)
    val offlineMapAttributions by produceState(emptyList<String>(), offlineMapCreditKey) {
        value =
            withContext(Dispatchers.IO) {
                visibleOfflineMaps.mapNotNull { map ->
                    phoneOfflineMapAttribution(readPhoneOfflineMapHeaderComment(map))
                }
            }
    }
    val mapProviderAttributions =
        offlineMapAttributions +
            listOfNotNull(
                selectedOnlineProvider.takeIf { activeOnlineBaseSource != null },
                onlineComparisonProvider.takeIf { terrainPreview == null && onlineComparisonActive },
            ).map(OnlineMapProvider::attribution) +
            listOfNotNull(
                terrainPreview
                    ?.takeIf { it.onlineProvider != null && it.onlineElevationEnabled }
                    ?.let { "<a href=\"$PHONE_ONLINE_DEM_ATTRIBUTION_URL\">$terrainAttributionLabel</a>" },
            )
    val activeOnlineBase = PhoneMapLibreActiveSource(activeOnlineBaseSource, activeOnlineBaseProviderId)
    val activeOnlineComparison =
        PhoneMapLibreActiveSource(activeOnlineComparisonSource, activeOnlineComparisonProviderId)
    val activeMapLibreRenderErrors =
        mapLibreRenderErrors.errorsForSources(
            baseSource = activeOnlineBase,
            comparisonSource = activeOnlineComparison,
        )
    LaunchedEffect(activeOnlineBase, activeOnlineComparison) {
        mapLibreRenderErrors =
            mapLibreRenderErrors.clearObsoleteSources(
                baseSource = activeOnlineBase,
                comparisonSource = activeOnlineComparison,
            )
    }
    val comparisonOwnsSemanticOverlays =
        phoneMapComparisonOwnsSemanticOverlays(
            offlineComparisonActive = offlineComparisonActive,
            onlineComparisonActive = onlineComparisonActive,
        )
    val comparisonOwnsUserCamera =
        phoneMapComparisonOwnsUserCamera(
            offlineComparisonActive = offlineComparisonActive,
            onlineComparisonActive = onlineComparisonActive,
        )
    val currentComparisonActive = {
        mapUiState.comparison.layer != null && mapUiState.comparison.overlayAlpha() > 0f
    }
    val onBaseCameraInput = { cameraState = cameraState.beginInput(PhoneMapCameraRenderer.BASE) }
    val zoomHold = remember { PhoneMapZoomHold() }
    val onComparisonCameraInput = {
        if (currentComparisonActive()) cameraState = cameraState.beginInput(PhoneMapCameraRenderer.COMPARISON)
    }
    val onBaseCameraChanged: (PhoneMapCameraSnapshot) -> Unit = { camera ->
        cameraState =
            cameraState.update(
                PhoneMapCameraRenderer.BASE,
                camera.forMapMode(mapUiState.mapMode),
                currentComparisonActive(),
            )
    }
    val onComparisonCameraChanged: (PhoneMapCameraSnapshot) -> Unit = { camera ->
        cameraState =
            cameraState.update(
                PhoneMapCameraRenderer.COMPARISON,
                camera.forMapMode(mapUiState.mapMode),
                currentComparisonActive(),
            )
    }
    val comparisonOwnsFollowAndCommands =
        phoneMapComparisonOwnsFollowAndCommands(
            baseSource = mapUiState.source,
            onlineComparisonActive = onlineComparisonActive,
            offlineComparisonActive = offlineComparisonActive,
        )
    val comparisonOwnsInitialGpxFit =
        phoneMapComparisonOwnsInitialGpxFit(
            baseSource = mapUiState.source,
            onlineComparisonActive = onlineComparisonActive,
            offlineComparisonActive = offlineComparisonActive,
        )
    val panelLayoutKey = mapUiState.toolPanel.layoutKey()
    // Opening, resizing or closing a tool panel keeps a free map where it is instead of sliding it.
    LaunchedEffect(hikeMapViewport) {
        val (oldSize, oldPanelLayout) = keptMapViewport
        keptMapViewport = hikeMapViewport to panelLayoutKey
        val panelResized = oldPanelLayout != null && oldPanelLayout != panelLayoutKey
        if (!panelResized || mapUiState.mapMode.follow != PhoneMapFollowMode.FREE || terrainPreview != null) {
            return@LaunchedEffect
        }
        phoneMapCenterKeepingVisibleMap(
            mapCamera,
            oldSize.width,
            oldSize.height,
            hikeMapViewport.width,
            hikeMapViewport.height,
        )?.let { center -> mapUiState = mapUiState.requestPanelViewportCenter(center) }
    }
    // The Mission tab moves the camera only when the user picks another day, not on every recomposition.
    LaunchedEffect(missionLayer?.focusKey) {
        val focus = missionLayer?.focus ?: return@LaunchedEffect
        hasFittedGpxOverlay = true
        if (comparisonOwnsFollowAndCommands) onComparisonCameraInput() else onBaseCameraInput()
        mapUiState = mapUiState.requestSearchTarget(focus, mapCamera.bearingDegrees)
    }
    PhoneOfflineBundleBackgroundEffects(
        viewModel = bundleViewModel,
        mapVisible = isVisible,
        popupOpen = showOfflineBundleDownload,
    ) { showOfflineBundleDownload = true }
    PhoneGpxOpenFocusEffect(mapActive = mapActive, viewport = hikeMapViewport) { focus, camera ->
        if (camera != null) {
            hasFittedGpxOverlay = true
            if (comparisonOwnsFollowAndCommands) onComparisonCameraInput() else onBaseCameraInput()
        }
        val shown = mapUiState.contentVisibility
        mapUiState =
            mapUiState
                .closeTool()
                .copy(
                    contentVisibility =
                        shown.copy(
                            gpxTracks = shown.gpxTracks || focus.showTracks,
                            pois = shown.pois || focus.showPois,
                        ),
                ).let { shownState ->
                    camera?.let { (target, zoom) ->
                        shownState.requestTrackTarget(target, zoom, mapCamera.bearingDegrees)
                    } ?: shownState
                }
    }
    // The tool bar sits over the bottom of the visible map, so a centred Hike cursor stays above it.
    val hikeToolbarInsetPx =
        with(LocalDensity.current) { (if (mapToolbarVisible) LocalMapToolbarHeight.current else 0.dp).roundToPx() }
    PhoneHikeMapEffects(
        controller = hikeController,
        ui = hikeUi,
        location = mapLocation,
        visible = mapUiState.contentVisibility.gpxTracks && hikeTrackEnabled && !settingsPage,
        followingLocation = !mapUiState.mapMode.isDetachedFromLocation,
        onPan = { point, kind ->
            hasFittedGpxOverlay = true
            if (comparisonOwnsFollowAndCommands) onComparisonCameraInput() else onBaseCameraInput()
            mapUiState =
                when (kind) {
                    PhoneHikePanKind.ROUTE -> mapUiState.requestSearchTarget(point, mapCamera.bearingDegrees)
                    PhoneHikePanKind.CURSOR, PhoneHikePanKind.FOLLOW ->
                        mapUiState.requestVisibleCenterTarget(
                            target = point,
                            bottomInsetPx = hikeToolbarInsetPx,
                            keepZoom = kind == PhoneHikePanKind.FOLLOW,
                            currentBearingDegrees = mapCamera.bearingDegrees,
                        )
                }
        },
        onReturnToLive = {
            mapUiState = mapUiState.copy(mapMode = mapUiState.mapMode.recenterOnLocation())
        },
    )
    LaunchedEffect(comparisonOwnsFollowAndCommands, offlineComparisonActive) {
        if (comparisonOwnsFollowAndCommands && offlineComparisonActive) {
            onComparisonCameraInput()
        } else if (!currentComparisonActive()) {
            onBaseCameraInput()
        }
    }
    val baseOfflineMap = (mapUiState.source as? PhoneMapSource.Offline)?.map
    LaunchedEffect(
        mapUiState.source,
        selectedOnlineSource,
        offlineThemeConfig,
        mapSettings.onlineElevationEnabled,
        mapSettings.demSource,
        terrainDataVersion,
        mapSettings.terrain3dHikingThemeEnabled,
    ) {
        if (terrainPreviewRequested) {
            val center = terrainCenter[0]
            terrainPreview =
                PhoneWorldWindPreview(
                    map = baseOfflineMap,
                    onlineProvider = selectedOnlineProvider.takeIf { mapUiState.source == PhoneMapSource.Online },
                    onlineElevationEnabled = mapSettings.onlineElevationEnabled,
                    theme = offlineThemeConfig,
                    hikingThemeEnabled = mapSettings.terrain3dHikingThemeEnabled,
                    demSource = mapSettings.demSource,
                    terrainDataVersion = terrainDataVersion,
                    tiltDegrees = terrainTilt[0],
                    camera =
                        mapCamera.copy(
                            latitude = center?.latitude ?: mapCamera.latitude,
                            longitude = center?.longitude ?: mapCamera.longitude,
                        ),
                )
        }
    }
    val requestedBaseSourceId =
        if (missingStartupOfflineMap) {
            "offline-preferred"
        } else {
            baseOfflineMap?.opaqueDiagnosticId() ?: mapSourcePreference.onlineSource.diagnosticProviderId()
        }
    val effectiveBaseSourceId =
        when {
            baseOfflineMap == null -> selectedOnlineProvider.id
            !offlineMapsLoaded || baseOfflineMap in offlineMaps -> baseOfflineMap.opaqueDiagnosticId()
            else -> "none"
        }
    val baseFallbackReason =
        when {
            missingStartupOfflineMap -> "preferred_offline_map_missing"
            baseOfflineMap == null && requestedBaseSourceId != effectiveBaseSourceId -> "provider_unavailable"
            baseOfflineMap != null && offlineMapsLoaded && baseOfflineMap !in offlineMaps ->
                "offline_source_unavailable"
            else -> null
        }
    val selectedComparisonLayer = mapUiState.comparison.layer
    val requestedComparisonSourceId =
        when (selectedComparisonLayer) {
            null -> "none"
            is PhoneMapComparisonLayer.Online -> selectedComparisonLayer.source.diagnosticProviderId()
            is PhoneMapComparisonLayer.Offline -> selectedComparisonLayer.map.opaqueDiagnosticId()
        }
    val effectiveComparisonSourceId =
        when (selectedComparisonLayer) {
            null -> "none"
            is PhoneMapComparisonLayer.Online -> onlineComparisonProvider?.id ?: "none"
            is PhoneMapComparisonLayer.Offline ->
                selectedComparisonLayer.map.opaqueDiagnosticId().takeIf {
                    !offlineMapsLoaded || selectedComparisonLayer.map in offlineMaps
                } ?: "none"
        }
    val comparisonFallbackReason =
        when (selectedComparisonLayer) {
            null -> null
            is PhoneMapComparisonLayer.Online -> "provider_unavailable".takeIf { onlineComparisonProvider == null }
            is PhoneMapComparisonLayer.Offline ->
                "offline_source_unavailable".takeIf {
                    offlineMapsLoaded && selectedComparisonLayer.map !in offlineMaps
                }
        }
    val mapDiagnosticState =
        PhoneMapDiagnosticState(
            requestedBaseSourceId = requestedBaseSourceId,
            effectiveBaseSourceId = effectiveBaseSourceId,
            baseFallbackReason = baseFallbackReason,
            requestedComparisonSourceId = requestedComparisonSourceId,
            effectiveComparisonSourceId = effectiveComparisonSourceId,
            comparisonFallbackReason = comparisonFallbackReason,
            baseRenderer =
                baseOfflineMap?.let {
                    offlineMapDiagnosticRenderer(it, PhoneOfflineMapRendererRole.BASE, offlineRendererRefs)
                } ?: mapLibreDiagnosticRenderer(
                    "maplibre-base",
                    mapRuntime.generation.renderer,
                    mapRuntime.mapView,
                ),
            comparisonRenderer =
                when (selectedComparisonLayer) {
                    null -> null
                    is PhoneMapComparisonLayer.Online ->
                        mapLibreDiagnosticRenderer(
                            "maplibre-comparison",
                            comparisonMapRuntime.generation.renderer,
                            comparisonMapRuntime.mapView,
                        )
                    is PhoneMapComparisonLayer.Offline ->
                        offlineMapDiagnosticRenderer(
                            selectedComparisonLayer.map,
                            PhoneOfflineMapRendererRole.COMPARISON,
                            offlineRendererRefs,
                        )
                },
            comparisonMode =
                when (selectedComparisonLayer) {
                    null -> "none"
                    is PhoneMapComparisonLayer.Online -> "online"
                    is PhoneMapComparisonLayer.Offline -> "offline"
                },
            comparisonTransparencyPercent =
                mapUiState.comparison.transparencyPercent.takeIf { selectedComparisonLayer != null },
            appliedComparisonOpacity = comparisonOverlayAlpha.takeIf { selectedComparisonLayer != null },
            cameraAuthority = cameraState.publisher.name.lowercase(),
            touchOwner = if (comparisonOwnsUserCamera) "comparison" else "base",
            overlayOwner = if (comparisonOwnsSemanticOverlays) "comparison" else "base",
            locationOwner = phoneMapDiagnosticLocationOwner(offlineComparisonActive, onlineComparisonActive),
            locationFollowOwner = if (comparisonOwnsFollowAndCommands) "comparison" else "base",
            followMode =
                if (mapUiState.mapMode.isOffline) {
                    "offline"
                } else {
                    mapUiState.mapMode.follow.name
                        .lowercase()
                },
            orientation =
                mapUiState.mapMode.orientation.name
                    .lowercase(),
            panelMode =
                mapUiState.toolPanel.mode.name
                    .lowercase(),
            panelTool =
                mapUiState.toolPanel.activeTool
                    ?.name
                    ?.lowercase() ?: "none",
            panelContent =
                mapUiState.toolPanel.contentMode.name
                    .lowercase(),
            toolLauncherExpanded = mapUiState.toolLauncherExpanded,
        )
    val offlineMapRevisionSelections =
        buildMap<PhoneOfflineMapRendererRole, PhoneMapOfflineRevisionSelection> {
            baseOfflineMap?.let { map ->
                put(
                    PhoneOfflineMapRendererRole.BASE,
                    PhoneMapOfflineRevisionSelection(map.selectionIdentity, requestedBaseSourceId),
                )
            }
            (selectedComparisonLayer as? PhoneMapComparisonLayer.Offline)
                ?.map
                ?.let { map ->
                    put(
                        PhoneOfflineMapRendererRole.COMPARISON,
                        PhoneMapOfflineRevisionSelection(map.selectionIdentity, requestedComparisonSourceId),
                    )
                }
        }

    LaunchedEffect(
        mapDiagnosticState,
        offlineMapRevisionSelections,
        captureSessionId,
        captureActive,
    ) {
        PhoneMapStateDiagnostics.record(
            state = mapDiagnosticState,
            captureSessionId = captureSessionId,
            captureActive = captureActive,
            offlineMapSelections = offlineMapRevisionSelections,
        )
    }
    DisposableEffect(mapLocationSource) {
        val removeBeforeStopListener =
            PhoneDebugCapture.addBeforeStopListener {
                mapLocationSource.finishCaptureDiagnostics()
                PhoneMapLibreRenderDiagnostics.publishCaptureSnapshot()
            }
        onDispose { removeBeforeStopListener() }
    }
    LaunchedEffect(captureSessionId, captureActive, mapLocationSource) {
        if (captureActive) {
            PhoneMapLibreRenderDiagnostics.publishCaptureSnapshot()
            mapLocationSource.publishCaptureSnapshot()
            while (isActive) {
                delay(5_000L)
                PhoneDebugCapture.checkpoint()
            }
        }
    }
    val visibleGpxPointCount =
        gpxOverlays.sumOf { overlay -> overlay.segments.sumOf { segment -> segment.points.size } }
    val measurementEndpointCount = if (distanceMeasurement == null) 0 else 2
    val selectionMarkerCount = pointSelectionMarkers.size - measurementEndpointCount
    val routeAnalysisPointCount =
        routeAnalysis?.let { analysis -> if (analysis.pointB == null) 1 else 2 } ?: 0
    val selectionPhase =
        when {
            routeAnalysisSelectingPointB -> "route_analysis_point_b"
            routeAnalysisPointCount > 0 -> "route_analysis_complete"
            routeToolsState.pointSelectionPhase() != null ->
                routeToolsState.pointSelectionPhase()?.name?.lowercase() ?: "none"
            poiCreationActive -> "poi_location"
            searchSelection != null -> "search_result"
            else -> "none"
        }
    LaunchedEffect(
        captureSessionId,
        captureActive,
        gpxUiState.isLoading,
        gpxOverlays.size,
        visibleGpxPointCount,
        mapDiagnosticState.overlayOwner,
    ) {
        if (captureActive) {
            PhoneDebugCapture.log(
                PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                "event=gpx_overlay_state loading=${gpxUiState.isLoading} tracks=${gpxOverlays.size} " +
                    "points=$visibleGpxPointCount owner=${mapDiagnosticState.overlayOwner}",
            )
        }
    }
    LaunchedEffect(
        captureSessionId,
        captureActive,
        selectionMarkerCount,
        selectionPhase,
        routeAnalysisPointCount,
        measurementEndpointCount,
        mapDiagnosticState.overlayOwner,
    ) {
        if (captureActive) {
            PhoneDebugCapture.log(
                PHONE_MAP_FEATURE_DIAGNOSTICS_TAG,
                "event=map_selection_state phase=$selectionPhase markers=$selectionMarkerCount " +
                    "route_analysis_points=$routeAnalysisPointCount " +
                    "measurement_endpoints=$measurementEndpointCount owner=${mapDiagnosticState.overlayOwner}",
            )
        }
    }

    val mapSearchActions =
        PhoneMapSearchActions(
            onFocus = { searchOpen = true },
            onQueryChanged = { query ->
                searchViewModel.controller.edit(query, PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude))
            },
            onOnlineChanged = { enabled ->
                generalSettingsPreferences.setOnlineSearchEnabled(enabled)
                onlinePlaceSearchEnabled = enabled
                searchViewModel.controller.setContext(enabled, poiSources.enabledFileNames())
            },
            onSearch = {
                searchViewModel.controller.submit(
                    PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude),
                )
            },
            onResultSelected = { result ->
                if (searchViewModel.controller.state.value.reply.results
                        .any { it.id == result.id }
                ) {
                    searchViewModel.controller.cancel()
                    searchOpen = false
                    selectedPoi = null
                    searchSelection = result
                    if (weatherPointSelection) {
                        onWeatherPointSelected(result.point, result.label)
                    } else if (discoveryOpen && mapUiState.toolPanel.activeTool == MapTool.GPX) {
                        discoveryPickingPoint = false
                        discoveryNearMePending = false
                        discoverySearchPoint = result.point
                        discoveryViewModel.controller.submit(
                            TrailDiscoveryQuery(
                                GeoPoint(result.point.latitude, result.point.longitude),
                            ),
                            discoveryViewModel.settings.value.enabled,
                        )
                    }
                    hasFittedGpxOverlay = true
                    if (terrainPreview == null && comparisonOwnsFollowAndCommands) {
                        onComparisonCameraInput()
                    } else {
                        onBaseCameraInput()
                    }
                    mapUiState =
                        mapUiState.requestSearchTarget(result.point, mapCamera.bearingDegrees)
                }
            },
            onDismiss = {
                searchOpen = false
                searchViewModel.controller.cancel()
            },
        )

    // Shared by the 2D map and the 3D terrain view.
    val poiCreationSheet: @Composable () -> Unit = {
        phonePoiCreationSheet(
            state =
                PhonePoiCreationState(
                    point = poiCreationPoint,
                    name = poiNameInput,
                    saving = poiCreationBusy,
                    saveFailed = poiCreationError,
                ),
            coordinateSeed = mapPointerCoordinate,
            actions =
                PhonePoiCreationActions(
                    onPickMap = {
                        if (!poiCreationBusy) {
                            poiCreationPoint = null
                            poiCreationDialogVisible = false
                            poiCreationActive = true
                            poiCreationError = false
                        }
                    },
                    onCoordinatesSelected = { point ->
                        poiCreationActive = false
                        poiCreationPoint = point
                        poiCreationDialogVisible = true
                        poiCreationError = false
                        hasFittedGpxOverlay = true
                        if (comparisonOwnsFollowAndCommands) {
                            onComparisonCameraInput()
                        } else {
                            onBaseCameraInput()
                        }
                        mapUiState = mapUiState.requestSearchTarget(point, mapCamera.bearingDegrees)
                    },
                    onNameChanged = { name ->
                        poiNameInput = name
                        poiCreationError = false
                    },
                    onSave = savePoi,
                    onDismiss = {
                        if (!poiCreationBusy) {
                            poiCreationPoint = null
                            poiCreationDialogVisible = false
                            poiCreationError = false
                        }
                    },
                    onImportFile = { uri ->
                        poiCreationDialogVisible = false
                        coroutineScope.launchPhonePoiFileImport(context, uri, onPoiDataChanged)
                    },
                ),
        )
    }

    MapToolScaffold(
        headerContent = header@{ tool ->
            if (!isVisible) return@header
            when (tool) {
                MapTool.REC ->
                    phoneRecordingHeaderActions(generalSettings) { settings ->
                        generalSettings = generalSettingsPreferences.save(settings)
                    }
                MapTool.HIKE -> hikeHeaderAction()
                MapTool.LIBRARY -> {
                    if (mapUiState.toolPanel.contentMode == MapToolContentMode.MAIN) libraryHeaderContent()
                }

                MapTool.LAYER -> {
                    val baseLabel = stringResource(R.string.map_layer_base_source)
                    val comparisonLabel = stringResource(R.string.map_layer_comparison)
                    val base = mapUiState.source.asComparisonLayer(selectedOnlineSource)
                    val baseSourceLabel = comparisonLayerLabel(base)
                    val comparisonSourceLabel = mapUiState.comparison.layer?.let { comparisonLayerLabel(it) }
                    val views =
                        buildList {
                            add(
                                PhoneMapLegendView(
                                    label = baseLabel,
                                    sourceLabel =
                                        if (base is PhoneMapComparisonLayer.Offline) {
                                            effectiveBaseThemeConfig.summary(migrationTextResources::getString)
                                        } else {
                                            baseSourceLabel
                                        },
                                    themeId =
                                        effectiveBaseThemeConfig.themeId.takeIf {
                                            base is PhoneMapComparisonLayer.Offline
                                        },
                                ),
                            )
                            mapUiState.comparison.layer?.let { comparison ->
                                add(
                                    PhoneMapLegendView(
                                        label = comparisonLabel,
                                        sourceLabel =
                                            if (comparison is PhoneMapComparisonLayer.Offline) {
                                                comparisonThemeConfig.summary(migrationTextResources::getString)
                                            } else {
                                                comparisonSourceLabel.orEmpty()
                                            },
                                        themeId =
                                            comparisonThemeConfig.themeId.takeIf {
                                                comparison is PhoneMapComparisonLayer.Offline
                                            },
                                    ),
                                )
                            }
                        }
                    IconButton(onClick = { navigation.onMapLegend(views) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_map_legend),
                            contentDescription = stringResource(R.string.map_legend_title),
                        )
                    }
                }

                MapTool.GPX_TOOLS ->
                    IconButton(onClick = routeToolsActions.onOpenSettings) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.map_tool_action_settings_content_description),
                        )
                    }

                else -> Unit
            }
        },
        presentation =
            MapToolScaffoldState(
                panel = mapUiState.toolPanel,
                launcherExpanded = mapUiState.toolLauncherExpanded,
                fullScreenPage = settingsPage,
                toolbarVisible = mapToolbarVisible,
                layersActive =
                    terrainPreview != null ||
                        mapSettings.hasActiveMapLayer(
                            offlineBase = mapUiState.source is PhoneMapSource.Offline,
                            hasElevationData = hasElevationData,
                            comparisonActive = offlineComparisonActive || onlineComparisonActive,
                        ),
            ),
        actions =
            MapToolScaffoldActions(
                onToolSelected = { tool -> mapUiState = mapUiState.selectTool(tool) },
                onToggleLauncher = { mapUiState = mapUiState.toggleToolLauncher() },
                onAddPoi = onAddPoi,
                onOpenRecording = { mapUiState = mapUiState.selectTool(MapTool.REC) },
                onOpenGpxTools = onOpenRouteTools,
                onCycleSize = {
                    mapUiState = mapUiState.copy(toolPanel = mapUiState.toolPanel.cycleSize())
                    mapSettingsPreferences.saveToolPanelSizing(mapUiState.toolPanel)
                },
                onResize = { fraction ->
                    mapUiState = mapUiState.copy(toolPanel = mapUiState.toolPanel.resize(fraction))
                },
                onResizeFinished = { mapSettingsPreferences.saveToolPanelSizing(mapUiState.toolPanel) },
                onBack = onToolPanelBack,
                onClose = {
                    mapUiState = mapUiState.closeTool()
                    if (settingsPage) onOpenMenu()
                },
                onFeatureSettings = { mapUiState = mapUiState.showFeatureSettings() },
                onDragClose = { beforeDrag -> mapUiState = mapUiState.closeToolAfterDrag(beforeDrag) },
            ),
        mapContent = map@{
            // One place runs a swap of A and B, requested from the Layers panel or the blend bar.
            LaunchedEffect(mapUiState.comparison.swapRequested) {
                if (!mapUiState.comparison.swapRequested) return@LaunchedEffect
                mapUiState = mapUiState.copy(comparison = mapUiState.comparison.copy(swapRequested = false))
                val upper = mapUiState.comparison.layer
                if (upper != null) {
                    val request = mapUiState.nextComparisonSelectionRequest()
                    mapUiState = request
                    coroutineScope.launch {
                        val error =
                            if (upper is PhoneMapComparisonLayer.Offline) {
                                withContext(Dispatchers.IO) { offlineMapStore.validate(upper.map) }
                            } else {
                                null
                            }
                        val selectionIsCurrent =
                            mapUiState.comparison.validationRequestGeneration ==
                                request.comparison.validationRequestGeneration &&
                                mapUiState.comparison.layer == upper &&
                                mapUiState.source == request.source
                        if (selectionIsCurrent) {
                            if (error != null) {
                                offlineMapError = error
                            } else {
                                val oldBaseTheme = currentBaseThemeConfig()
                                val oldComparisonTheme = comparisonThemeConfig
                                val swapped = mapUiState.swapComparison(selectedOnlineSource)
                                when (upper) {
                                    is PhoneMapComparisonLayer.Online -> selectOnlineMap(upper.source)
                                    is PhoneMapComparisonLayer.Offline -> switchToOfflineMap(upper.map)
                                }
                                mapUiState = swapped
                                changeBaseTheme(oldComparisonTheme)
                                comparisonThemeConfig = offlineThemePreferences.saveComparison(oldBaseTheme)
                            }
                        }
                    }
                }
            }
            val preview = terrainPreview?.takeIf { isVisible }
            if (preview != null) {
                Box(Modifier.fillMaxSize()) {
                    // The surface restarts from the preview camera, so keep it current while the surface is hidden.
                    DisposableEffect(Unit) {
                        onDispose {
                            terrainPreview =
                                terrainPreview?.copy(camera = cameraState.camera, tiltDegrees = terrainTilt[0])
                        }
                    }
                    val worldWindLocation =
                        locationState.location
                            ?.takeIf { locationState.hasPermission }
                            ?.let { GeoPoint(it.latitude, it.longitude) }
                    phoneWorldWindSurface(
                        preview = preview,
                        onlineElevation = onlineElevationRepository,
                        tiltControl = terrainTiltControl,
                        live =
                            PhoneWorldWindLiveState(
                                tracks = gpxOverlayState.segments.takeIf { gpxOverlayState.isVisible }.orEmpty(),
                                trackColor = gpxOverlayState.settings.trackColorArgb,
                                location = worldWindLocation,
                                locationFresh = locationMarkerFresh,
                                mode = mapUiState.mapMode,
                                compassBearingDegrees = compassPresentation.mapBearingDegrees,
                                cameraCommand = mapUiState.cameraCommand,
                                mapSettings = mapSettings,
                                pois = pois.takeIf { mapUiState.contentVisibility.pois }.orEmpty(),
                                poiSettings = poiSettings,
                                selectedPoint = poiCreationPoint,
                            ),
                        callbacks =
                            PhoneWorldWindCallbacks(
                                onCameraChanged = { camera, tilt ->
                                    terrainCenter[0] = GeoPoint(camera.latitude, camera.longitude)
                                    terrainTilt[0] = tilt
                                    cameraState = PhoneMapCameraState(camera)
                                    liveMapPosition =
                                        PhoneMapLiveMetricsPosition(
                                            target = PhoneMapCoordinate(camera.latitude, camera.longitude),
                                            userScreenPoint = null,
                                            origin =
                                                worldWindLocation?.let {
                                                    PhoneMapCoordinate(
                                                        it.latitude,
                                                        it.longitude,
                                                    )
                                                },
                                        )
                                },
                                onUserPan = {
                                    discoveryViewModel.controller.onUserMapPan()
                                    mapUiState =
                                        mapUiState.copy(
                                            mapMode = mapUiState.mapMode.detachFromLocation(mapCamera.bearingDegrees),
                                        )
                                },
                                onUserRotation = { bearing ->
                                    mapUiState =
                                        mapUiState.copy(mapMode = mapUiState.mapMode.detachAfterManualRotation(bearing))
                                },
                                onCommandHandled = { commandId -> mapUiState = mapUiState.consumeCommand(commandId) },
                                // Only choosing a POI location uses taps in 3D; other map tools are 2D only.
                                onTerrainTap = { point -> if (poiCreationActive) onSelectPoiPoint(point) },
                            ),
                    )
                    // 3D has no flat viewport, so POIs load around its centre once the camera settles.
                    LaunchedEffect(cameraState.camera, mapUiState.contentVisibility.pois) {
                        if (mapUiState.contentVisibility.pois) {
                            delay(PHONE_WORLDWIND_POI_VIEWPORT_DELAY_MS)
                            onPoiViewportChanged(phoneWorldWindPoiViewport(cameraState.camera))
                        }
                    }
                    mapControls(
                        onOpenMenu = onOpenMenu,
                        onZoomIn = { mapUiState = mapUiState.requestZoom(1) },
                        onZoomOut = { mapUiState = mapUiState.requestZoom(-1) },
                        camera = mapCamera,
                        compassHeadingDegrees =
                            compassState.headingDegrees.takeIf {
                                compassState.isRenderable &&
                                    !mapUiState.mapMode.isOffline
                            },
                        mapMode = mapUiState.mapMode,
                        mapSettings = mapSettings,
                        onCycleMapMode = onMapModePressed,
                        onToggleAutoRecenter = onToggleAutoRecenter,
                        northIndicatorVisible =
                            mapSettings.northIndicatorMode.isVisibleFor(
                                mapUiState.mapMode,
                                compassState.isRenderable,
                            ),
                        showModeControl = true,
                        toolbarVisible = mapToolbarVisible,
                        onModeButtonBounds = mapTapGuard::updateGuardedBounds,
                        tiltControl = terrainTiltControl,
                        gpsRingState = gpsRingState,
                    )
                    // The credit sits against the top edge, above the menu, search and compass row.
                    phoneMapAttribution(
                        mapProviderAttributions,
                        modifier =
                            Modifier
                                .align(Alignment.TopCenter)
                                .statusBarsPadding()
                                .padding(start = 8.dp, end = 8.dp, top = 2.dp),
                    )
                    Column(
                        modifier =
                            Modifier
                                .align(Alignment.TopStart)
                                .statusBarsPadding()
                                .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        phoneMapSearchControl(
                            presentation =
                                PhoneMapSearchControlState(
                                    search = searchState,
                                    expanded = searchOpen,
                                    camera = mapCamera,
                                    isMetric = generalSettings.isMetric,
                                ),
                            actions = mapSearchActions,
                            modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 56.dp),
                        )
                        if (isVisible &&
                            searchOpen
                        ) {
                            PhoneMapSearchPanel(
                                state = searchState,
                                actions = mapSearchActions,
                                center = PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude),
                                isMetric = generalSettings.isMetric,
                            )
                        }
                    }
                    PhoneOfflineBundleBackgroundButton(
                        download = bundleUiState.download,
                        visible = !searchOpen,
                    ) { showOfflineBundleDownload = true }
                    PhoneGpxOpenPreviewCard(
                        visible = !searchOpen && searchSelection == null,
                        isMetric = generalSettings.isMetric,
                    )
                    searchSelection?.takeUnless { searchOpen }?.let { result ->
                        PhoneMapPlaceCard(
                            title = result.label,
                            onDismiss = { searchSelection = null },
                            eyebrow = stringResource(R.string.map_popup_search_result),
                            subtitle = result.detail.takeIf(String::isNotBlank),
                            actions =
                                phoneMapPlaceShortcuts(
                                    onNavigate = { navigateToOfflineFeature(result.navigationTarget()) },
                                    onSave = {
                                        poiNameInput = result.label
                                        onSelectPoiPoint(result.point)
                                        searchSelection = null
                                    },
                                ),
                        )
                    }
                    phoneMapLiveMetrics(
                        location = mapLocation,
                        elevationMeters = liveMapElevation,
                        position = liveMapPosition,
                        mapMode = mapUiState.mapMode,
                        mapSettings = mapSettings,
                        isMetric = generalSettings.isMetric,
                    )
                    mapLocationMessage?.let { messageResource ->
                        PhoneMapNotice(
                            message = stringResource(messageResource),
                            onDismiss = { mapLocationMessage = null },
                        )
                    }
                    phoneMapPointerOverlay(
                        showPointer = false,
                        poiCreationActive = poiCreationActive,
                        pointerCoordinate = mapPointerCoordinate,
                        onSelectPoiAtPointer = onSelectPoiPoint,
                        onCancelPoi = { poiCreationActive = false },
                    )
                    if (poiCreationDialogVisible) poiCreationSheet()
                }
                return@map
            }
            val displayLocationState = locationState.copy(location = visualLocation.value)
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .onSizeChanged { hikeMapViewport = it }
                        .observePhoneMapTouchDowns(mapTapGuard),
            ) {
                if (phoneMapHiddenDuringStorageMove(storageMoveActive, mapUiState.source) || waitingForOfflineMaps) {
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    when (val source = mapUiState.source) {
                        PhoneMapSource.Online -> {
                            mapViewLifecycle(
                                mapView = mapRuntime.mapView,
                                onMapViewDestroyed = { destroyedMapView ->
                                    mapRuntime = mapRuntime.invalidate(destroyedMapView)
                                },
                            )
                            synchronizeOnlineMapPresentation(
                                runtime = activeMapRuntime,
                                locationState = displayLocationState,
                                mapMode = mapUiState.mapMode,
                                mapSettings = mapSettings,
                                tiltDegrees = onlineMapTiltDegrees,
                                userGestureActive = onlineGestureState.isActive,
                                compassSource = compassSensorSource,
                                compassPresentation = compassPresentation,
                                locationMarkerFresh = locationMarkerFresh,
                                compassConeTrustworthy = compassConeTrustworthy,
                                showLocationMarker = handover.baseOverlays,
                                ownsLocationFollow = !comparisonOwnsFollowAndCommands,
                                onCameraInput = onBaseCameraInput,
                            )
                            synchronizeGpxOverlay(
                                runtime = activeMapRuntime,
                                overlayState =
                                    if (!handover.baseOverlays) {
                                        gpxOverlayState.copy(
                                            segments =
                                                phoneMapComparisonBaseGpxSegments(
                                                    segments = gpxOverlayState.segments,
                                                    comparisonOwnsSemanticOverlays = true,
                                                ),
                                            isVisible = false,
                                        )
                                    } else {
                                        gpxOverlayState
                                    },
                                hasFittedGpxOverlay = hasFittedGpxOverlay,
                                fitRequest =
                                    GpxFitRequest(
                                        segments = savedGpxFitSegments,
                                        isRequested = savedGpxFitSegments.isNotEmpty(),
                                        isOwner = true,
                                    ),
                                callbacks =
                                    GpxFitCallbacks(
                                        onFitted = { hasFittedGpxOverlay = true },
                                        onCameraInput = onBaseCameraInput,
                                    ),
                            )
                            synchronizeRouteAnalysisOverlay(
                                runtime = activeMapRuntime,
                                analysis = routeAnalysis.takeIf { handover.baseOverlays },
                            )
                            synchronizePoiOverlay(
                                runtime = activeMapRuntime,
                                pois = pois,
                                isVisible =
                                    mapUiState.contentVisibility.pois && handover.baseOverlays,
                                settings = poiSettings,
                            )
                            synchronizePointSelectionOverlay(
                                runtime = activeMapRuntime,
                                markers =
                                    pointSelectionMarkers
                                        .takeIf { handover.baseOverlays }
                                        .orEmpty(),
                            )
                            synchronizeDistanceMeasurementOverlay(
                                runtime = activeMapRuntime,
                                measurement =
                                    distanceMeasurement.takeIf { handover.baseOverlays },
                            )
                            if (!comparisonOwnsSemanticOverlays) {
                                // POI files are part of the move, so loaded POIs stay but none are queried.
                                observePoiViewport(
                                    runtime = activeMapRuntime,
                                    isVisible = mapUiState.contentVisibility.pois && !storageMoveActive,
                                    onViewportChanged = onPoiViewportChanged,
                                )
                                observePoiSelection(
                                    runtime = activeMapRuntime,
                                    pois = pois,
                                    isVisible = mapUiState.contentVisibility.pois && !storageMoveActive,
                                    onPoiSelected = onHikeAwarePoiSelected,
                                )
                            }
                            observeOnlineCamera(
                                runtime = activeMapRuntime,
                                onCameraChanged = onBaseCameraChanged,
                                onUserCameraInput = onBaseCameraInput,
                                userInputEnabled = !comparisonOwnsUserCamera,
                            )
                            observeOnlineLiveMapPosition(
                                runtime = activeMapRuntime,
                                enabled =
                                    !comparisonOwnsSemanticOverlays &&
                                        (
                                            mapSettings.livePointerEnabled ||
                                                routePointSelectionPhase != null ||
                                                poiCreationActive
                                        ),
                                location = mapLocation,
                                markerAnchor = mapSettings.markerAnchor,
                                onPositionChanged = { liveMapPosition = it },
                            )
                            observeOnlineUserPan(
                                runtime = activeMapRuntime,
                                enabled = !comparisonOwnsUserCamera,
                                shouldSuppressPan = {
                                    onlineGestureState.shouldSuppressPan(mapUiState.mapMode.follow)
                                },
                                onGestureActiveChanged = { active ->
                                    onlineGestureState =
                                        onlineGestureState.withActive(PhoneOnlineGestureType.PAN, active)
                                },
                                onUserPan = { bearing ->
                                    discoveryViewModel.controller.onUserMapPan()
                                    mapUiState =
                                        mapUiState.copy(
                                            mapMode = mapUiState.mapMode.detachFromLocation(bearing),
                                        )
                                },
                            )
                            observeOnlineUserRotation(
                                runtime = activeMapRuntime,
                                enabled = !comparisonOwnsUserCamera,
                                onGestureActiveChanged = { active ->
                                    onlineGestureState =
                                        onlineGestureState.withActive(PhoneOnlineGestureType.ROTATE, active)
                                },
                                onUserRotation = { bearing ->
                                    mapUiState =
                                        mapUiState.copy(
                                            mapMode = mapUiState.mapMode.withManualBearing(bearing),
                                        )
                                },
                            )
                            observeOnlineUserScale(
                                runtime = activeMapRuntime,
                                enabled = !comparisonOwnsUserCamera,
                                onGestureActiveChanged = { active ->
                                    onlineGestureState =
                                        onlineGestureState.withActive(PhoneOnlineGestureType.SCALE, active)
                                },
                            )
                            synchronizeOnlineMapControls(
                                runtime = activeMapRuntime,
                                command = mapUiState.cameraCommand,
                                mapSettings = mapSettings,
                                onCameraCommandHandled = { commandId ->
                                    mapUiState = mapUiState.consumeCommand(commandId)
                                },
                                onCameraInput = onBaseCameraInput,
                            )
                            driveOnlineZoomHold(activeMapRuntime, zoomHold, onBaseCameraInput)
                            synchronizeComparisonOnlineCamera(
                                runtime = activeMapRuntime,
                                camera = cameraState.cameraForSynchronization(PhoneMapCameraRenderer.BASE),
                            )
                            mapSurface(
                                mapMode = mapUiState.mapMode,
                                initialCamera = mapCamera,
                                onlineSource = selectedOnlineSource,
                                onlineProvider = selectedOnlineProvider,
                                surfaceMode = PhoneMapLibreSurfaceMode.PRIMARY,
                                isVisible = isVisible,
                                onMapTap = onMapTap,
                                onMapLongPress = onMapLongPress,
                                onTwoFingerTap = onDistanceMeasurementGesture,
                                onMeasurementPointMoved = onDistanceMeasurementPointMoved,
                                onMeasurementDragChanged = onMeasurementDragChanged,
                                isMeasurementEnabled = {
                                    mapSettings.distanceMeasurementEnabled && !comparisonOwnsSemanticOverlays
                                },
                                distanceMeasurement =
                                    distanceMeasurement.takeUnless { comparisonOwnsSemanticOverlays },
                                onMapViewCreated = { createdMapView ->
                                    mapRuntime = mapRuntime.beginMapView(createdMapView, selectedOnlineProvider.id)
                                    mapRuntime.generation.renderer
                                },
                                currentGeneration = { mapRuntime.generation.renderer },
                                onStyleReplacementRequested = { renderer, _, provider ->
                                    val nextRuntime = mapRuntime.beginStyleReplacement(renderer.mapView, provider.id)
                                    if (nextRuntime.generation.renderer == renderer.generation) {
                                        null
                                    } else {
                                        mapRuntime = nextRuntime
                                        nextRuntime.generation.renderer
                                    }
                                },
                                isRendererCurrent = { renderer ->
                                    renderer.isCurrentIn(mapRuntime, activeOnlineBase, PhoneMapLibreRendererRole.BASE)
                                },
                                onMapReady = { callbackMapView, callbackMap ->
                                    mapRuntime =
                                        mapRuntime.acceptMapReady(
                                            callbackMapView = callbackMapView,
                                            callbackMap = callbackMap,
                                        )
                                },
                                onStyleReady = { callbackGeneration, callbackMapView, callbackMap ->
                                    mapRuntime =
                                        mapRuntime.acceptStyleReady(
                                            callbackGeneration = callbackGeneration,
                                            callbackMapView = callbackMapView,
                                            callbackMap = callbackMap,
                                        )
                                },
                                onRendererFailure = { failure ->
                                    val renderer = failure.renderer
                                    val nextErrors =
                                        mapLibreRenderErrors.recordFailureIfCurrent(
                                            error =
                                                PhoneMapLibreRenderError(
                                                    providerId = renderer.providerId,
                                                    source = renderer.source,
                                                    role = PhoneMapLibreRendererRole.BASE,
                                                    generation = renderer.generation,
                                                    category = failure.category,
                                                ),
                                            rendererIsCurrent =
                                                mapRuntime.acceptsRendererCallback(
                                                    renderer.generation,
                                                    renderer.mapView,
                                                ),
                                            activeSource = activeOnlineBase,
                                        )
                                    if (nextErrors != null) {
                                        mapLibreRenderErrors = nextErrors
                                    }
                                },
                                onRendererRecovered = { renderer, recoveryCategory ->
                                    mapLibreRenderErrors
                                        .clearAfterRecoveryIfCurrent(
                                            source =
                                                PhoneMapLibreRenderErrorSource(
                                                    renderer.source,
                                                    renderer.providerId,
                                                ),
                                            role = PhoneMapLibreRendererRole.BASE,
                                            rendererIsCurrent =
                                                mapRuntime.acceptsRendererCallback(
                                                    renderer.generation,
                                                    renderer.mapView,
                                                ),
                                            activeSource = activeOnlineBase,
                                            recoveryCategory = recoveryCategory,
                                        )?.let { nextErrors -> mapLibreRenderErrors = nextErrors }
                                },
                            )
                            onlineComparison?.let {
                                mapViewLifecycle(
                                    mapView = comparisonMapRuntime.mapView,
                                    onMapViewDestroyed = { destroyedMapView ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.invalidate(destroyedMapView)
                                    },
                                )
                                synchronizeComparisonOnlineCamera(
                                    runtime = activeComparisonMapRuntime,
                                    camera = cameraState.cameraForSynchronization(PhoneMapCameraRenderer.COMPARISON),
                                )
                                synchronizeOnlineMapPresentation(
                                    runtime = activeComparisonMapRuntime,
                                    locationState = displayLocationState,
                                    mapMode = mapUiState.mapMode,
                                    mapSettings =
                                        mapSettings.copy(
                                            northIndicatorMode = PhoneMapNorthIndicatorMode.NEVER,
                                        ),
                                    tiltDegrees = onlineMapTiltDegrees,
                                    userGestureActive = onlineGestureState.isActive,
                                    compassSource = compassSensorSource,
                                    compassPresentation = compassPresentation,
                                    locationMarkerFresh = locationMarkerFresh,
                                    compassConeTrustworthy = compassConeTrustworthy,
                                    showLocationMarker = handover.comparisonOverlays,
                                    terrainOpacity = if (onlineComparisonActive) comparisonOverlayAlpha else 0f,
                                    ownsLocationFollow = comparisonOwnsFollowAndCommands,
                                    rendererRole = PhoneMapCameraRenderer.COMPARISON,
                                    onCameraInput = onComparisonCameraInput,
                                )
                                synchronizeGpxOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    overlayState =
                                        gpxOverlayState.copy(
                                            isVisible = gpxOverlayState.isVisible && handover.comparisonOverlays,
                                        ),
                                    hasFittedGpxOverlay = hasFittedGpxOverlay,
                                    fitRequest =
                                        GpxFitRequest(
                                            segments = savedGpxFitSegments,
                                            isRequested = savedGpxFitSegments.isNotEmpty() && onlineComparisonActive,
                                            isOwner = comparisonOwnsInitialGpxFit,
                                        ),
                                    callbacks =
                                        GpxFitCallbacks(
                                            onFitted = { hasFittedGpxOverlay = true },
                                            onCameraInput = onComparisonCameraInput,
                                        ),
                                )
                                synchronizeOnlineRasterOpacity(
                                    runtime = activeComparisonMapRuntime,
                                    opacity = if (onlineComparisonActive) comparisonOverlayAlpha else 0f,
                                )
                                synchronizeRouteAnalysisOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    analysis = routeAnalysis.takeIf { handover.comparisonOverlays },
                                )
                                synchronizePoiOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    pois = pois,
                                    isVisible = mapUiState.contentVisibility.pois && handover.comparisonOverlays,
                                    settings = poiSettings,
                                )
                                synchronizePointSelectionOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    markers = pointSelectionMarkers.takeIf { handover.comparisonOverlays }.orEmpty(),
                                )
                                synchronizeDistanceMeasurementOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    measurement = distanceMeasurement.takeIf { handover.comparisonOverlays },
                                )
                                if (onlineComparisonActive) {
                                    observeOnlineCamera(
                                        runtime = activeComparisonMapRuntime,
                                        onCameraChanged = onComparisonCameraChanged,
                                        onUserCameraInput = onComparisonCameraInput,
                                    )
                                    observeOnlineLiveMapPosition(
                                        runtime = activeComparisonMapRuntime,
                                        enabled =
                                            mapSettings.livePointerEnabled ||
                                                routePointSelectionPhase != null ||
                                                poiCreationActive,
                                        location = mapLocation,
                                        markerAnchor = mapSettings.markerAnchor,
                                        onPositionChanged = { liveMapPosition = it },
                                    )
                                    observePoiViewport(
                                        runtime = activeComparisonMapRuntime,
                                        isVisible = mapUiState.contentVisibility.pois && !storageMoveActive,
                                        onViewportChanged = onPoiViewportChanged,
                                    )
                                    observePoiSelection(
                                        runtime = activeComparisonMapRuntime,
                                        pois = pois,
                                        isVisible = mapUiState.contentVisibility.pois && !storageMoveActive,
                                        onPoiSelected = onHikeAwarePoiSelected,
                                    )
                                    observeOnlineUserPan(
                                        runtime = activeComparisonMapRuntime,
                                        shouldSuppressPan = {
                                            onlineGestureState.shouldSuppressPan(mapUiState.mapMode.follow)
                                        },
                                        onGestureActiveChanged = { active ->
                                            onlineGestureState =
                                                onlineGestureState.withActive(PhoneOnlineGestureType.PAN, active)
                                        },
                                        onUserPan = { bearing ->
                                            discoveryViewModel.controller.onUserMapPan()
                                            mapUiState =
                                                mapUiState.copy(
                                                    mapMode = mapUiState.mapMode.detachFromLocation(bearing),
                                                )
                                        },
                                    )
                                    observeOnlineUserRotation(
                                        runtime = activeComparisonMapRuntime,
                                        onGestureActiveChanged = { active ->
                                            onlineGestureState =
                                                onlineGestureState.withActive(PhoneOnlineGestureType.ROTATE, active)
                                        },
                                        onUserRotation = { bearing ->
                                            mapUiState =
                                                mapUiState.copy(
                                                    mapMode =
                                                        mapUiState.mapMode.withManualBearing(bearing),
                                                )
                                        },
                                    )
                                    observeOnlineUserScale(
                                        runtime = activeComparisonMapRuntime,
                                        onGestureActiveChanged = { active ->
                                            onlineGestureState =
                                                onlineGestureState.withActive(PhoneOnlineGestureType.SCALE, active)
                                        },
                                    )
                                }
                                mapSurface(
                                    mapMode = mapUiState.mapMode,
                                    initialCamera = mapCamera,
                                    onlineSource = onlineComparison.source,
                                    surfaceMode = PhoneMapLibreSurfaceMode.COMPARISON,
                                    additionalAttribution = selectedOnlineProvider.attribution,
                                    isInteractive = onlineComparisonActive,
                                    onlineProvider = onlineComparisonRendererProvider,
                                    onMapTap = onMapTap,
                                    onMapLongPress = onMapLongPress,
                                    onTwoFingerTap = onDistanceMeasurementGesture,
                                    onMeasurementPointMoved = onDistanceMeasurementPointMoved,
                                    onMeasurementDragChanged = onMeasurementDragChanged,
                                    isMeasurementEnabled = {
                                        mapSettings.distanceMeasurementEnabled && onlineComparisonActive
                                    },
                                    distanceMeasurement = distanceMeasurement,
                                    onMapViewCreated = { createdMapView ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.beginMapView(
                                                createdMapView,
                                                onlineComparisonRendererProvider.id,
                                            )
                                        comparisonMapRuntime.generation.renderer
                                    },
                                    currentGeneration = { comparisonMapRuntime.generation.renderer },
                                    onStyleReplacementRequested = { renderer, _, provider ->
                                        val nextRuntime =
                                            comparisonMapRuntime.beginStyleReplacement(renderer.mapView, provider.id)
                                        if (nextRuntime.generation.renderer == renderer.generation) {
                                            null
                                        } else {
                                            comparisonMapRuntime = nextRuntime
                                            nextRuntime.generation.renderer
                                        }
                                    },
                                    isRendererCurrent = { renderer ->
                                        renderer.isCurrentIn(
                                            comparisonMapRuntime,
                                            activeOnlineComparison,
                                            PhoneMapLibreRendererRole.COMPARISON,
                                        )
                                    },
                                    onMapReady = { callbackMapView, callbackMap ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.acceptMapReady(
                                                callbackMapView = callbackMapView,
                                                callbackMap = callbackMap,
                                            )
                                    },
                                    onStyleReady = { callbackGeneration, callbackMapView, callbackMap ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.acceptStyleReady(
                                                callbackGeneration = callbackGeneration,
                                                callbackMapView = callbackMapView,
                                                callbackMap = callbackMap,
                                            )
                                    },
                                    onRendererFailure = { failure ->
                                        val renderer = failure.renderer
                                        val nextErrors =
                                            mapLibreRenderErrors.recordFailureIfCurrent(
                                                error =
                                                    PhoneMapLibreRenderError(
                                                        providerId = renderer.providerId,
                                                        source = renderer.source,
                                                        role = PhoneMapLibreRendererRole.COMPARISON,
                                                        generation = renderer.generation,
                                                        category = failure.category,
                                                    ),
                                                rendererIsCurrent =
                                                    comparisonMapRuntime.acceptsRendererCallback(
                                                        renderer.generation,
                                                        renderer.mapView,
                                                    ),
                                                activeSource = activeOnlineComparison,
                                            )
                                        if (nextErrors != null) {
                                            mapLibreRenderErrors = nextErrors
                                        }
                                    },
                                    onRendererRecovered = { renderer, recoveryCategory ->
                                        mapLibreRenderErrors
                                            .clearAfterRecoveryIfCurrent(
                                                source =
                                                    PhoneMapLibreRenderErrorSource(
                                                        renderer.source,
                                                        renderer.providerId,
                                                    ),
                                                role = PhoneMapLibreRendererRole.COMPARISON,
                                                rendererIsCurrent =
                                                    comparisonMapRuntime.acceptsRendererCallback(
                                                        renderer.generation,
                                                        renderer.mapView,
                                                    ),
                                                activeSource = activeOnlineComparison,
                                                recoveryCategory = recoveryCategory,
                                            )?.let { nextErrors -> mapLibreRenderErrors = nextErrors }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    isVisible = isVisible && handover.comparisonVisible,
                                )
                            }
                        }

                        is PhoneMapSource.Offline -> {
                            offlineMapSurface(
                                isVisible = isVisible && handover.baseVisible,
                                state =
                                    PhoneOfflineMapSurfaceState(
                                        map = source.map,
                                        gestureMapMode = mapUiState.mapMode,
                                        themeConfig = effectiveBaseThemeConfig,
                                        isInteractive = !comparisonOwnsUserCamera,
                                        initialCamera = mapCamera,
                                        measurementEnabled =
                                            mapSettings.distanceMeasurementEnabled && !comparisonOwnsSemanticOverlays,
                                        mapSettings = mapSettings,
                                        terrainDataVersion = terrainDataVersion,
                                        hasTerrainData = hasElevationData,
                                        cameraOverride =
                                            cameraState.cameraForSynchronization(PhoneMapCameraRenderer.BASE),
                                        gpxOverlays =
                                            if (handover.baseOverlays) gpxOverlayState.overlays else emptyList(),
                                        gpxSettings = gpxOverlayState.settings,
                                        routeAnalysis = routeAnalysis.takeIf { handover.baseOverlays },
                                        pointSelectionMarkers =
                                            pointSelectionMarkers
                                                .takeIf { handover.baseOverlays }
                                                .orEmpty(),
                                        distanceMeasurement =
                                            distanceMeasurement.takeIf { handover.baseOverlays },
                                        pois =
                                            if (handover.baseOverlays) {
                                                pois.takeIf { mapUiState.contentVisibility.pois }.orEmpty()
                                            } else {
                                                emptyList()
                                            },
                                        poiSettings = poiSettings,
                                        mapMode =
                                            if (comparisonOwnsFollowAndCommands) {
                                                PhoneMapMode(
                                                    follow = PhoneMapFollowMode.FREE,
                                                    manualBearingDegrees = mapCamera.bearingDegrees,
                                                )
                                            } else {
                                                mapUiState.mapMode
                                            },
                                        compassPresentation =
                                            if (comparisonOwnsFollowAndCommands) {
                                                phoneMapCompassPresentation(
                                                    mapMode =
                                                        PhoneMapMode(
                                                            follow = PhoneMapFollowMode.FREE,
                                                            manualBearingDegrees = mapCamera.bearingDegrees,
                                                        ),
                                                    headingDegrees =
                                                        compassState.headingDegrees.takeIf {
                                                            handover.baseOverlays && compassState.isRenderable
                                                        },
                                                )
                                            } else {
                                                compassPresentation
                                            },
                                        location =
                                            displayLocationState.location.takeIf {
                                                locationState.hasPermission && handover.baseOverlays
                                            },
                                        locationMarkerFresh =
                                            locationMarkerFresh &&
                                                locationState.hasPermission &&
                                                handover.baseOverlays,
                                        compassConeTrustworthy =
                                            compassConeTrustworthy &&
                                                locationState.hasPermission &&
                                                handover.baseOverlays,
                                        hasLocationPermission =
                                            locationState.hasPermission && handover.baseOverlays,
                                        cameraCommand =
                                            mapUiState.cameraCommand.takeUnless { comparisonOwnsFollowAndCommands },
                                    ),
                                zoomHold = zoomHold.takeUnless { comparisonOwnsFollowAndCommands },
                                callbacks =
                                    PhoneOfflineMapsforgeCallbacks(
                                        onCameraChanged = { camera ->
                                            if (!comparisonOwnsFollowAndCommands) onBaseCameraChanged(camera)
                                        },
                                        onUserCameraInput = {
                                            if (!comparisonOwnsFollowAndCommands) onBaseCameraInput()
                                        },
                                        onLiveMapPositionChanged = { position ->
                                            if (!comparisonOwnsFollowAndCommands) liveMapPosition = position
                                        },
                                        onViewportChanged = { viewport ->
                                            if (!comparisonOwnsFollowAndCommands) onPoiViewportChanged(viewport)
                                        },
                                        onPoiSelected = { poi ->
                                            if (!comparisonOwnsFollowAndCommands) onHikeAwarePoiSelected(poi)
                                        },
                                        onMapTap = { point -> if (!comparisonOwnsFollowAndCommands) onMapTap(point) },
                                        onMapFeatureTap = { query ->
                                            if (!comparisonOwnsFollowAndCommands) onMapFeatureTap(query)
                                        },
                                        onMapLongPress = { point ->
                                            if (!comparisonOwnsFollowAndCommands) onMapLongPress(point)
                                        },
                                        onUserPan = { bearing ->
                                            if (!comparisonOwnsFollowAndCommands) {
                                                discoveryViewModel.controller.onUserMapPan()
                                                mapUiState =
                                                    mapUiState.copy(
                                                        mapMode = mapUiState.mapMode.detachFromLocation(bearing),
                                                    )
                                            }
                                        },
                                        onUserRotation = { bearing ->
                                            if (!comparisonOwnsFollowAndCommands) {
                                                mapUiState =
                                                    mapUiState.copy(
                                                        mapMode =
                                                            mapUiState.mapMode.withManualBearing(bearing),
                                                    )
                                            }
                                        },
                                        onCameraCommandHandled = { commandId ->
                                            if (!comparisonOwnsFollowAndCommands) {
                                                mapUiState = mapUiState.consumeCommand(commandId)
                                            }
                                        },
                                        onTwoFingerTap = { first, second ->
                                            if (
                                                !comparisonOwnsSemanticOverlays &&
                                                mapSettings.distanceMeasurementEnabled
                                            ) {
                                                distanceMeasurement = PhoneMapDistanceMeasurement(first, second)
                                            }
                                        },
                                        onMeasurementPointMoved = { index, point ->
                                            if (!comparisonOwnsSemanticOverlays) {
                                                onDistanceMeasurementPointMoved(index, point)
                                            }
                                        },
                                        onMeasurementDragChanged = { index ->
                                            if (index == null || !comparisonOwnsSemanticOverlays) {
                                                onMeasurementDragChanged(index)
                                            }
                                        },
                                        onMapError = { error ->
                                            switchToOnlineMap()
                                            offlineMapError = error
                                        },
                                        onLocationFollowUnavailable = {
                                            mapUiState =
                                                mapUiState.copy(
                                                    mapMode = mapUiState.mapMode.detachFromLocation(),
                                                )
                                            mapLocationMessage = R.string.map_location_outside_offline_map
                                        },
                                    ),
                            )
                            onlineComparison?.let {
                                mapViewLifecycle(
                                    mapView = comparisonMapRuntime.mapView,
                                    onMapViewDestroyed = { destroyedMapView ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.invalidate(destroyedMapView)
                                    },
                                )
                                synchronizeComparisonOnlineCamera(
                                    runtime = activeComparisonMapRuntime,
                                    camera = cameraState.cameraForSynchronization(PhoneMapCameraRenderer.COMPARISON),
                                )
                                synchronizeOnlineMapPresentation(
                                    runtime = activeComparisonMapRuntime,
                                    locationState = displayLocationState,
                                    mapMode = mapUiState.mapMode,
                                    mapSettings =
                                        mapSettings.copy(
                                            northIndicatorMode = PhoneMapNorthIndicatorMode.NEVER,
                                        ),
                                    tiltDegrees = onlineMapTiltDegrees,
                                    userGestureActive = onlineGestureState.isActive,
                                    compassSource = compassSensorSource,
                                    compassPresentation = compassPresentation,
                                    locationMarkerFresh = locationMarkerFresh,
                                    compassConeTrustworthy = compassConeTrustworthy,
                                    showLocationMarker = handover.comparisonOverlays,
                                    terrainOpacity = if (onlineComparisonActive) comparisonOverlayAlpha else 0f,
                                    ownsLocationFollow = comparisonOwnsFollowAndCommands,
                                    rendererRole = PhoneMapCameraRenderer.COMPARISON,
                                    onCameraInput = onComparisonCameraInput,
                                )
                                synchronizeGpxOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    overlayState =
                                        gpxOverlayState.copy(
                                            isVisible = gpxOverlayState.isVisible && handover.comparisonOverlays,
                                        ),
                                    hasFittedGpxOverlay = hasFittedGpxOverlay,
                                    fitRequest =
                                        GpxFitRequest(
                                            segments = savedGpxFitSegments,
                                            isRequested = savedGpxFitSegments.isNotEmpty() && onlineComparisonActive,
                                            isOwner = comparisonOwnsInitialGpxFit,
                                        ),
                                    callbacks =
                                        GpxFitCallbacks(
                                            onFitted = { hasFittedGpxOverlay = true },
                                            onCameraInput = onComparisonCameraInput,
                                        ),
                                )
                                synchronizeOnlineRasterOpacity(
                                    runtime = activeComparisonMapRuntime,
                                    opacity = if (onlineComparisonActive) comparisonOverlayAlpha else 0f,
                                )
                                synchronizeRouteAnalysisOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    analysis = routeAnalysis.takeIf { handover.comparisonOverlays },
                                )
                                synchronizePoiOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    pois = pois,
                                    isVisible = mapUiState.contentVisibility.pois && handover.comparisonOverlays,
                                    settings = poiSettings,
                                )
                                synchronizePointSelectionOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    markers = pointSelectionMarkers.takeIf { handover.comparisonOverlays }.orEmpty(),
                                )
                                synchronizeDistanceMeasurementOverlay(
                                    runtime = activeComparisonMapRuntime,
                                    measurement = distanceMeasurement.takeIf { handover.comparisonOverlays },
                                )
                                if (onlineComparisonActive) {
                                    observePoiViewport(
                                        runtime = activeComparisonMapRuntime,
                                        isVisible = mapUiState.contentVisibility.pois && !storageMoveActive,
                                        onViewportChanged = onPoiViewportChanged,
                                    )
                                    observePoiSelection(
                                        runtime = activeComparisonMapRuntime,
                                        pois = pois,
                                        isVisible = mapUiState.contentVisibility.pois && !storageMoveActive,
                                        onPoiSelected = onHikeAwarePoiSelected,
                                    )
                                    observeOnlineCamera(
                                        runtime = activeComparisonMapRuntime,
                                        onCameraChanged = onComparisonCameraChanged,
                                        onUserCameraInput = onComparisonCameraInput,
                                    )
                                    observeOnlineLiveMapPosition(
                                        runtime = activeComparisonMapRuntime,
                                        enabled =
                                            mapSettings.livePointerEnabled ||
                                                routePointSelectionPhase != null ||
                                                poiCreationActive,
                                        location = mapLocation,
                                        markerAnchor = mapSettings.markerAnchor,
                                        onPositionChanged = { liveMapPosition = it },
                                    )
                                    observeOnlineUserPan(
                                        runtime = activeComparisonMapRuntime,
                                        shouldSuppressPan = {
                                            onlineGestureState.shouldSuppressPan(mapUiState.mapMode.follow)
                                        },
                                        onGestureActiveChanged = { active ->
                                            onlineGestureState =
                                                onlineGestureState.withActive(PhoneOnlineGestureType.PAN, active)
                                        },
                                        onUserPan = { bearing ->
                                            discoveryViewModel.controller.onUserMapPan()
                                            mapUiState =
                                                mapUiState.copy(
                                                    mapMode = mapUiState.mapMode.detachFromLocation(bearing),
                                                )
                                        },
                                    )
                                    observeOnlineUserRotation(
                                        runtime = activeComparisonMapRuntime,
                                        onGestureActiveChanged = { active ->
                                            onlineGestureState =
                                                onlineGestureState.withActive(PhoneOnlineGestureType.ROTATE, active)
                                        },
                                        onUserRotation = { bearing ->
                                            mapUiState =
                                                mapUiState.copy(
                                                    mapMode =
                                                        mapUiState.mapMode.withManualBearing(bearing),
                                                )
                                        },
                                    )
                                    observeOnlineUserScale(
                                        runtime = activeComparisonMapRuntime,
                                        onGestureActiveChanged = { active ->
                                            onlineGestureState =
                                                onlineGestureState.withActive(PhoneOnlineGestureType.SCALE, active)
                                        },
                                    )
                                    synchronizeOnlineMapControls(
                                        runtime = activeComparisonMapRuntime,
                                        command = mapUiState.cameraCommand,
                                        mapSettings = mapSettings,
                                        onCameraCommandHandled = { commandId ->
                                            mapUiState = mapUiState.consumeCommand(commandId)
                                        },
                                        onCameraInput = onComparisonCameraInput,
                                    )
                                    driveOnlineZoomHold(activeComparisonMapRuntime, zoomHold, onComparisonCameraInput)
                                }
                                mapSurface(
                                    mapMode = mapUiState.mapMode,
                                    initialCamera = mapCamera,
                                    onlineSource = onlineComparison.source,
                                    surfaceMode = PhoneMapLibreSurfaceMode.COMPARISON,
                                    isInteractive = onlineComparisonActive,
                                    onlineProvider = onlineComparisonRendererProvider,
                                    onMapTap = onMapTap,
                                    onMapLongPress = onMapLongPress,
                                    onTwoFingerTap = onDistanceMeasurementGesture,
                                    onMeasurementPointMoved = onDistanceMeasurementPointMoved,
                                    onMeasurementDragChanged = onMeasurementDragChanged,
                                    isMeasurementEnabled = {
                                        mapSettings.distanceMeasurementEnabled && onlineComparisonActive
                                    },
                                    distanceMeasurement = distanceMeasurement,
                                    onMapViewCreated = { createdMapView ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.beginMapView(
                                                createdMapView,
                                                onlineComparisonRendererProvider.id,
                                            )
                                        comparisonMapRuntime.generation.renderer
                                    },
                                    currentGeneration = { comparisonMapRuntime.generation.renderer },
                                    onStyleReplacementRequested = { renderer, _, provider ->
                                        val nextRuntime =
                                            comparisonMapRuntime.beginStyleReplacement(renderer.mapView, provider.id)
                                        if (nextRuntime.generation.renderer == renderer.generation) {
                                            null
                                        } else {
                                            comparisonMapRuntime = nextRuntime
                                            nextRuntime.generation.renderer
                                        }
                                    },
                                    isRendererCurrent = { renderer ->
                                        renderer.isCurrentIn(
                                            comparisonMapRuntime,
                                            activeOnlineComparison,
                                            PhoneMapLibreRendererRole.COMPARISON,
                                        )
                                    },
                                    onMapReady = { callbackMapView, callbackMap ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.acceptMapReady(
                                                callbackMapView = callbackMapView,
                                                callbackMap = callbackMap,
                                            )
                                    },
                                    onStyleReady = { callbackGeneration, callbackMapView, callbackMap ->
                                        comparisonMapRuntime =
                                            comparisonMapRuntime.acceptStyleReady(
                                                callbackGeneration = callbackGeneration,
                                                callbackMapView = callbackMapView,
                                                callbackMap = callbackMap,
                                            )
                                    },
                                    onRendererFailure = { failure ->
                                        val renderer = failure.renderer
                                        val nextErrors =
                                            mapLibreRenderErrors.recordFailureIfCurrent(
                                                error =
                                                    PhoneMapLibreRenderError(
                                                        providerId = renderer.providerId,
                                                        source = renderer.source,
                                                        role = PhoneMapLibreRendererRole.COMPARISON,
                                                        generation = renderer.generation,
                                                        category = failure.category,
                                                    ),
                                                rendererIsCurrent =
                                                    comparisonMapRuntime.acceptsRendererCallback(
                                                        renderer.generation,
                                                        renderer.mapView,
                                                    ),
                                                activeSource = activeOnlineComparison,
                                            )
                                        if (nextErrors != null) {
                                            mapLibreRenderErrors = nextErrors
                                        }
                                    },
                                    onRendererRecovered = { renderer, recoveryCategory ->
                                        mapLibreRenderErrors
                                            .clearAfterRecoveryIfCurrent(
                                                source =
                                                    PhoneMapLibreRenderErrorSource(
                                                        renderer.source,
                                                        renderer.providerId,
                                                    ),
                                                role = PhoneMapLibreRendererRole.COMPARISON,
                                                rendererIsCurrent =
                                                    comparisonMapRuntime.acceptsRendererCallback(
                                                        renderer.generation,
                                                        renderer.mapView,
                                                    ),
                                                activeSource = activeOnlineComparison,
                                                recoveryCategory = recoveryCategory,
                                            )?.let { nextErrors -> mapLibreRenderErrors = nextErrors }
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                    isVisible = isVisible && handover.comparisonVisible,
                                )
                            }
                        }
                    }
                    offlineComparison?.let { comparison ->
                        offlineMapSurface(
                            state =
                                PhoneOfflineMapSurfaceState(
                                    map = comparison.map,
                                    gestureMapMode = mapUiState.mapMode,
                                    themeConfig = comparisonThemeConfig,
                                    initialCamera = mapCamera,
                                    transparentBackground = true,
                                    isInteractive = offlineComparisonActive,
                                    measurementEnabled =
                                        mapSettings.distanceMeasurementEnabled && offlineComparisonActive,
                                    cameraOverride =
                                        cameraState.cameraForSynchronization(PhoneMapCameraRenderer.COMPARISON),
                                    mapSettings = mapSettings,
                                    baseLayerOpacity = comparisonOverlayAlpha,
                                    terrainDataVersion = 0L,
                                    hasTerrainData = false,
                                    gpxOverlays =
                                        if (handover.comparisonOverlays) {
                                            gpxOverlayState.overlays
                                        } else {
                                            emptyList()
                                        },
                                    gpxSettings = gpxOverlayState.settings,
                                    routeAnalysis = routeAnalysis.takeIf { handover.comparisonOverlays },
                                    pointSelectionMarkers =
                                        pointSelectionMarkers.takeIf { handover.comparisonOverlays }.orEmpty(),
                                    distanceMeasurement =
                                        distanceMeasurement.takeIf { handover.comparisonOverlays },
                                    pois =
                                        if (handover.comparisonOverlays) {
                                            pois.takeIf { mapUiState.contentVisibility.pois }.orEmpty()
                                        } else {
                                            emptyList()
                                        },
                                    poiSettings = poiSettings,
                                    mapMode =
                                        if (comparisonOwnsFollowAndCommands) {
                                            mapUiState.mapMode
                                        } else {
                                            PhoneMapMode(
                                                follow = PhoneMapFollowMode.FREE,
                                                manualBearingDegrees = mapCamera.bearingDegrees,
                                            )
                                        },
                                    compassPresentation = compassPresentation,
                                    location =
                                        displayLocationState.location.takeIf {
                                            locationState.hasPermission && handover.comparisonOverlays
                                        },
                                    locationMarkerFresh =
                                        locationMarkerFresh &&
                                            locationState.hasPermission &&
                                            handover.comparisonOverlays,
                                    compassConeTrustworthy =
                                        compassConeTrustworthy &&
                                            locationState.hasPermission &&
                                            handover.comparisonOverlays,
                                    hasLocationPermission =
                                        locationState.hasPermission && handover.comparisonOverlays,
                                    cameraCommand = mapUiState.cameraCommand.takeIf { comparisonOwnsFollowAndCommands },
                                ),
                            zoomHold = zoomHold.takeIf { comparisonOwnsFollowAndCommands },
                            callbacks =
                                PhoneOfflineMapsforgeCallbacks(
                                    onCameraChanged = { camera ->
                                        if (offlineComparisonActive) onComparisonCameraChanged(camera)
                                    },
                                    onUserCameraInput = {
                                        if (offlineComparisonActive) onComparisonCameraInput()
                                    },
                                    onLiveMapPositionChanged = { position ->
                                        if (offlineComparisonActive) liveMapPosition = position
                                    },
                                    onViewportChanged = { viewport ->
                                        if (offlineComparisonActive) onPoiViewportChanged(viewport)
                                    },
                                    onPoiSelected = { poi ->
                                        if (offlineComparisonActive) onHikeAwarePoiSelected(poi)
                                    },
                                    onMapTap = onMapTap,
                                    onMapFeatureTap = { query ->
                                        if (offlineComparisonActive) onMapFeatureTap(query)
                                    },
                                    onMapLongPress = onMapLongPress,
                                    onTwoFingerTap = onDistanceMeasurementGesture,
                                    onMeasurementPointMoved = onDistanceMeasurementPointMoved,
                                    onMeasurementDragChanged = onMeasurementDragChanged,
                                    onUserPan = { bearing ->
                                        discoveryViewModel.controller.onUserMapPan()
                                        mapUiState =
                                            mapUiState.copy(
                                                mapMode =
                                                    mapUiState.mapMode.detachFromLocation(bearing),
                                            )
                                    },
                                    onUserRotation = { bearing ->
                                        mapUiState =
                                            mapUiState.copy(
                                                mapMode =
                                                    mapUiState.mapMode.withManualBearing(bearing),
                                            )
                                    },
                                    onCameraCommandHandled = { commandId ->
                                        if (comparisonOwnsFollowAndCommands) {
                                            mapUiState = mapUiState.consumeCommand(commandId)
                                        }
                                    },
                                    onMapError = { error ->
                                        val recovered =
                                            mapUiState.clearFailedOfflineComparison(
                                                layer = comparison,
                                                selectionGeneration = offlineComparisonSelectionGeneration,
                                            )
                                        if (recovered != mapUiState) {
                                            offlineMapError = error
                                            mapUiState = recovered
                                        }
                                    },
                                    onLocationFollowUnavailable = {
                                        if (comparisonOwnsFollowAndCommands) {
                                            mapUiState =
                                                mapUiState.copy(mapMode = mapUiState.mapMode.detachFromLocation())
                                            mapLocationMessage = R.string.map_location_outside_offline_map
                                        }
                                    },
                                ),
                            modifier = Modifier.fillMaxSize(),
                            isVisible = isVisible && handover.comparisonVisible,
                            rendererRole = PhoneOfflineMapRendererRole.COMPARISON,
                        )
                    }
                }

                if (mapSettings.nightModeEnabled) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.32f)),
                    )
                }
                val northIndicatorVisible =
                    mapSettings.northIndicatorMode.isVisibleFor(
                        mapUiState.mapMode,
                        compassState.isRenderable,
                    )
                mapControls(
                    onOpenMenu = onOpenMenu,
                    onZoomIn = { mapUiState = mapUiState.requestZoom(1) },
                    onZoomOut = { mapUiState = mapUiState.requestZoom(-1) },
                    zoomHold = zoomHold,
                    camera = mapCamera,
                    compassHeadingDegrees =
                        compassState.headingDegrees.takeIf {
                            compassState.isRenderable &&
                                !mapUiState.mapMode.isOffline
                        },
                    mapMode = mapUiState.mapMode,
                    mapSettings = mapSettings,
                    onCycleMapMode = onMapModePressed,
                    onToggleAutoRecenter = onToggleAutoRecenter,
                    northIndicatorVisible = northIndicatorVisible,
                    showModeControl = true,
                    toolbarVisible = mapToolbarVisible,
                    onModeButtonBounds = mapTapGuard::updateGuardedBounds,
                    gpsRingState = gpsRingState,
                )
                val comparisonBase = mapUiState.source.asComparisonLayer(selectedOnlineSource)
                PhoneLayerRecentMapsEffect(comparisonBase, mapUiState.comparison.layer)
                if (!routeBuilderVisible) {
                    phoneMapComparisonBlendOverlay(
                        PhoneMapComparisonBlendInput(
                            base = comparisonBase,
                            comparison = mapUiState.comparison,
                            baseTheme = effectiveBaseThemeConfig,
                            comparisonTheme = comparisonThemeConfig,
                        ),
                        toolbarVisible = mapToolbarVisible,
                        onComparisonChange = { change ->
                            mapUiState = mapUiState.copy(comparison = mapUiState.comparison.change())
                        },
                    )
                }

                // The credit sits against the top edge, above the menu, search and compass row.
                phoneMapAttribution(
                    mapProviderAttributions,
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .statusBarsPadding()
                            .padding(start = 8.dp, end = 8.dp, top = 2.dp),
                )
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    phoneMapSearchControl(
                        presentation =
                            PhoneMapSearchControlState(
                                search = searchState,
                                expanded = searchOpen,
                                camera = mapCamera,
                                isMetric = generalSettings.isMetric,
                            ),
                        actions = mapSearchActions,
                        modifier = Modifier.fillMaxWidth().padding(start = 48.dp, end = 56.dp),
                    )
                    if (isVisible && searchOpen) {
                        PhoneMapSearchPanel(
                            state = searchState,
                            actions = mapSearchActions,
                            center = PhoneMapCoordinate(mapCamera.latitude, mapCamera.longitude),
                            isMetric = generalSettings.isMetric,
                        )
                    }
                }

                PhoneOfflineBundleBackgroundButton(
                    download = bundleUiState.download,
                    visible = !searchOpen,
                ) { showOfflineBundleDownload = true }
                PhoneGpxOpenPreviewCard(
                    visible =
                        !searchOpen &&
                            listOf(searchSelection, selectedPoi, identifiedMapFeature).all { it == null },
                    isMetric = generalSettings.isMetric,
                )
                searchSelection?.takeUnless { searchOpen }?.let { result ->
                    PhoneMapPlaceCard(
                        title = result.label,
                        onDismiss = { searchSelection = null },
                        eyebrow = stringResource(R.string.map_popup_search_result),
                        subtitle = result.detail.takeIf(String::isNotBlank),
                        actions =
                            phoneMapPlaceShortcuts(
                                onNavigate = { navigateToOfflineFeature(result.navigationTarget()) },
                                onSave = {
                                    poiNameInput = result.label
                                    onSelectPoiPoint(result.point)
                                    searchSelection = null
                                },
                            ),
                    )
                }

                phoneMapPointerOverlay(
                    showPointer =
                        weatherPointSelection ||
                            mapUiState.mapMode.isDetachedFromLocation ||
                            routePointSelectionPhase != null,
                    poiCreationActive = poiCreationActive,
                    pointerCoordinate = mapPointerCoordinate,
                    onSelectPoiAtPointer = onSelectPoiPoint,
                    onCancelPoi = { poiCreationActive = false },
                )

                if (weatherPointSelection && !searchOpen) {
                    weatherMapSelectionCard(
                        onUseCenter = { onWeatherPointSelected(mapPointerCoordinate, null) },
                        onCancel = onCancelWeatherPoint,
                    )
                }
                selectedPoi?.let { poi ->
                    phoneMapPoiDetailsCard(
                        poi = poi,
                        isMetric = generalSettings.isMetric,
                        onDismiss = { selectedPoi = null },
                        onUseAsCheckpoint =
                            hikeController?.takeIf { hikeUi.model != null }?.let { controller ->
                                {
                                    controller.checkpointAt(
                                        poi.location,
                                        poi.label.orEmpty(),
                                        "poi/${poi.sourceId}/${poi.id}",
                                        requireOnRoute = false,
                                    )
                                    selectedPoi = null
                                    mapUiState = mapUiState.openToolPage(MapTool.HIKE, featureSettings = false)
                                }
                            },
                    )
                }
                identifiedMapFeature?.takeIf { selectedPoi == null }?.let { feature ->
                    phoneOfflineMapFeatureCard(
                        feature = feature,
                        isMetric = generalSettings.isMetric,
                        onDismiss = { identifiedMapFeature = null },
                        actions =
                            OfflineFeatureActions(
                                onNavigate = { navigateToOfflineFeature(feature.navigationTarget()) },
                                onSavePoi = {
                                    poiNameInput = feature.name
                                    onSelectPoiPoint(
                                        PhoneMapCoordinate(feature.location.latitude, feature.location.longitude),
                                    )
                                    identifiedMapFeature = null
                                },
                                onUseAsCheckpoint =
                                    hikeController
                                        ?.takeIf {
                                            hikeUi.model != null && feature.kind == PhoneOfflineMapFeatureKind.POINT
                                        }?.let { controller ->
                                            {
                                                controller.checkpointAt(
                                                    feature.location,
                                                    feature.name,
                                                    "map-feature/" +
                                                        "${feature.location.latitude},${feature.location.longitude}",
                                                    requireOnRoute = false,
                                                )
                                                identifiedMapFeature = null
                                                mapUiState =
                                                    mapUiState.openToolPage(
                                                        MapTool.HIKE,
                                                        featureSettings = false,
                                                    )
                                            }
                                        },
                            ),
                    )
                }
                selectedCheckpointId?.let { checkpointId ->
                    val model = hikeUi.model
                    val plan = hikeUi.plan
                    val callout =
                        remember(model, plan, checkpointId, hikeUi.currentPosition) {
                            if (model != null && plan != null) {
                                model.checkpointCallout(plan, checkpointId, hikeUi.currentPosition)
                            } else {
                                null
                            }
                        }
                    val anchor =
                        callout
                            ?.let {
                                phoneMapScreenPoint(
                                    camera = mapCamera,
                                    widthPx = hikeMapViewport.width,
                                    heightPx = hikeMapViewport.height,
                                    point = PhoneMapCoordinate(it.coordinate.latitude, it.coordinate.longitude),
                                )
                            }?.takeIf { it.isInside(hikeMapViewport) }
                    if (callout == null) {
                        LaunchedEffect(checkpointId) { selectedCheckpointId = null }
                    } else if (anchor != null) {
                        val zone = remember { ZoneId.systemDefault() }
                        PhoneMapCheckpointCallout(
                            callout = callout,
                            anchor = anchor,
                            isMetric = generalSettings.isMetric,
                            departure =
                                plan
                                    ?.departureInstant(zone)
                                    ?.atZone(plan.zoneId?.let(ZoneId::of) ?: zone),
                            onDismiss = { selectedCheckpointId = null },
                        )
                    }
                }
                distanceMeasurement?.let { measurement ->
                    phoneMapDistanceMeasurementCard(
                        measurement = measurement,
                        elevationRepository = elevationRepository,
                        terrainDataVersion = terrainDataVersion,
                        isMetric = generalSettings.isMetric,
                        onClear = { distanceMeasurement = null },
                        onlineElevationRepository =
                            onlineElevationRepository.takeIf { mapSettings.onlineElevationEnabled },
                    )
                }
                phoneMapMeasureHint(
                    enabled = mapSettings.distanceMeasurementEnabled,
                    hasMeasurement = distanceMeasurement != null,
                    onTurnOff = {
                        mapSettings = mapSettingsPreferences.save(mapSettings.copy(distanceMeasurementEnabled = false))
                    },
                )
                PhoneLiveRouteCard(
                    state = liveRoute,
                    isMetric = generalSettings.isMetric,
                    onClose = {
                        mapSettings = mapSettingsPreferences.save(mapSettings.copy(liveRoutingEnabled = false))
                    },
                    saveScope = coroutineScope,
                )
                phoneMapLiveMetrics(
                    location = mapLocation,
                    elevationMeters = liveMapElevation,
                    position = liveMapPosition,
                    mapMode = mapUiState.mapMode,
                    mapSettings = mapSettings,
                    isMetric = generalSettings.isMetric,
                )
                offlineMapError?.let { error ->
                    PhoneMapNotice(
                        message =
                            stringResource(
                                if (error == PhoneOfflineMapError.MISSING && missingStartupOfflineMap) {
                                    R.string.map_offline_preferred_map_missing
                                } else {
                                    error.messageResource()
                                },
                            ),
                        onDismiss = { offlineMapError = null },
                    )
                }
                if (offlineMapError == null && activeMapLibreRenderErrors.isNotEmpty()) {
                    val baseFailed = stringResource(R.string.map_online_base_render_failed)
                    val comparisonFailed = stringResource(R.string.map_online_comparison_render_failed)
                    PhoneMapNotice(
                        message =
                            activeMapLibreRenderErrors.joinToString(separator = "\n") { error ->
                                when (error.role) {
                                    PhoneMapLibreRendererRole.BASE -> baseFailed
                                    PhoneMapLibreRendererRole.COMPARISON -> comparisonFailed
                                }
                            },
                        onDismiss = { mapLibreRenderErrors = PhoneMapLibreRenderErrorState() },
                    )
                }
                mapLocationMessage
                    ?.takeIf { offlineMapError == null && activeMapLibreRenderErrors.isEmpty() }
                    ?.let { messageResource ->
                        PhoneMapNotice(
                            message = stringResource(messageResource),
                            onDismiss = { mapLocationMessage = null },
                        )
                    }
                hikeUi.mapNotice
                    ?.takeIf {
                        offlineMapError == null && activeMapLibreRenderErrors.isEmpty() && mapLocationMessage == null
                    }?.let { messageResource ->
                        PhoneMapNotice(
                            message = stringResource(messageResource),
                            onDismiss = { hikeController?.dismissMapNotice() },
                        )
                    }
                if (offlineMapError == null && mapLocationMessage == null) {
                    PhoneRouteSavedMessage(
                        viewModel = routeToolsViewModel,
                        state = routeToolsState,
                        gpxItems = gpxUiState.items,
                        onRename = { item -> openContentRename(PhoneMapManagedContent.Gpx(item)) },
                        onOpenHike =
                            hikeController?.let { controller ->
                                { item ->
                                    controller.preview(item)
                                    mapUiState = mapUiState.openToolPage(MapTool.HIKE, featureSettings = false)
                                }
                            },
                    )
                }
                routeAnalysis?.let { analysis ->
                    PhoneMapRouteAnalysisPopup(
                        analysis = analysis,
                        isMetric = generalSettings.isMetric,
                        selectingPointB = routeAnalysisSelectingPointB,
                        onDismiss = {
                            clearRouteAnalysis()
                        },
                        onSelectPointB = {
                            invalidateRouteAnalysisRequest()
                            routeAnalysisSelectingPointB = true
                        },
                    )
                }
                if (isVisible && poiCreationDialogVisible) poiCreationSheet()
                if (isVisible && routeBuilderVisible) {
                    PhoneRouteBuilderOverlay(
                        controller = routeBuilder,
                        screen = routeBuilderScreen,
                        screenActions = routeBuilderActions,
                        showCard =
                            !searchOpen &&
                                searchSelection == null &&
                                selectedPoi == null &&
                                identifiedMapFeature == null &&
                                distanceMeasurement == null,
                        toolbarHeight = if (mapToolbarVisible) LocalMapToolbarHeight.current else 0.dp,
                    )
                }
            }
        },
        panelContent = panel@{ tool, contentMode, featureSettingsSection ->
            if (!isVisible) return@panel
            MapToolPanelContent(
                tool = tool,
                contentMode = contentMode,
                featureSettingsSection = featureSettingsSection,
                state = toolsState,
                hikeContent = hikeContent,
                routeToolsContent = {
                    PhoneRouteToolsPanel(
                        state = routeToolsState,
                        currentLocationAvailable = currentLocationAvailable,
                        actions = routeToolsActions,
                    )
                },
                libraryContent = libraryContent,
                discoveryOpen = discoveryOpen,
                discoveryContent = {
                    TrailDiscoveryContent(
                        viewModel = discoveryViewModel,
                        query = TrailDiscoveryQuery(GeoPoint(mapCamera.latitude, mapCamera.longitude)),
                        onSearchPlace = {
                            onlinePlaceSearchEnabled = true
                            searchViewModel.controller.setContext(true, poiSources.enabledFileNames())
                            searchOpen = true
                        },
                        onPreview = { trail ->
                            val hadPreview = discoveredPreview != null
                            discoveredPreview = trail
                            if (trail != null && trail.geometry.isNotEmpty()) {
                                hasFittedGpxOverlay = false
                                mapUiState =
                                    mapUiState.copy(
                                        mapMode = mapUiState.mapMode.detachFromLocation(mapCamera.bearingDegrees),
                                    )
                            } else if (hadPreview) {
                                hasFittedGpxOverlay = true
                            }
                        },
                        onLibrary = {
                            discoveryOpen = false
                            mapUiState = mapUiState.openToolPage(MapTool.LIBRARY, featureSettings = false)
                        },
                        mapActions =
                            TrailDiscoverySearchActions(
                                onNearMe = {
                                    discoveryPickingPoint = false
                                    discoveryNearMePending = true
                                    if (!hasLocationPermission) {
                                        locationPermissionLauncher.launch(phoneMapLocationPermissions)
                                    }
                                },
                                onChoosePoint = {
                                    discoveryNearMePending = false
                                    discoveryPickingPoint = true
                                    mapUiState = mapUiState.collapseTool()
                                },
                                onUseMapCenter = { onSelectDiscoveryPoint(mapPointerCoordinate) },
                                onCancelPoint = {
                                    discoveryPickingPoint = false
                                    discoveryNearMePending = false
                                },
                                onDismiss = {
                                    discoveryPickingPoint = false
                                    discoveryNearMePending = false
                                },
                                pickingPoint = discoveryPickingPoint,
                                waitingForLocation = discoveryNearMePending,
                            ),
                    )
                },
                actions =
                    MapToolsPanelActions(
                        maps = mapActions,
                        onAddPoi = onAddPoi,
                        onOpenTool = { tool -> mapUiState = mapUiState.openToolPage(tool, featureSettings = false) },
                        onGpxVisibilityChanged = { visible ->
                            if (!visible) clearRouteAnalysis()
                            mapUiState =
                                mapUiState.copy(
                                    contentVisibility =
                                        mapUiState.contentVisibility.copy(gpxTracks = visible),
                                )
                        },
                        onGpxItemToggled = { id ->
                            val disablesRouteSource =
                                routeAnalysis?.trackId == id &&
                                    gpxUiState.items.firstOrNull { item -> item.id == id }?.enabled == true
                            if (disablesRouteSource) {
                                clearRouteAnalysis()
                            } else {
                                invalidateRouteAnalysisRequest()
                            }
                            gpxViewModel.toggle(id)
                        },
                        onRenameGpxItem = { item -> openContentRename(PhoneMapManagedContent.Gpx(item)) },
                        onDeleteGpxItem = { item -> openContentDelete(PhoneMapManagedContent.Gpx(item)) },
                        onDeleteGpxItemNow = { item -> deleteContent(PhoneMapManagedContent.Gpx(item)) },
                        onGpxSettingsChanged = { settings ->
                            if (!settings.inspectionEnabled) clearRouteAnalysis() else invalidateRouteAnalysisRequest()
                            gpxSettings = gpxSettingsPreferences.save(settings)
                        },
                        onGpxCustomizationChanged = gpxCustomizationPreferences::save,
                        onGpxAppearanceAppliedToAll = { settings ->
                            val updated = gpxCustomization.applyGeneralToAll(gpxSettings, settings)
                            gpxSettings = gpxSettingsPreferences.save(settings, updated)
                        },
                        onSelectGpxFolder = { selectGpxFolderLauncher.launch(null) },
                        onRescanGpxFolder = {
                            coroutineScope.launch {
                                gpxFolderScan =
                                    withContext(Dispatchers.IO) { gpxFolderSource.scanSelectedFolder() }
                                hasSelectedGpxFolder = gpxFolderSource.hasSelectedFolder()
                            }
                        },
                        onClearGpxFolder = {
                            gpxFolderSource.clearSelectedFolder()
                            hasSelectedGpxFolder = false
                            gpxFolderScan = PhoneGpxFolderScanResult()
                        },
                        onPoiVisibilityChanged = { visible ->
                            mapUiState =
                                mapUiState.copy(
                                    contentVisibility = mapUiState.contentVisibility.copy(pois = visible),
                                )
                        },
                        onPoiSourceVisibilityChanged = onPoiSourceVisibilityChanged,
                        onShowPoi = { poi ->
                            selectedPoi = poi
                            val target = PhoneMapCoordinate(poi.location.latitude, poi.location.longitude)
                            mapUiState = mapUiState.requestSearchTarget(target, mapCamera.bearingDegrees)
                        },
                        onRenamePoiSource = { source -> openContentRename(PhoneMapManagedContent.Poi(source)) },
                        onDeletePoiSource = { source -> openContentDelete(PhoneMapManagedContent.Poi(source)) },
                        onDeletePoiSourceNow = { source -> deleteContent(PhoneMapManagedContent.Poi(source)) },
                        onPoiSettingsChanged = { settings ->
                            poiSettings = poiSettingsPreferences.save(settings)
                        },
                        onLayerBaseMapChanged = { layer ->
                            when (layer) {
                                is PhoneMapComparisonLayer.Online -> mapActions.onSelectOnline(layer.source)
                                is PhoneMapComparisonLayer.Offline -> mapActions.onSelectOffline(layer.map)
                            }
                        },
                        onBaseThemeChanged = changeBaseTheme,
                        onComparisonThemeChanged = { config ->
                            comparisonThemeConfig = offlineThemePreferences.saveComparison(config)
                        },
                        onSwapComparison = {
                            mapUiState = mapUiState.copy(comparison = mapUiState.comparison.copy(swapRequested = true))
                        },
                        onComparisonLayerChanged = { layer ->
                            val offlineLayer = layer as? PhoneMapComparisonLayer.Offline
                            if (offlineLayer != null) {
                                comparisonThemeConfig = offlineThemePreferences.saveComparison(comparisonThemeConfig)
                            }
                            val selectionRequest = mapUiState.nextComparisonSelectionRequest()
                            mapUiState = selectionRequest
                            if (offlineLayer == null) {
                                mapUiState = mapUiState.selectComparisonLayer(layer)
                            } else {
                                val requestGeneration = selectionRequest.comparison.validationRequestGeneration
                                coroutineScope.launch {
                                    val error =
                                        withContext(Dispatchers.IO) {
                                            offlineMapStore.validate(offlineLayer.map)
                                        }
                                    val completion =
                                        mapUiState.completeOfflineComparisonSelection(
                                            requestGeneration = requestGeneration,
                                            layer = offlineLayer,
                                            validationError = error,
                                            offlineMaps = currentOfflineMaps,
                                        )
                                    mapUiState = completion.state
                                    completion.validationError?.let { offlineMapError = it }
                                }
                            }
                        },
                        onComparisonTransparencyChanged = { percent ->
                            mapUiState = mapUiState.setComparisonTransparency(percent)
                        },
                        onOpenTerrainPreview = {
                            terrainPreviewRequested = terrainPreview == null
                            if (terrainPreview != null) {
                                terrainPreview = null
                            } else {
                                terrainCenter[0] = GeoPoint(mapCamera.latitude, mapCamera.longitude)
                                terrainTilt[0] = PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
                                terrainPreview =
                                    PhoneWorldWindPreview(
                                        map = baseOfflineMap,
                                        onlineProvider =
                                            selectedOnlineProvider.takeIf {
                                                mapUiState.source ==
                                                    PhoneMapSource.Online
                                            },
                                        onlineElevationEnabled = mapSettings.onlineElevationEnabled,
                                        theme = offlineThemeConfig,
                                        hikingThemeEnabled = mapSettings.terrain3dHikingThemeEnabled,
                                        demSource = mapSettings.demSource,
                                        terrainDataVersion = terrainDataVersion,
                                        camera = mapCamera,
                                    )
                            }
                        },
                        onLayerMapSettingsChanged = { settings ->
                            mapSettings = mapSettingsPreferences.save(settings)
                        },
                        onFeatureSettings = { tool ->
                            if (settingsPage) {
                                navigation.onOpenSettings(tool)
                            } else {
                                mapUiState = mapUiState.openContentSettings(tool)
                            }
                        },
                        onFeatureSettingsSection = { section ->
                            mapUiState =
                                mapUiState.copy(
                                    toolPanel = mapUiState.toolPanel.showFeatureSettingsSection(section),
                                )
                        },
                        onGeneralSettingsChanged = { settings ->
                            generalSettings = generalSettingsPreferences.save(settings)
                        },
                        onOpenBundleDownload = {
                            elevationBundleAreaId = null
                            showOfflineBundleDownload = true
                        },
                        onStorageChangeRequested = onStorageChangeRequested,
                        onStorageMigrationCancelled = {
                            if (storageMigrationState.canCancel) {
                                storageMigrationState =
                                    storageMigrationState.copy(
                                        canCancel = false,
                                        message =
                                            migrationTextResources.getString(
                                                R.string.map_tools_settings_storage_cancelling,
                                            ),
                                    )
                                storageMigrationJob?.cancel()
                            }
                        },
                    ),
            )
        },
    )

    val renameFailedMessage = stringResource(R.string.map_content_rename_failed)
    val deleteFailedMessage = stringResource(R.string.map_content_delete_failed)

    contentRenameTarget?.takeIf { isVisible }?.let { target ->
        PhoneMapPopupDialog(
            title = stringResource(R.string.map_content_rename_title),
            onDismiss = {
                if (!contentActionBusy) {
                    contentRenameTarget = null
                    contentActionError = null
                }
            },
            dismissEnabled = !contentActionBusy,
            text = {
                Column {
                    OutlinedTextField(
                        value = contentNameInput,
                        onValueChange = {
                            contentNameInput = it
                            contentActionError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !contentActionBusy,
                        isError = contentActionError != null,
                    )
                    contentActionError?.let { message -> Text(message) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            contentActionBusy = true
                            contentActionError = null
                            runCatching { renameContent(target, contentNameInput) }
                                .onSuccess {
                                    contentRenameTarget = null
                                    contentActionError = null
                                }.onFailure { error ->
                                    contentActionError =
                                        error.message?.takeIf(String::isNotBlank)
                                            ?: renameFailedMessage
                                }
                            contentActionBusy = false
                        }
                    },
                    enabled = !contentActionBusy,
                ) {
                    Text(stringResource(R.string.map_content_action_rename))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        contentRenameTarget = null
                        contentActionError = null
                    },
                    enabled = !contentActionBusy,
                ) {
                    Text(stringResource(R.string.map_poi_cancel))
                }
            },
        )
    }

    contentDeleteTarget?.takeIf { isVisible }?.let { target ->
        PhoneMapPopupDialog(
            title = stringResource(R.string.map_content_delete_title),
            onDismiss = {
                if (!contentActionBusy) {
                    contentDeleteTarget = null
                    contentActionError = null
                }
            },
            dismissEnabled = !contentActionBusy,
            text = {
                Column {
                    Text(stringResource(R.string.map_content_delete_message, target.displayName))
                    contentActionError?.let { message -> Text(message) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        coroutineScope.launch {
                            contentActionBusy = true
                            contentActionError = null
                            runCatching { deleteContent(target) }
                                .onSuccess {
                                    contentDeleteTarget = null
                                    contentActionError = null
                                }.onFailure { error ->
                                    contentActionError =
                                        error.message?.takeIf(String::isNotBlank)
                                            ?: deleteFailedMessage
                                }
                            contentActionBusy = false
                        }
                    },
                    enabled = !contentActionBusy,
                ) {
                    Text(stringResource(R.string.map_content_action_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        contentDeleteTarget = null
                        contentActionError = null
                    },
                    enabled = !contentActionBusy,
                ) {
                    Text(stringResource(R.string.map_poi_cancel))
                }
            },
        )
    }

    if (isVisible && showOfflineThemeSelector) {
        offlineThemeSelector(
            config = offlineThemeConfig,
            onDismiss = { showOfflineThemeSelector = false },
            onChange = { config -> offlineThemeConfig = offlineThemePreferences.save(config) },
            onCatalogChanged = {
                offlineThemeConfig = offlineThemePreferences.load()
                comparisonThemeConfig = offlineThemePreferences.loadComparison()
            },
        )
    }

    if (isVisible && showOfflineBundleDownload) {
        PhoneOfflineBundleDialog(
            uiState = bundleUiState,
            onDismiss = {
                showOfflineBundleDownload = false
                elevationBundleAreaId = null
            },
            onStart = { selection ->
                mapSettings = mapSettingsPreferences.save(mapSettings.copy(demSource = selection.demSource))
                bundleViewModel.start(selection)
            },
            onPause = bundleViewModel::pause,
            onStop = bundleViewModel::stop,
            onCancel = bundleViewModel::cancel,
            onResume = bundleViewModel::resume,
            onUpdatePausedSelection = bundleViewModel::updatePausedSelection,
            onCheckForUpdates = bundleViewModel::checkForUpdates,
            onRefreshSelected = bundleViewModel::refreshSelected,
            onToggleRefreshSelection = bundleViewModel::toggleRefreshSelection,
            onClearUpdateChecks = bundleViewModel::clearUpdateChecks,
            initialDemSource = mapSettings.demSource,
            initialAreaId = elevationBundleAreaId,
            initialIncludeRouting = elevationBundleAreaId == null,
        )
    }
}

@Composable
private fun offlineThemeSelector(
    config: PhoneOfflineThemeConfig,
    onDismiss: () -> Unit,
    onChange: (PhoneOfflineThemeConfig) -> Unit,
    onCatalogChanged: () -> Unit,
) {
    val themeResources = LocalResources.current
    val catalogRevision by PhoneCustomThemes.changes.collectAsState()
    val themeOptions = remember(catalogRevision) { PhoneOfflineThemeCatalog.themes }
    val selectedTheme = PhoneOfflineThemeCatalog.themeFor(config.themeId)
    PhoneMapPopupDialog(
        title = stringResource(R.string.map_theme_selector_title),
        onDismiss = onDismiss,
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mapToolsMapSettingPicker(
                    label = stringResource(R.string.map_theme_selector_theme_label),
                    selectedLabel = selectedTheme.label,
                    options = themeOptions.map { theme -> theme.id to theme.label },
                    onSelect = { themeId -> onChange(PhoneOfflineThemeCatalog.resolve(themeId, styleId = null)) },
                )
                mapToolsMapSettingPicker(
                    label = stringResource(R.string.map_theme_selector_style_label),
                    selectedLabel =
                        selectedTheme.styles
                            .firstOrNull { style -> style.id == config.styleId }
                            ?.localizedLabel(themeResources::getString)
                            ?: themeResources.getString(R.string.map_theme_overlay_default),
                    options =
                        selectedTheme.styles.map { style ->
                            style.id to
                                style.localizedLabel(themeResources::getString)
                        },
                    onSelect = { styleId -> onChange(PhoneOfflineThemeCatalog.resolve(config.themeId, styleId)) },
                )
                phoneOfflineThemeOverlayControls(config, "base") { onChange(it) }
                phoneCustomThemeControls(
                    onImported = { themeId -> onChange(PhoneOfflineThemeCatalog.resolve(themeId, null)) },
                    onChanged = onCatalogChanged,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_action_close)) }
        },
    )
}

@Composable
private fun phoneMapCompassLifecycle(
    source: PhoneCompassSensorSource,
    enabled: Boolean,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(source, lifecycleOwner, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> source.start()
                    Lifecycle.Event.ON_PAUSE -> source.stop()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            source.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            source.stop()
        }
    }
}

@Composable
private fun phoneMapLocationLifecycle(
    source: PhoneMapLocationSource,
    profile: PhoneMapLocationRequestProfile?,
    hasLocationPermission: Boolean,
    onPermissionChanged: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnPermissionChanged by rememberUpdatedState(onPermissionChanged)
    DisposableEffect(source, lifecycleOwner, profile, hasLocationPermission) {
        fun updateRegistration() {
            val permissionGranted = context.hasPhoneMapLocationPermission()
            if (permissionGranted != hasLocationPermission) {
                currentOnPermissionChanged(permissionGranted)
            }
            if (
                profile != null &&
                permissionGranted &&
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) {
                source.start(requireNotNull(profile))
            } else {
                source.stop()
            }
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME,
                    Lifecycle.Event.ON_PAUSE,
                    -> updateRegistration()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        updateRegistration()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            source.stop()
        }
    }
}

@Composable
private fun observeOnlineCamera(
    runtime: MapRuntime,
    onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    onUserCameraInput: () -> Unit,
    userInputEnabled: Boolean = true,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentOnUserCameraInput by rememberUpdatedState(onUserCameraInput)
    val currentUserInputEnabled by rememberUpdatedState(userInputEnabled)
    DisposableEffect(runtime.map, runtime.generation.renderer) {
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val listener =
            MapLibreMap.OnCameraMoveListener {
                if (runtime.isRendererCurrentIn(currentRuntime)) {
                    activeMap
                        .cameraSnapshotOrNull(runtime.mapView?.pixelRatio?.toDouble() ?: 1.0)
                        ?.let(currentOnCameraChanged)
                }
            }
        val inputListener =
            MapLibreMap.OnCameraMoveStartedListener { reason ->
                if (
                    reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE &&
                    currentUserInputEnabled &&
                    runtime.isRendererCurrentIn(currentRuntime)
                ) {
                    currentOnUserCameraInput()
                }
            }
        activeMap.addOnCameraMoveStartedListener(inputListener)
        activeMap.addOnCameraMoveListener(listener)
        onDispose {
            activeMap.removeOnCameraMoveStartedListener(inputListener)
            activeMap.removeOnCameraMoveListener(listener)
        }
    }
}

@Composable
private fun observeOnlineLiveMapPosition(
    runtime: MapRuntime,
    enabled: Boolean,
    location: PhoneMapLocation?,
    markerAnchor: PhoneMapMarkerAnchor,
    onPositionChanged: (PhoneMapLiveMetricsPosition) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentLocation by rememberUpdatedState(location)
    val currentOnPositionChanged by rememberUpdatedState(onPositionChanged)
    DisposableEffect(
        runtime.map,
        runtime.generation.renderer,
        enabled,
        location?.fixElapsedRealtimeMillis,
        markerAnchor,
    ) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val activeMapView = runtime.mapView ?: return@DisposableEffect onDispose {}

        fun publish() {
            if (!runtime.isRendererCurrentIn(currentRuntime) || activeMap.width <= 0 || activeMap.height <= 0) return
            val markerAnchorChanged = activeMap.applyPhoneMapMarkerAnchor(markerAnchor)
            val target =
                runCatching {
                    activeMap.projection.fromScreenLocation(
                        PointF(
                            activeMap.width / 2f,
                            phoneMapVisibleCenterYPx(activeMap.height.toInt(), activeMap.phoneMapVisibleBottomInsetPx),
                        ),
                    )
                }.getOrNull() ?: return
            val userScreenPoint =
                currentLocation?.let { user ->
                    runCatching {
                        val point =
                            activeMap.projection.toScreenLocation(
                                LatLng(user.latitude, user.longitude),
                            )
                        PhoneMapScreenPoint(point.x, point.y)
                    }.getOrNull()
                }
            currentOnPositionChanged(
                PhoneMapLiveMetricsPosition(
                    target = PhoneMapCoordinate(target.latitude, target.longitude),
                    userScreenPoint = userScreenPoint,
                    origin =
                        currentLocation?.let { user ->
                            PhoneMapCoordinate(user.latitude, user.longitude)
                        },
                ),
            )
            if (markerAnchorChanged) {
                activeMapView.post { publish() }
            }
        }

        val listener = MapLibreMap.OnCameraMoveListener { publish() }
        activeMap.addOnCameraMoveListener(listener)
        publish()
        onDispose { activeMap.removeOnCameraMoveListener(listener) }
    }
}

@Composable
private fun observeOnlineUserPan(
    runtime: MapRuntime,
    enabled: Boolean = true,
    shouldSuppressPan: () -> Boolean = { false },
    onGestureActiveChanged: (Boolean) -> Unit,
    onUserPan: (Float) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentShouldSuppressPan by rememberUpdatedState(shouldSuppressPan)
    val currentOnGestureActiveChanged by rememberUpdatedState(onGestureActiveChanged)
    val currentOnUserPan by rememberUpdatedState(onUserPan)
    DisposableEffect(runtime.map, runtime.generation.renderer, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val listener =
            object : MapLibreMap.OnMoveListener {
                override fun onMoveBegin(detector: MoveGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnGestureActiveChanged(true)
                        recordOnlineGestureEvent("online_pan_begin", activeMap)
                    }
                }

                override fun onMove(detector: MoveGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime) && !currentShouldSuppressPan()) {
                        currentOnUserPan(activeMap.cameraPosition.bearing.toFloat())
                    }
                }

                override fun onMoveEnd(detector: MoveGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        recordOnlineGestureEvent("online_pan_end", activeMap)
                        currentOnGestureActiveChanged(false)
                    }
                }
            }
        activeMap.addOnMoveListener(listener)
        onDispose {
            activeMap.removeOnMoveListener(listener)
            currentOnGestureActiveChanged(false)
        }
    }
}

@Composable
private fun observeOnlineUserScale(
    runtime: MapRuntime,
    enabled: Boolean = true,
    onGestureActiveChanged: (Boolean) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnGestureActiveChanged by rememberUpdatedState(onGestureActiveChanged)
    DisposableEffect(runtime.map, runtime.generation.renderer, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val listener =
            object : MapLibreMap.OnScaleListener {
                override fun onScaleBegin(detector: StandardScaleGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnGestureActiveChanged(true)
                        recordOnlineGestureEvent("online_scale_begin", activeMap)
                    }
                }

                override fun onScale(detector: StandardScaleGestureDetector) = Unit

                override fun onScaleEnd(detector: StandardScaleGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        recordOnlineGestureEvent("online_scale_end", activeMap)
                        currentOnGestureActiveChanged(false)
                    }
                }
            }
        activeMap.addOnScaleListener(listener)
        onDispose {
            activeMap.removeOnScaleListener(listener)
            currentOnGestureActiveChanged(false)
        }
    }
}

@Composable
private fun observeOnlineUserRotation(
    runtime: MapRuntime,
    enabled: Boolean = true,
    onGestureActiveChanged: (Boolean) -> Unit,
    onUserRotation: (Float) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnGestureActiveChanged by rememberUpdatedState(onGestureActiveChanged)
    val currentOnUserRotation by rememberUpdatedState(onUserRotation)
    DisposableEffect(runtime.map, runtime.generation.renderer, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        activeMap.uiSettings.setDisableRotateWhenScaling(false)
        val listener =
            object : MapLibreMap.OnRotateListener {
                override fun onRotateBegin(detector: RotateGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnGestureActiveChanged(true)
                        recordOnlineGestureEvent("online_rotate_begin", activeMap)
                    }
                }

                override fun onRotate(detector: RotateGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnUserRotation(activeMap.cameraPosition.bearing.toFloat())
                    }
                }

                override fun onRotateEnd(detector: RotateGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        recordOnlineGestureEvent("online_rotate_end", activeMap)
                        currentOnGestureActiveChanged(false)
                    }
                }
            }
        activeMap.addOnRotateListener(listener)
        onDispose {
            activeMap.removeOnRotateListener(listener)
            currentOnGestureActiveChanged(false)
        }
    }
}

@Suppress("CyclomaticComplexMethod") // Keeps the existing branch order unchanged.
@Composable
private fun synchronizeOnlineMapControls(
    runtime: MapRuntime,
    command: PhoneMapCameraCommand?,
    mapSettings: PhoneMapSettings,
    onCameraCommandHandled: (Long) -> Unit,
    onCameraInput: () -> Unit,
) {
    val currentOnCameraCommandHandled by rememberUpdatedState(onCameraCommandHandled)
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    LaunchedEffect(runtime.map, runtime.mapView, runtime.generation.renderer, command, mapSettings) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        val camera = activeMap.cameraPosition
        val requestedTarget = command?.target
        val target =
            if (requestedTarget == null) {
                camera.target ?: return@LaunchedEffect
            } else {
                LatLng(requestedTarget.latitude, requestedTarget.longitude)
            }
        val viewportWidthPx = activeMap.width.toDouble()
        val tileSizePx = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX * (runtime.mapView?.pixelRatio?.toDouble() ?: 1.0)
        if (viewportWidthPx > 0.0) {
            val zoomForScale = { scaleMeters: Int ->
                phoneMapZoomForScale(target.latitude, scaleMeters, viewportWidthPx, tileSizePx)
            }

            val minimumZoom = zoomForScale(mapSettings.zoomMinScaleMeters)
            val maximumZoom = zoomForScale(mapSettings.zoomMaxScaleMeters)
            if (minimumZoom != null && maximumZoom != null && minimumZoom <= maximumZoom) {
                activeMap.setMinZoomPreference(minimumZoom)
                activeMap.setMaxZoomPreference(maximumZoom)
                if (
                    target.latitude == defaultPhoneMapCamera.latitude &&
                    target.longitude == defaultPhoneMapCamera.longitude &&
                    camera.zoom == PHONE_MAP_DEFAULT_ZOOM
                ) {
                    zoomForScale(mapSettings.zoomDefaultScaleMeters)?.let { defaultZoom ->
                        currentOnCameraInput()
                        activeMap.moveCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder(camera).zoom(defaultZoom).build(),
                            ),
                        )
                    }
                }
            }
        }
        val pendingCommand = command ?: return@LaunchedEffect
        val requestedZoom =
            pendingCommand
                .requestedZoom(activeMap.cameraPosition.zoom, mapSettings, viewportWidthPx, tileSizePx)
                .coerceIn(activeMap.minZoomLevel, activeMap.maxZoomLevel)
        currentOnCameraInput()
        val update =
            CameraUpdateFactory.newCameraPosition(
                CameraPosition
                    .Builder(activeMap.cameraPosition)
                    .target(activeMap.commandTarget(pendingCommand, target, requestedZoom, runtime.mapView))
                    .zoom(requestedZoom)
                    .build(),
            )
        if (pendingCommand.instant) activeMap.moveCamera(update) else activeMap.animateCamera(update)
        currentOnCameraCommandHandled(pendingCommand.id)
    }
}

/** While a zoom button is held, zooms this MapLibre map by a fraction every frame, like a pinch. */
@Composable
private fun driveOnlineZoomHold(
    runtime: MapRuntime,
    zoomHold: PhoneMapZoomHold?,
    onCameraInput: () -> Unit,
) {
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    LaunchedEffect(runtime.map, zoomHold) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        zoomHold?.drive(onStart = { currentOnCameraInput() }) { levels ->
            val zoom = (activeMap.cameraPosition.zoom + levels).coerceIn(activeMap.minZoomLevel, activeMap.maxZoomLevel)
            activeMap.moveCamera(CameraUpdateFactory.zoomTo(zoom))
        }
    }
}

@Composable
private fun synchronizeComparisonOnlineCamera(
    runtime: MapRuntime,
    camera: PhoneMapCameraSnapshot?,
) {
    LaunchedEffect(runtime.map, runtime.generation.renderer, camera) {
        if (camera == null) return@LaunchedEffect
        val activeMap = runtime.map ?: return@LaunchedEffect
        val pixelRatio = runtime.mapView?.pixelRatio?.toDouble() ?: 1.0
        val current = activeMap.cameraSnapshotOrNull(pixelRatio)
        if (current == null || phoneMapComparisonCameraNeedsSync(current, camera)) {
            activeMap.moveCamera(camera.toMapLibreCameraUpdate(activeMap, pixelRatio))
        }
    }
}

private fun PhoneOfflineMapError.messageResource(): Int =
    when (this) {
        PhoneOfflineMapError.MISSING -> R.string.map_offline_map_missing
        PhoneOfflineMapError.INVALID -> R.string.map_offline_map_invalid
        PhoneOfflineMapError.FILE_NOT_READABLE -> R.string.map_offline_map_file_not_readable
        PhoneOfflineMapError.FILE_NOT_MAP -> R.string.map_offline_map_file_not_map
        PhoneOfflineMapError.FOLDER_PERMISSION_LOST -> R.string.map_offline_map_folder_permission_lost
        PhoneOfflineMapError.FOLDER_SCAN_FAILED -> R.string.map_offline_map_folder_scan_failed
        PhoneOfflineMapError.COPY_FAILED -> R.string.map_offline_map_copy_failed
    }

@Composable
@SuppressLint("MissingPermission") // The component is only toggled after the location source reports permission.
@Suppress(
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
) // Explicit branches preserve the MapLibre location and camera lifecycle ownership.
private fun synchronizeOnlineMapPresentation(
    runtime: MapRuntime,
    locationState: MapLocationState,
    mapMode: PhoneMapMode,
    mapSettings: PhoneMapSettings,
    tiltDegrees: Double,
    userGestureActive: Boolean,
    compassSource: PhoneCompassSensorSource,
    compassPresentation: PhoneMapCompassPresentation,
    locationMarkerFresh: Boolean,
    compassConeTrustworthy: Boolean,
    showLocationMarker: Boolean = true,
    terrainOpacity: Float = 1f,
    ownsLocationFollow: Boolean = true,
    rendererRole: PhoneMapCameraRenderer = PhoneMapCameraRenderer.BASE,
    onCameraInput: () -> Unit,
) {
    val context = LocalContext.current
    val currentRuntime by rememberUpdatedState(runtime)
    val currentLocationState by rememberUpdatedState(locationState)
    val currentMapMode by rememberUpdatedState(mapMode)
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    val currentUserGestureActive by rememberUpdatedState(userGestureActive)
    var lastCameraSyncSkip by remember { mutableStateOf<PhoneOnlineCameraSyncSkipKey?>(null) }
    LaunchedEffect(runtime.map, tiltDegrees) {
        runtime.map?.applyPhoneMapTilt(tiltDegrees)
    }
    synchronizeOnlineHillshade(runtime, mapSettings.hillShadingEnabled, terrainOpacity)
    LaunchedEffect(runtime.map, runtime.generation.renderer, mapMode, mapSettings.markerAnchor) {
        runtime.map?.let { activeMap ->
            activeMap.applyPhoneMapMarkerAnchor(mapSettings.markerAnchor)
            activeMap.applyPhoneMapGestureSettings(mapMode)
            if (
                mapMode.isOffline &&
                phoneMapBearingNeedsSync(
                    activeMap.cameraPosition.bearing.toFloat(),
                    compassPresentation.mapBearingDegrees,
                )
            ) {
                activeMap.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition
                            .Builder(activeMap.cameraPosition)
                            .bearing(compassPresentation.mapBearingDegrees.toDouble())
                            .build(),
                    ),
                )
            }
        }
    }
    phoneMapOrientationTelemetry(runtime.map) {
        runtime.map?.orientationDiagnosticSample(
            renderer =
                "maplibre_${rendererRole.name.lowercase()}_${runtime.generation.renderer}" +
                    "_style${runtime.generation.styleRevision}",
            mapMode = mapMode,
            requestedMapDegrees = compassPresentation.mapBearingDegrees,
            markerExpected = showLocationMarker && locationState.hasPermission,
            cameraControl =
                when {
                    mapMode.isOffline -> "offline"
                    !ownsLocationFollow -> "passive"
                    !locationState.hasPermission -> "no_permission"
                    userGestureActive -> "user_gesture"
                    mapMode.follow == PhoneMapFollowMode.FREE -> "free"
                    else -> "follow"
                },
        )
    }

    LaunchedEffect(
        runtime.map,
        runtime.generation.styleReplayKey,
        locationState.hasPermission,
        showLocationMarker,
        compassPresentation.markerScreenRotationDegrees != null,
        locationMarkerFresh,
        compassConeTrustworthy,
        mapSettings.markerStyle,
        mapSettings.gpsAccuracyCircleEnabled,
    ) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { activeMap, _, style ->
            if (currentLocationState.hasPermission && showLocationMarker) {
                activeMap.enableLocationPuck(
                    style = style,
                    context = context,
                    compassSource = compassSource,
                    compassRenderable = compassPresentation.markerScreenRotationDegrees != null,
                    compassConeRenderable = compassConeTrustworthy,
                    locationFresh = locationMarkerFresh,
                    mapSettings = mapSettings,
                )
            } else if (activeMap.locationComponent.isLocationComponentActivated) {
                activeMap.disableLocationPuck()
            }
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.LOCATION)
        }
    }

    LaunchedEffect(
        runtime.map,
        runtime.generation.styleReplayKey,
        locationState.hasPermission,
        locationState.location,
        mapSettings.markerAnchor,
        showLocationMarker,
    ) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        if (
            !showLocationMarker ||
            !locationState.hasPermission ||
            !activeMap.locationComponent.isLocationComponentActivated
        ) {
            return@LaunchedEffect
        }
        activeMap.applyPhoneMapMarkerAnchor(mapSettings.markerAnchor)
        locationState.location?.let { location ->
            activeMap.locationComponent.forceLocationUpdate(location.toAndroidLocation())
        }
    }

    LaunchedEffect(
        runtime.map,
        runtime.generation.styleReplayKey,
        locationState.hasPermission,
        locationState.location,
        mapMode,
        userGestureActive,
        compassPresentation,
        ownsLocationFollow,
    ) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        val followsLocation = if (currentUserGestureActive) showLocationMarker else ownsLocationFollow
        if (!followsLocation || !locationState.hasPermission) {
            return@LaunchedEffect
        }
        when {
            currentUserGestureActive && currentMapMode.follow == PhoneMapFollowMode.FREE -> {
                recordOnlineCameraSyncSkippedIfChanged(
                    previous = lastCameraSyncSkip,
                    current =
                        PhoneOnlineCameraSyncSkipKey(
                            reason = "user_gesture",
                            follow = currentMapMode.follow,
                            orientation = currentMapMode.orientation,
                        ),
                    onRecorded = { lastCameraSyncSkip = it },
                )
            }
            currentMapMode.follow == PhoneMapFollowMode.FREE -> {
                recordOnlineCameraSyncSkippedIfChanged(
                    previous = lastCameraSyncSkip,
                    current =
                        PhoneOnlineCameraSyncSkipKey(
                            reason = "free_mode",
                            follow = currentMapMode.follow,
                            orientation = currentMapMode.orientation,
                        ),
                    onRecorded = { lastCameraSyncSkip = it },
                )
            }
            else -> {
                lastCameraSyncSkip = null
                activeMap.applyCompassCamera(
                    location = locationState.location,
                    follow = currentMapMode.follow,
                    compassPresentation = compassPresentation,
                    preserveGestureBearing = currentUserGestureActive && currentMapMode.allowsManualRotation,
                    onCameraInput = currentOnCameraInput,
                )
            }
        }
    }
}

@Composable
private fun synchronizeOnlineHillshade(
    runtime: MapRuntime,
    enabled: Boolean,
    opacity: Float,
) {
    val effectiveOpacity = phoneMapHillshadeOpacity(enabled, opacity)
    val currentRuntime by rememberUpdatedState(runtime)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOpacity by rememberUpdatedState(effectiveOpacity)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, enabled, effectiveOpacity) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            runCatching { style.setOnlineHillshade(currentEnabled, currentOpacity) }
                .onSuccess {
                    currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.HILLSHADE)
                    PhoneDebugCapture.log(
                        "PhoneOnlineDem",
                        "event=hillshade enabled=$currentEnabled opacity=$currentOpacity " +
                            "generation=${runtime.generation.renderer}",
                    )
                }.onFailure {
                    PhoneDebugCapture.log("PhoneOnlineDem", "event=hillshade_failure category=style_update")
                }
        }
    }
}

@Composable
private fun synchronizeOnlineRasterOpacity(
    runtime: MapRuntime,
    opacity: Float,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, opacity) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            currentRuntime.basemapOpacity?.let { basemapOpacity ->
                basemapOpacity.apply(opacity)
                currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.BASEMAP_OPACITY)
            }
        }
    }
}

@Composable
private fun synchronizeGpxOverlay(
    runtime: MapRuntime,
    overlayState: GpxOverlayState,
    hasFittedGpxOverlay: Boolean,
    fitRequest: GpxFitRequest,
    callbacks: GpxFitCallbacks,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOverlayState by rememberUpdatedState(overlayState)
    val currentHasFittedGpxOverlay by rememberUpdatedState(hasFittedGpxOverlay)
    val currentFitRequest by rememberUpdatedState(fitRequest)
    val currentOnOverlayFitted by rememberUpdatedState(callbacks.onFitted)
    val currentOnCameraInput by rememberUpdatedState(callbacks.onCameraInput)

    LaunchedEffect(
        runtime.map,
        runtime.mapView,
        runtime.generation.styleReplayKey,
        overlayState.overlays,
        overlayState.isVisible,
        overlayState.settings,
        fitRequest,
    ) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { activeMap, activeMapView, style ->
            val latestOverlayState = currentOverlayState
            style.renderGpxOverlays(
                overlays = latestOverlayState.overlays,
                isVisible = latestOverlayState.isVisible,
                settings = latestOverlayState.settings,
            )
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.GPX)
            if (
                fitRequest.isRequested &&
                fitRequest.segments.isNotEmpty() &&
                phoneMapGpxFitIsStillEligible(
                    rendererIsCurrent = runtime.isCurrentIn(currentRuntime),
                    fitOwner = fitRequest.isOwner,
                    alreadyFitted = currentHasFittedGpxOverlay,
                )
            ) {
                activeMap.fitGpxTrackBounds(
                    mapView = activeMapView,
                    segments = fitRequest.segments,
                    isCurrent = {
                        phoneMapGpxFitIsStillEligible(
                            rendererIsCurrent = runtime.isCurrentIn(currentRuntime),
                            fitOwner = currentFitRequest.isOwner && currentFitRequest.isRequested,
                            alreadyFitted = currentHasFittedGpxOverlay,
                        ) &&
                            currentFitRequest.segments == fitRequest.segments
                    },
                    onFitted = currentOnOverlayFitted,
                    onCameraInput = currentOnCameraInput,
                )
            }
        }
    }
}

@Composable
private fun synchronizeRouteAnalysisOverlay(
    runtime: MapRuntime,
    analysis: PhoneMapRouteAnalysis?,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, analysis) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.renderRouteAnalysisMarkers(analysis)
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.ROUTE_ANALYSIS)
        }
    }
}

@Composable
private fun synchronizePointSelectionOverlay(
    runtime: MapRuntime,
    markers: List<PhoneMapPointSelectionMarker>,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, markers) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, view, style ->
            style.renderPointSelectionMarkers(markers, view.resources.phoneMapMeasurementPalette())
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.SELECTION)
        }
    }
}

@Composable
private fun synchronizeDistanceMeasurementOverlay(
    runtime: MapRuntime,
    measurement: PhoneMapDistanceMeasurement?,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, measurement) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, view, style ->
            style.renderDistanceMeasurement(measurement, view.resources.phoneMapMeasurementPalette())
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.DISTANCE)
        }
    }
}

@Composable
@Suppress("LongParameterList") // The Android map surface callbacks intentionally stay explicit.
private fun mapSurface(
    mapMode: PhoneMapMode,
    initialCamera: PhoneMapCameraSnapshot,
    onlineSource: PhoneOnlineMapSource,
    onlineProvider: OnlineMapProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
    additionalAttribution: String? = null,
    surfaceMode: PhoneMapLibreSurfaceMode,
    isInteractive: Boolean = true,
    isVisible: Boolean = true,
    isMeasurementEnabled: () -> Boolean = { true },
    onMapTap: (PhoneMapCoordinate) -> Unit,
    onMapLongPress: (PhoneMapCoordinate) -> Unit,
    onTwoFingerTap: (PhoneMapCoordinate, PhoneMapCoordinate) -> Unit,
    onMeasurementPointMoved: (Int, PhoneMapCoordinate) -> Unit = { _, _ -> },
    onMeasurementDragChanged: (Int?) -> Unit = {},
    distanceMeasurement: PhoneMapDistanceMeasurement? = null,
    onMapViewCreated: (MapView) -> Long,
    currentGeneration: () -> Long,
    onStyleReplacementRequested: (
        PhoneMapLibreRendererRef,
        PhoneOnlineMapSource,
        OnlineMapProvider,
    ) -> Long?,
    isRendererCurrent: (PhoneMapLibreRendererRef) -> Boolean,
    onMapReady: (MapView, MapLibreMap) -> Unit,
    onStyleReady: (Long, MapView, MapLibreMap) -> Unit,
    onRendererFailure: (PhoneMapLibreRenderFailure) -> Unit,
    onRendererRecovered: (PhoneMapLibreRendererRef, PhoneMapLibreErrorCategory) -> Unit,
    modifier: Modifier = Modifier.fillMaxSize(),
) {
    val latest =
        rememberUpdatedState(
            PhoneMapViewLatestState(
                mapMode,
                distanceMeasurement,
                isMeasurementEnabled,
                PhoneMapViewGestures(
                    onTwoFingerTap,
                    onMeasurementPointMoved,
                    onMeasurementDragChanged,
                    onMapTap,
                    onMapLongPress,
                ),
                PhoneMapViewRendererCallbacks(
                    isRendererCurrent,
                    onStyleReplacementRequested,
                    onRendererFailure,
                    onRendererRecovered,
                ),
            ),
        )
    val callbacks =
        PhoneMapViewCallbacks(
            onTwoFingerTap = { first, second -> latest.value.gestures.onTwoFingerTap(first, second) },
            onMeasurementPointMoved = { i, p -> latest.value.gestures.onMeasurementPointMoved(i, p) },
            onMeasurementDragChanged = { latest.value.gestures.onMeasurementDragChanged(it) },
            onMapTap = { point -> latest.value.gestures.onMapTap(point) },
            onMapLongPress = { point -> latest.value.gestures.onMapLongPress(point) },
            onCreated = onMapViewCreated,
            currentGeneration = currentGeneration,
            onStyleReplacementRequested = { r, s, p ->
                latest.value.rendererCallbacks.onStyleReplacementRequested(r, s, p)
            },
            isRendererCurrent = { renderer -> latest.value.rendererCallbacks.isCurrent(renderer) },
            onMapReady = onMapReady,
            onStyleReady = onStyleReady,
            onRendererFailure = { failure -> latest.value.rendererCallbacks.onFailure(failure) },
            onRendererRecovered = { r, c -> latest.value.rendererCallbacks.onRecovered(r, c) },
        )
    mapSurfaceAndroidView(
        initialCamera = initialCamera,
        style = PhoneMapLibreStyleKey(onlineSource, onlineProvider, additionalAttribution),
        surfaceMode = surfaceMode,
        isInteractive = isInteractive,
        isVisible = isVisible,
        latest = latest,
        callbacks = callbacks,
        modifier = modifier,
    )
}

@Composable
@Suppress("LongParameterList")
private fun mapSurfaceAndroidView(
    initialCamera: PhoneMapCameraSnapshot,
    style: PhoneMapLibreStyleKey,
    surfaceMode: PhoneMapLibreSurfaceMode,
    isInteractive: Boolean,
    isVisible: Boolean,
    latest: State<PhoneMapViewLatestState>,
    callbacks: PhoneMapViewCallbacks,
    modifier: Modifier,
) {
    val viewport = LocalPhoneMapVisibleArea.current
    key(surfaceMode) {
        var createdView by remember { mutableStateOf<MapView?>(null) }
        LaunchedEffect(createdView, viewport) {
            val view = createdView ?: return@LaunchedEffect
            snapshotFlow { viewport.bottomInsetPx }.collect { inset ->
                (view.tag as? PhoneMapLibreViewSession)?.updateVisibleBottomInset(inset)
            }
        }
        AndroidView(
            factory = { viewContext ->
                createMapView(
                    context = viewContext,
                    initialCamera = initialCamera,
                    onlineSource = style.source,
                    onlineProvider = style.provider,
                    additionalAttribution = style.additionalAttribution,
                    surfaceMode = surfaceMode,
                    distanceMeasurement = { latest.value.distanceMeasurement },
                    isMeasurementEnabled = { latest.value.isMeasurementEnabled() },
                    mapMode = { latest.value.mapMode },
                    callbacks = callbacks,
                ).apply {
                    setPhoneMapSurfaceVisible(isVisible) { phoneMapLibreSurfaceDiagnosticDetail() }
                    isEnabled = isInteractive
                    isClickable = isInteractive
                    isLongClickable = isInteractive
                    createdView = this
                }
            },
            update = { mapView ->
                mapView.updateMapSurface(
                    isVisible = isVisible,
                    isInteractive = isInteractive,
                    style = style,
                    initialCamera = initialCamera,
                )
            },
            modifier = modifier.phoneMapFullHeightRenderer(viewport),
        )
    }
}

private fun MapView.phoneMapLibreSurfaceDiagnosticDetail(): String {
    val identity = (tag as? PhoneMapLibreViewSession)?.renderer?.identity ?: return "surface=online renderer=pending"
    return "surface=online role=${identity.role.name.lowercase()} renderer=${identity.rendererId} " +
        "generation=${identity.generation} provider=${identity.providerId}"
}

private fun MapView.updateMapSurface(
    isVisible: Boolean,
    isInteractive: Boolean,
    style: PhoneMapLibreStyleKey,
    initialCamera: PhoneMapCameraSnapshot,
) {
    val session = tag as? PhoneMapLibreViewSession
    val wasInteractive = isEnabled && visibility == View.VISIBLE
    if (wasInteractive && (!isInteractive || !isVisible)) {
        session?.resetMeasurementGesture()
    }
    setPhoneMapSurfaceVisible(isVisible) { phoneMapLibreSurfaceDiagnosticDetail() }
    isEnabled = isInteractive
    isClickable = isInteractive
    isLongClickable = isInteractive
    session?.updateStyle(style, initialCamera)
}

@Composable
@Suppress("LongMethod", "LongParameterList") // Controls are one compact UI cluster; wrappers add no state boundary.
private fun mapControls(
    onOpenMenu: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    camera: PhoneMapCameraSnapshot,
    compassHeadingDegrees: Float?,
    mapMode: PhoneMapMode,
    mapSettings: PhoneMapSettings,
    onCycleMapMode: () -> Unit,
    onToggleAutoRecenter: () -> Unit,
    northIndicatorVisible: Boolean,
    showModeControl: Boolean,
    toolbarVisible: Boolean,
    onModeButtonBounds: (Rect?) -> Unit = {},
    tiltControl: PhoneWorldWindTiltControl? = null,
    zoomHold: PhoneMapZoomHold? = null,
    gpsRingState: PhoneGpsRingState = PhoneGpsRingState.GOOD,
) {
    val toolbarHeight = if (toolbarVisible) LocalMapToolbarHeight.current else 0.dp
    Box(modifier = Modifier.fillMaxSize()) {
        if (mapSettings.showTimeOnMap && mapSettings.showsInFullscreen(PhoneFullscreenControl.TIME, !toolbarVisible)) {
            phoneMapClock(
                use24Hour = mapSettings.mapTime24Hour,
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 16.dp, bottom = toolbarHeight + 12.dp),
            )
        }
        if (mapSettings.showsInFullscreen(PhoneFullscreenControl.MENU, !toolbarVisible)) {
            FilledTonalIconButton(
                onClick = onOpenMenu,
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(16.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = stringResource(R.string.menu_open_content_description),
                )
            }
        }
        Column(
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(
                        end = 16.dp,
                        top = 16.dp,
                    ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (northIndicatorVisible && mapSettings.showsInFullscreen(PhoneFullscreenControl.NORTH, !toolbarVisible)) {
                phoneMapNorthIndicator(
                    mapBearingDegrees = camera.bearingDegrees,
                    compassHeadingDegrees = compassHeadingDegrees,
                    mapMode = mapMode,
                )
            }
            val showZoom = mapSettings.showsInFullscreen(PhoneFullscreenControl.ZOOM, !toolbarVisible)
            if (showZoom && mapSettings.zoomButtonsMode != PhoneMapZoomButtonsMode.HIDE_BOTH) {
                // Lowers the zoom pair so + sits just below where − used to be (80dp further down).
                Spacer(Modifier.height(120.dp))
            }
            if (showZoom) {
                phoneMapZoomButtons(
                    settings = mapSettings,
                    onZoomIn = onZoomIn,
                    onZoomOut = onZoomOut,
                    tilt = tiltControl,
                    zoomHold = zoomHold,
                )
            }
        }

        if (showModeControl && mapSettings.showsInFullscreen(PhoneFullscreenControl.MODE, !toolbarVisible)) {
            DisposableEffect(Unit) { onDispose { onModeButtonBounds(null) } }
            PhoneMapModeButton(
                mode = mapMode,
                onClick = onCycleMapMode,
                autoRecenterEnabled = mapSettings.autoRecenterEnabled,
                onToggleAutoRecenter = onToggleAutoRecenter,
                gpsRingState = gpsRingState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = toolbarHeight + 8.dp)
                        .onGloballyPositioned { coordinates -> onModeButtonBounds(coordinates.boundsInRoot()) },
            )
        }
    }
}

@Composable
private fun phoneMapNorthIndicator(
    mapBearingDegrees: Float,
    compassHeadingDegrees: Float?,
    mapMode: PhoneMapMode,
) {
    val northBearing =
        if (mapMode.orientation == PhoneMapOrientation.NORTH_UP && mapMode.manualBearingDegrees == null) {
            compassHeadingDegrees ?: mapBearingDegrees
        } else {
            mapBearingDegrees
        }
    Image(
        painter = painterResource(R.drawable.map_north_indicator),
        contentDescription = stringResource(R.string.map_north_indicator_content_description),
        modifier =
            Modifier
                .size(48.dp)
                .rotate(phoneMapNorthIndicatorRotationDegrees(northBearing)),
    )
}

@Composable
@Suppress("LongParameterList") // This small HUD helper receives the already-resolved map inputs explicitly.
private fun BoxScope.phoneMapLiveMetrics(
    location: PhoneMapLocation?,
    elevationMeters: Double?,
    position: PhoneMapLiveMetricsPosition?,
    mapMode: PhoneMapMode,
    mapSettings: PhoneMapSettings,
    isMetric: Boolean,
) {
    val hiddenByFullscreen =
        !mapSettings.showsInFullscreen(PhoneFullscreenControl.METRICS, LocalMapFullscreenActive.current)
    if (hiddenByFullscreen || !mapMode.isDetachedFromLocation || position == null) return
    val liveDistance =
        if (mapSettings.liveDistanceEnabled) {
            phoneMapLiveDistanceMeters(
                position = position,
                fallbackOrigin = location?.let { user -> PhoneMapCoordinate(user.latitude, user.longitude) },
            )
        } else {
            null
        }
    val liveElevationEnabled = mapSettings.liveElevationEnabled
    val liveDistanceEnabled = mapSettings.liveDistanceEnabled
    if (!liveElevationEnabled && !liveDistanceEnabled) return

    if (liveDistanceEnabled) phoneMapLiveDistanceGuide(position)
    PhoneMapLiveMetricChips(
        elevation = formatPhoneMapElevation(elevationMeters ?: Double.NaN, isMetric).takeIf { liveElevationEnabled },
        distance = liveDistance?.let { formatPhoneMapMeasuredDistance(it, isMetric) },
        elevationLabel = stringResource(R.string.map_popup_stat_elevation),
        distanceLabel = stringResource(R.string.map_popup_stat_distance),
    )
}

@Composable
private fun BoxScope.phoneMapLiveDistanceGuide(position: PhoneMapLiveMetricsPosition) {
    val density = LocalDensity.current
    val reticleStroke = with(density) { 2.dp.toPx() }
    Canvas(modifier = Modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        position.userScreenPoint?.let { userPoint ->
            drawLine(
                color = Color(0xFF8B5CF6).copy(alpha = 0.9f),
                start = Offset(userPoint.x, userPoint.y),
                end = center,
                strokeWidth = reticleStroke,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
            )
        }
    }
}

@Suppress(
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
) // Renderer construction keeps SDK callbacks and gesture ownership in one lifecycle boundary.
private fun createMapView(
    context: Context,
    initialCamera: PhoneMapCameraSnapshot,
    onlineSource: PhoneOnlineMapSource,
    onlineProvider: OnlineMapProvider,
    additionalAttribution: String?,
    surfaceMode: PhoneMapLibreSurfaceMode,
    distanceMeasurement: () -> PhoneMapDistanceMeasurement?,
    isMeasurementEnabled: () -> Boolean,
    mapMode: () -> PhoneMapMode,
    callbacks: PhoneMapViewCallbacks,
): MapView {
    ensureMapLibreConfigured(context)
    var mapForProjection: MapLibreMap? = null
    val role =
        if (surfaceMode == PhoneMapLibreSurfaceMode.COMPARISON) {
            PhoneMapLibreRendererRole.COMPARISON
        } else {
            PhoneMapLibreRendererRole.BASE
        }
    val previousGeneration = callbacks.currentGeneration()
    val candidateGeneration = previousGeneration + 1L

    fun logBoundary(
        event: String,
        generation: Long,
        mapView: MapView? = null,
        detail: String? = null,
        oldGeneration: Long? = generation,
        providerId: String = onlineProvider.id,
    ) {
        PhoneMapLibreRenderBoundary(
            context = context,
            role = role,
            transition =
                PhoneMapLibreRendererTransition(
                    oldGeneration = oldGeneration,
                    newGeneration = generation,
                    oldProviderId = providerId,
                    newProviderId = providerId,
                ),
            mapView = mapView,
            detail = detail,
        ).log(event)
    }
    logBoundary(
        event = "mapview_constructor_begin",
        generation = candidateGeneration,
        detail = "previousRendererGeneration=$previousGeneration",
        oldGeneration = previousGeneration,
    )
    var constructedMapView: MapView? = null
    try {
        constructedMapView =
            if (phoneMapLibreSurfaceUsesTexture(surfaceMode)) {
                MapView(
                    context,
                    MapLibreMapOptions
                        .createFromAttributes(context)
                        .textureMode(true)
                        .translucentTextureSurface(true),
                )
            } else {
                MapView(context)
            }
    } finally {
        logBoundary(
            event = "mapview_constructor_complete",
            generation = candidateGeneration,
            mapView = constructedMapView,
            detail = "success=${constructedMapView != null}",
            oldGeneration = previousGeneration,
        )
    }
    val mapView = checkNotNull(constructedMapView)
    if (surfaceMode == PhoneMapLibreSurfaceMode.COMPARISON) {
        PhoneDebugCapture.log(
            PHONE_MAP_LIBRE_DIAGNOSTICS_TAG,
            "event=comparison_renderer_created comparison_maplibre_surface=texture source=${onlineProvider.id}",
        )
    }
    return mapView.also { mapView ->
        var suppressNextMapTap = false
        var activeRenderer: PhoneMapLibreRendererRef? = null

        fun isActiveRenderer(): Boolean = activeRenderer?.let { callbacks.isRendererCurrent(it) } == true

        fun publishTwoFingerMeasurement(
            firstX: Float,
            firstY: Float,
            secondX: Float,
            secondY: Float,
        ) {
            if (!isActiveRenderer()) return
            mapForProjection?.let { map ->
                runCatching {
                    val first = map.projection.fromScreenLocation(PointF(firstX, firstY))
                    val second = map.projection.fromScreenLocation(PointF(secondX, secondY))
                    callbacks.onTwoFingerTap(
                        PhoneMapCoordinate(first.latitude, first.longitude),
                        PhoneMapCoordinate(second.latitude, second.longitude),
                    )
                }
            }
        }

        fun measurementHandleAt(
            x: Float,
            y: Float,
        ): Int? =
            if (!isActiveRenderer()) {
                null
            } else {
                mapForProjection?.let { map ->
                    distanceMeasurement()?.let { measurement ->
                        fun screenPoint(point: PhoneMapCoordinate): PhoneMapScreenPoint? =
                            runCatching {
                                map.projection.toScreenLocation(LatLng(point.latitude, point.longitude))
                            }.getOrNull()?.let { value -> PhoneMapScreenPoint(value.x, value.y) }
                        phoneMapMeasurementHandleIndex(
                            first = screenPoint(measurement.first),
                            second = screenPoint(measurement.second),
                            x = x,
                            y = y,
                            maxDistancePx = 36f * context.resources.displayMetrics.density,
                        )
                    }
                }
            }

        fun publishMeasurementPointMove(
            index: Int,
            x: Float,
            y: Float,
        ) {
            if (!isActiveRenderer()) return
            mapForProjection?.let { map ->
                runCatching {
                    val point = map.projection.fromScreenLocation(PointF(x, y))
                    callbacks.onMeasurementPointMoved(
                        index,
                        PhoneMapCoordinate(point.latitude, point.longitude),
                    )
                }
            }
        }

        val longPressDetector =
            phoneMapLongPressDetector(context) { x, y ->
                if (!isActiveRenderer()) return@phoneMapLongPressDetector
                mapForProjection?.let { map ->
                    runCatching {
                        map.projection.fromScreenLocation(PointF(x, y))
                    }.onSuccess { point ->
                        callbacks.onMapLongPress(PhoneMapCoordinate(point.latitude, point.longitude))
                    }
                }
            }
        val twoFingerTapDetector =
            PhoneTwoFingerTapDetector(
                context = context,
                onTwoFingerTap = ::publishTwoFingerMeasurement,
                onTwoFingerMove = ::publishTwoFingerMeasurement,
                measurementHandleAt = ::measurementHandleAt,
                onMeasurementPointMove = ::publishMeasurementPointMove,
                isMeasurementEnabled = {
                    val gestures = mapForProjection?.gesturesManager
                    isActiveRenderer() &&
                        isMeasurementEnabled() &&
                        gestures?.standardScaleGestureDetector?.isInProgress != true &&
                        gestures?.rotateGestureDetector?.isInProgress != true
                },
                onMeasurementGestureStart = {
                    mapView.cancelPhoneMapNativeGesture()
                    longPressDetector.cancelPhoneMapLongPress()
                },
                onMeasurementPointDragStart = { callbacks.onMeasurementDragChanged(it) },
                onMeasurementPointDragEnd = { cancelled ->
                    callbacks.onMeasurementDragChanged(null)
                    if (!cancelled) suppressNextMapTap = true
                },
            )
        val centeredGestures = PhoneOnlineCenteredGestures(mapView, { mapForProjection }, mapMode)
        mapView.setOnTouchListener { _, event ->
            if (!isActiveRenderer()) return@setOnTouchListener false
            if (event.actionMasked == MotionEvent.ACTION_DOWN) suppressNextMapTap = false
            centeredGestures.onTouch(event)
            val measurementOwnsGesture = twoFingerTapDetector.onTouchEvent(event)
            if (measurementOwnsGesture) return@setOnTouchListener true
            if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                longPressDetector.cancelPhoneMapLongPress(event)
            }
            if (event.pointerCount == 1) {
                longPressDetector.onTouchEvent(event)
            }
            false
        }
        mapView.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) = Unit

                override fun onViewDetachedFromWindow(view: View) {
                    centeredGestures.reset()
                    twoFingerTapDetector.reset()
                    longPressDetector.cancelPhoneMapLongPress()
                }
            },
        )
        val generation = callbacks.onCreated(mapView)
        val rendererIdentity =
            PhoneMapLibreRenderDiagnostics.rendererCreated(
                role = role,
                generation = generation,
                source = onlineSource,
                providerId = onlineProvider.id,
                boundary =
                    PhoneMapLibreRenderBoundary(
                        context = context,
                        role = role,
                        transition =
                            PhoneMapLibreRendererTransition(
                                oldGeneration = previousGeneration,
                                newGeneration = generation,
                                oldProviderId = null,
                                newProviderId = onlineProvider.id,
                            ),
                        mapView = mapView,
                    ),
            )
        val renderer = PhoneMapLibreRendererRef(rendererIdentity, generation, mapView, onlineSource, onlineProvider.id)
        activeRenderer = renderer
        var removeRendererListeners: () -> Unit = {}

        fun installRendererListeners(listenerRenderer: PhoneMapLibreRendererRef): () -> Unit {
            val mapLoadFailureListener =
                MapView.OnDidFailLoadingMapListener {
                    if (callbacks.isRendererCurrent(listenerRenderer)) {
                        PhoneMapLibreRenderDiagnostics.failure(
                            listenerRenderer.identity,
                            PhoneMapLibreErrorCategory.MAP_LOAD,
                        )
                        callbacks.onRendererFailure(
                            PhoneMapLibreRenderFailure(listenerRenderer, PhoneMapLibreErrorCategory.MAP_LOAD),
                        )
                    }
                }
            val renderFailureListener =
                MapView.OnRenderErrorListener {
                    if (callbacks.isRendererCurrent(listenerRenderer)) {
                        PhoneMapLibreRenderDiagnostics.failure(
                            listenerRenderer.identity,
                            PhoneMapLibreErrorCategory.RENDER,
                        )
                        callbacks.onRendererFailure(
                            PhoneMapLibreRenderFailure(listenerRenderer, PhoneMapLibreErrorCategory.RENDER),
                        )
                    }
                }
            val renderFrameFinishedListener =
                MapView.OnDidFinishRenderingMapListener { fullyRendered ->
                    if (callbacks.isRendererCurrent(listenerRenderer)) {
                        PhoneMapLibreRenderDiagnostics.renderFrameFinished(listenerRenderer.identity, fullyRendered)
                        if (fullyRendered) {
                            callbacks.onRendererRecovered(listenerRenderer, PhoneMapLibreErrorCategory.RENDER)
                        }
                    }
                }
            val tileActionListener =
                MapView.OnTileActionListener { operation, _, _, _, _, _, _ ->
                    if (
                        operation == org.maplibre.android.tile.TileOperation.Error &&
                        callbacks.isRendererCurrent(listenerRenderer)
                    ) {
                        PhoneMapLibreRenderDiagnostics.resourceFailure(
                            listenerRenderer.identity,
                            PhoneMapLibreResourceFailureKind.TILE,
                        )
                    }
                }
            val glyphsErrorListener =
                MapView.OnGlyphsErrorListener { _, _, _ ->
                    if (callbacks.isRendererCurrent(listenerRenderer)) {
                        PhoneMapLibreRenderDiagnostics.resourceFailure(
                            listenerRenderer.identity,
                            PhoneMapLibreResourceFailureKind.GLYPHS,
                        )
                    }
                }
            val spriteErrorListener =
                MapView.OnSpriteErrorListener { _, _ ->
                    if (callbacks.isRendererCurrent(listenerRenderer)) {
                        PhoneMapLibreRenderDiagnostics.resourceFailure(
                            listenerRenderer.identity,
                            PhoneMapLibreResourceFailureKind.SPRITE,
                        )
                    }
                }
            mapView.addOnDidFailLoadingMapListener(mapLoadFailureListener)
            mapView.addOnRenderErrorListener(renderFailureListener)
            mapView.addOnDidFinishRenderingMapListener(renderFrameFinishedListener)
            mapView.addOnTileActionListener(tileActionListener)
            mapView.addOnGlyphsErrorListener(glyphsErrorListener)
            mapView.addOnSpriteErrorListener(spriteErrorListener)
            return {
                mapView.removeOnDidFailLoadingMapListener(mapLoadFailureListener)
                mapView.removeOnRenderErrorListener(renderFailureListener)
                mapView.removeOnDidFinishRenderingMapListener(renderFrameFinishedListener)
                mapView.removeOnTileActionListener(tileActionListener)
                mapView.removeOnGlyphsErrorListener(glyphsErrorListener)
                mapView.removeOnSpriteErrorListener(spriteErrorListener)
            }
        }
        removeRendererListeners = installRendererListeners(renderer)
        val cleanup =
            PhoneMapTouchDetectorCleanup(
                twoFingerTapDetector = twoFingerTapDetector,
                longPressDetector = longPressDetector,
                onDispose = { removeRendererListeners() },
            )
        val session =
            PhoneMapLibreViewSession(
                initialRenderer = renderer,
                cleanup = cleanup,
                callbacks = callbacks,
                onRendererChanged = { updatedRenderer ->
                    activeRenderer = updatedRenderer
                    removeRendererListeners()
                    removeRendererListeners = installRendererListeners(updatedRenderer)
                },
                initialStyle = PhoneMapLibreStyleKey(onlineSource, onlineProvider, additionalAttribution),
                initialCamera = initialCamera,
            )
        mapView.tag = session
        logBoundary("mapview_on_create_begin", generation, mapView)
        var onCreateSucceeded = false
        try {
            mapView.onCreate(null)
            onCreateSucceeded = true
        } finally {
            logBoundary(
                event = "mapview_on_create_complete",
                generation = renderer.generation,
                mapView = mapView,
                detail = "success=$onCreateSucceeded",
            )
        }
        logBoundary("get_map_async_requested", generation, mapView)
        mapView.getMapAsync { map ->
            val callbackRenderer = activeRenderer
            logBoundary(
                event = "get_map_async_callback",
                generation = callbackRenderer.generation,
                mapView = mapView,
                detail = "destroyed=${mapView.isDestroyed}",
                providerId = callbackRenderer.providerId,
            )
            if (mapView.isDestroyed) return@getMapAsync
            mapForProjection = map
            map.uiSettings.setCompassEnabled(false)
            map.uiSettings.setTiltGesturesEnabled(false)
            session.mapReady(map)
            map.addOnMapClickListener { point ->
                if (isActiveRenderer()) {
                    if (suppressNextMapTap) {
                        suppressNextMapTap = false
                    } else {
                        callbacks.onMapTap(PhoneMapCoordinate(point.latitude, point.longitude))
                    }
                }
                false
            }
        }
    }
}

/** Keeps MapLibre's ordered lifecycle callbacks together rather than splitting the state machine. */
@Suppress("CyclomaticComplexMethod", "DEPRECATION", "OVERRIDE_DEPRECATION")
@Composable
internal fun mapViewLifecycle(
    mapView: MapView?,
    onMapViewDestroyed: (MapView) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val applicationContext = LocalContext.current.applicationContext
    val currentOnMapViewDestroyed by rememberUpdatedState(onMapViewDestroyed)

    DisposableEffect(mapView, lifecycleOwner, applicationContext) {
        if (mapView == null) {
            return@DisposableEffect onDispose {}
        }

        var started = false
        var resumed = false
        var destroyed = false

        fun start() {
            if (!destroyed && !started) {
                mapView.onStart()
                started = true
            }
        }

        fun resume() {
            if (!destroyed && !resumed) {
                mapView.onResume()
                resumed = true
            }
        }

        fun pause() {
            if (!destroyed && resumed) {
                mapView.onPause()
                resumed = false
            }
        }

        fun stop() {
            if (!destroyed && started) {
                mapView.onStop()
                started = false
            }
        }

        fun destroy() {
            if (!destroyed) {
                val session = mapView.tag as? PhoneMapLibreViewSession
                session?.rendererDisposalBegin("map_view_destroyed")
                currentOnMapViewDestroyed(mapView)
                session?.disposeListeners()
                mapView.tag = null
                pause()
                stop()
                try {
                    mapView.onDestroy()
                } finally {
                    destroyed = true
                    session?.rendererDisposalComplete("map_view_destroyed")
                }
            }
        }

        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> start()
                    Lifecycle.Event.ON_RESUME -> resume()
                    Lifecycle.Event.ON_PAUSE -> pause()
                    Lifecycle.Event.ON_STOP -> stop()
                    Lifecycle.Event.ON_DESTROY -> destroy()
                    else -> Unit
                }
            }
        val memoryCallbacks =
            object : ComponentCallbacks2 {
                override fun onConfigurationChanged(newConfig: Configuration) = Unit

                override fun onLowMemory() {
                    if (!destroyed) {
                        mapView.onLowMemory()
                    }
                }

                override fun onTrimMemory(level: Int) {
                    if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                        onLowMemory()
                    }
                }
            }

        lifecycleOwner.lifecycle.addObserver(observer)
        applicationContext.registerComponentCallbacks(memoryCallbacks)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            start()
        }
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            resume()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            applicationContext.unregisterComponentCallbacks(memoryCallbacks)
            destroy()
        }
    }
}

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
@SuppressLint("MissingPermission")
private fun MapLibreMap.enableLocationPuck(
    style: Style,
    context: Context,
    compassSource: PhoneCompassSensorSource,
    compassRenderable: Boolean,
    compassConeRenderable: Boolean,
    locationFresh: Boolean,
    mapSettings: PhoneMapSettings,
) {
    val locationComponent = locationComponent
    if (!locationComponent.isLocationComponentActivated) {
        locationComponent.activateLocationComponent(
            LocationComponentActivationOptions
                .builder(context.applicationContext, style)
                .useDefaultLocationEngine(false)
                .build(),
        )
    }
    locationComponent.isLocationComponentEnabled = true
    locationComponent.cameraMode = CameraMode.NONE
    locationComponent.compassEngine = compassSource
    locationComponent.renderMode = if (compassRenderable) RenderMode.COMPASS else RenderMode.NORMAL
    locationComponent.applyStyle(
        locationComponent.getLocationComponentOptions().withPhoneLocationMarker(
            settings = mapSettings,
            compassRenderable = compassRenderable,
            locationFresh = locationFresh,
            compassConeRenderable = compassConeRenderable,
        ),
    )
}

private fun MapLibreMap.disableLocationPuck() {
    try {
        locationComponent.setLocationComponentEnabled(false)
    } catch (_: SecurityException) {
        PhoneDebugCapture.log("PhoneMapLocation", "event=puck_disable_failed category=permission")
    }
    locationComponent.setLocationEngine(null)
    locationComponent.setCompassEngine(null)
}

@Composable
private fun rememberPhoneMapMarkerTrustNow(
    mapActive: Boolean,
    location: PhoneMapLocation?,
    expectedGpsIntervalMillis: Long,
    compassSampleElapsedRealtimeMillis: Long?,
): Long {
    var nowElapsedRealtimeMillis by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(mapActive, location, expectedGpsIntervalMillis, compassSampleElapsedRealtimeMillis) {
        nowElapsedRealtimeMillis = SystemClock.elapsedRealtime()
        if (!mapActive) return@LaunchedEffect
        while (true) {
            val now = SystemClock.elapsedRealtime()
            val nextStaleAtMillis =
                listOfNotNull(
                    location
                        ?.fixElapsedRealtimeMillis
                        ?.takeIf { it > 0L }
                        ?.plus(phoneMapMarkerFreshnessMaxAgeMillis(expectedGpsIntervalMillis) + 1L),
                    compassSampleElapsedRealtimeMillis
                        ?.takeIf { it > 0L }
                        ?.plus(PHONE_COMPASS_TRUST_FRESHNESS_MAX_AGE_MILLIS + 1L),
                ).filter { it > now }.minOrNull() ?: return@LaunchedEffect
            delay((nextStaleAtMillis - now).coerceAtLeast(1L))
            nowElapsedRealtimeMillis = SystemClock.elapsedRealtime()
        }
    }
    return nowElapsedRealtimeMillis
}

/**
 * Camera target for [command]: [target] itself, or for a visible-centre command the target that puts it mid-way
 * up the visible map, above the command's bar inset, while the marker-anchor padding keeps the camera centre lower.
 */
@Suppress("DEPRECATION") // Reads the same immediate padding applyPhoneMapMarkerAnchor sets.
private fun MapLibreMap.commandTarget(
    command: PhoneMapCameraCommand,
    target: LatLng,
    zoom: Double,
    mapView: MapView?,
): LatLng {
    val extraBottomInsetPx = command.visibleCenterBottomInsetPx
    val rendererHeightPx = height.toInt()
    if (extraBottomInsetPx == null || rendererHeightPx <= 0) return target
    val cameraPadding = padding
    val centerYPx = (cameraPadding[1] + rendererHeightPx - cameraPadding[3]) / 2.0
    // Ground scale at the current zoom, per screen pixel, then at the zoom the command applies.
    val metersPerPixel =
        projection.getMetersPerPixelAtLatitude(target.latitude) / (mapView?.pixelRatio?.toDouble() ?: 1.0) *
            2.0.pow(cameraPosition.zoom - zoom)
    val center =
        phoneMapCenterShowingTargetAt(
            target = PhoneMapCoordinate(target.latitude, target.longitude),
            bearingDegrees = cameraPosition.bearing.toFloat(),
            metersPerPixel = metersPerPixel,
            centerYPx = centerYPx,
            targetYPx =
                phoneMapVisibleCenterYPx(rendererHeightPx, phoneMapVisibleBottomInsetPx + extraBottomInsetPx)
                    .toDouble(),
        )
    return LatLng(center.latitude, center.longitude)
}

// MapLibre's replacement moves padding into camera updates; this keeps the validated immediate inset.
@Suppress("DEPRECATION")
private fun MapLibreMap.applyPhoneMapMarkerAnchor(anchor: PhoneMapMarkerAnchor): Boolean {
    phoneMapLastMarkerAnchor = anchor
    val rendererHeightPx = height.toInt()
    if (rendererHeightPx <= 0) return false
    // Below a docked panel the full-height map is padded down to the visible area.
    val bottomPadding = phoneMapVisibleBottomInsetPx.coerceIn(0, rendererHeightPx - 1)
    val heightPx = phoneMapVisibleHeightPx(rendererHeightPx, bottomPadding)
    val topPadding =
        if (anchor == PhoneMapMarkerAnchor.LOWER) {
            (heightPx * 0.64f).toInt()
        } else {
            0
        }
    val currentPadding = padding
    val paddingNeedsUpdate =
        currentPadding[0] != 0 ||
            currentPadding[1] != topPadding ||
            currentPadding[2] != 0 ||
            currentPadding[3] != bottomPadding
    if (paddingNeedsUpdate) {
        setPadding(0, topPadding, 0, bottomPadding)
    }
    return paddingNeedsUpdate
}

private fun MapLibreMap.applyCompassCamera(
    location: PhoneMapLocation?,
    follow: PhoneMapFollowMode,
    compassPresentation: PhoneMapCompassPresentation,
    preserveGestureBearing: Boolean = false,
    onCameraInput: () -> Unit,
) {
    if (follow == PhoneMapFollowMode.FREE) return
    val current = cameraPosition
    val next =
        CameraPosition
            .Builder(current)
            .bearing(if (preserveGestureBearing) current.bearing else compassPresentation.mapBearingDegrees.toDouble())
            .apply {
                if (follow == PhoneMapFollowMode.FOLLOW_LOCATION && location != null) {
                    target(LatLng(location.latitude, location.longitude))
                }
            }.build()
    val targetChanged = next.target != current.target
    val zoomChanged = next.zoom != current.zoom
    val bearingChanged =
        phoneMapBearingNeedsSync(
            currentDegrees = current.bearing.toFloat(),
            targetDegrees = next.bearing.toFloat(),
        )
    if (targetChanged || zoomChanged || bearingChanged) {
        onCameraInput()
        moveCamera(CameraUpdateFactory.newCameraPosition(next))
    }
}

private fun recordOnlineGestureEvent(
    event: String,
    map: MapLibreMap,
) {
    val camera = map.cameraPosition
    PhoneDebugCapture.log(
        PHONE_MAP_LIBRE_DIAGNOSTICS_TAG,
        "event=$event bearing=${camera.bearing.toFloat()} zoom=${camera.zoom}",
    )
}

private fun recordOnlineCameraSyncSkippedIfChanged(
    previous: PhoneOnlineCameraSyncSkipKey?,
    current: PhoneOnlineCameraSyncSkipKey,
    onRecorded: (PhoneOnlineCameraSyncSkipKey) -> Unit,
) {
    if (!shouldRecordPhoneOnlineCameraSyncSkip(previous, current)) return
    PhoneDebugCapture.log(
        PHONE_MAP_LIBRE_DIAGNOSTICS_TAG,
        "event=online_camera_sync_skipped reason=${current.reason} " +
            "follow=${current.follow} orientation=${current.orientation}",
    )
    onRecorded(current)
}

private const val PHONE_MAP_LIBRE_DIAGNOSTICS_TAG = "PhoneMapLibre"

internal fun PhoneMapLocation.toAndroidLocation(): android.location.Location =
    android.location.Location("phone-map").apply {
        latitude = this@toAndroidLocation.latitude
        longitude = this@toAndroidLocation.longitude
        val metadata = this@toAndroidLocation.toAndroidLocationMetadata()
        metadata.accuracyMeters?.let(::setAccuracy)
        metadata.altitudeMeters?.let(::setAltitude)
        metadata.elapsedRealtimeNanos?.let { elapsedRealtimeNanos = it }
    }

internal fun PhoneMapCameraSnapshot.toMapLibreCameraUpdate(
    activeMap: MapLibreMap? = null,
    pixelRatio: Double = 1.0,
): CameraUpdate {
    val targetZoom =
        groundResolutionMetersPerPixel?.let { resolution ->
            activeMap?.let { map ->
                val currentResolution =
                    map.projection.getMetersPerPixelAtLatitude(latitude) / pixelRatio
                map.cameraPosition.zoom + log2(currentResolution / resolution)
            }
        } ?: zoom
    val cameraPosition =
        CameraPosition
            .Builder()
            .target(LatLng(latitude, longitude))
            .zoom(targetZoom)
            .bearing(bearingDegrees.toDouble())
            .tilt(activeMap?.cameraPosition?.tilt ?: 0.0)
            .build()
    return CameraUpdateFactory.newCameraPosition(cameraPosition)
}

private fun MapLibreMap.cameraSnapshotOrNull(pixelRatio: Double = 1.0): PhoneMapCameraSnapshot? =
    runCatching {
        val camera = cameraPosition
        val target = camera.target ?: return@runCatching null
        PhoneMapCameraSnapshot(
            latitude = target.latitude,
            longitude = target.longitude,
            zoom = camera.zoom,
            bearingDegrees = camera.bearing.toFloat(),
            groundResolutionMetersPerPixel =
                projection.getMetersPerPixelAtLatitude(target.latitude) / pixelRatio,
        )
    }.getOrNull()
