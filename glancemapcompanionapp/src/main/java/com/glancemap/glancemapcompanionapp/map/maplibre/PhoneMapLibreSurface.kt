package com.glancemap.glancemapcompanionapp.map.maplibre

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.PointF
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.PHONE_MAP_LIBRE_DIAGNOSTICS_TAG
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.panelCover
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapFullHeightRenderer
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapLibreSurfaceMode
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapLibreSurfaceUsesTexture
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.diagnostics.setPhoneMapSurfaceVisible
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapTouchDetectorCleanup
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineCenteredGestures
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneTwoFingerTapDetector
import com.glancemap.glancemapcompanionapp.map.gestures.cancelPhoneMapLongPress
import com.glancemap.glancemapcompanionapp.map.gestures.cancelPhoneMapNativeGesture
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapLongPressDetector
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLibreBasemapOpacity
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapMeasurementHandleIndex
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView

@Composable
@Suppress("LongParameterList") // The Android map surface callbacks intentionally stay explicit.
internal fun mapSurface(
    mapMode: PhoneMapMode,
    initialCamera: () -> PhoneMapCameraSnapshot,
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
    MapSurfaceAndroidView(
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
private fun MapSurfaceAndroidView(
    initialCamera: () -> PhoneMapCameraSnapshot,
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
        val shown = rememberPhoneMapLibreShownStyle(style, createdView)
        PhoneMapLibreVisibleAreaEffects(createdView, viewport)
        // The box keeps the renderer's constraints (propagateMinConstraints) and adds the slow-load indicator above it.
        Box(modifier = modifier, propagateMinConstraints = true) {
            key(shown.viewNumber) {
                AndroidView(
                    factory = { viewContext ->
                        createMapView(
                            context = viewContext,
                            // Only where a map starts: its later moves must not run this again.
                            initialCamera = Snapshot.withoutReadObservation(initialCamera),
                            onlineSource = shown.style.source,
                            onlineProvider = shown.style.provider,
                            additionalAttribution = shown.style.additionalAttribution,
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
                            style = shown.style,
                            // Only where a map starts: its later moves must not run this again.
                            initialCamera = Snapshot.withoutReadObservation(initialCamera),
                        )
                    },
                    modifier = Modifier.phoneMapFullHeightRenderer(viewport),
                )
            }
            PhoneMapLibreSlowLoadIndicator(
                mapView = createdView,
                enabled = isVisible && surfaceMode == PhoneMapLibreSurfaceMode.PRIMARY,
            )
        }
    }
}

/** Feeds what the docked or half-screen panel covers to [view] without recomposing the surface. */
@Composable
private fun PhoneMapLibreVisibleAreaEffects(
    view: MapView?,
    viewport: PhoneMapVisibleArea,
) {
    LaunchedEffect(view, viewport) {
        val activeView = view ?: return@LaunchedEffect
        snapshotFlow { viewport.panelCover }.collect { cover ->
            (activeView.tag as? PhoneMapLibreViewSession)?.updateVisibleArea(cover)
        }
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
internal fun MapViewLifecycle(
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
