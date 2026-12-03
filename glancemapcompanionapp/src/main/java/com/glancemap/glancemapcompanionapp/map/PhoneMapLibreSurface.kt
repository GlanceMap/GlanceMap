package com.glancemap.glancemapcompanionapp.map

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.ensureMapLibreConfigured
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLibreBasemapOpacity
import com.glancemap.glancemapcompanionapp.map.maplibre.mapLibreOnlineStyle
import com.glancemap.glancemapcompanionapp.map.maplibre.prepareOnlineAttribution
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style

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

internal data class PhoneMapLibreRendererRef(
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

internal data class PhoneMapLibreRenderFailure(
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

@Suppress("TooManyFunctions") // Keep renderer callbacks and listener cleanup in their existing lifecycle boundary.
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

@Composable
@Suppress("LongParameterList") // The Android map surface callbacks intentionally stay explicit.
internal fun mapSurface(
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
