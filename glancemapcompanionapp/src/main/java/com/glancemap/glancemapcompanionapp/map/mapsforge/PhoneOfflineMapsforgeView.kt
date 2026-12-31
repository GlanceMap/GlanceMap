package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapPanelCover
import com.glancemap.glancemapcompanionapp.map.camera.forMapMode
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapComparisonCameraNeedsSync
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapBearingNeedsSync
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapCompassPresentationNeedsRedraw
import com.glancemap.glancemapcompanionapp.map.compass.withMapBearing
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapOrientationMarker
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapOrientationRenderSample
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapViewportTelemetry
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapCenteredTouchSequence
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapUserRotationEcho
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneTwoFingerTapDetector
import com.glancemap.glancemapcompanionapp.map.gestures.cancelPhoneMapLongPress
import com.glancemap.glancemapcompanionapp.map.gestures.cancelPhoneMapNativeGesture
import com.glancemap.glancemapcompanionapp.map.gestures.cancelPhoneMapRotation
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapLongPressDetector
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapRotationActivationDegrees
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapRotationGestureDetector
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererDiagnostics
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRuntimeDiagnostics
import com.glancemap.glancemapcompanionapp.map.offline.ageMillis
import com.glancemap.glancemapcompanionapp.map.offline.phoneOfflineLocationFollowDecision
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.gestures.AndroidGesturesManager
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.model.common.Observer
import org.mapsforge.map.view.InputListener
import kotlin.math.abs
import kotlin.math.ln

private const val PHONE_OFFLINE_MAP_RENDER_APPLY_DELAY_MS = 16L
private const val PHONE_OFFLINE_RUNTIME_DIAGNOSTICS_INTERVAL_MS = 250L

/** Persistent Android host for one Mapsforge MapView and its delayed renderer lifecycle. */
@Suppress("TooManyFunctions", "LargeClass") // Explicit callbacks make Mapsforge ownership easy to audit.
internal class PhoneOfflineMapsforgeView(
    context: Context,
    transparentBackground: Boolean,
    private val rendererRole: PhoneOfflineMapRendererRole,
    private val callbacks: PhoneOfflineMapsforgeCallbacks,
) : FrameLayout(context) {
    private val mapView =
        PhoneOfflineMapsforgeMapView(
            context = context,
            transparentBackground = transparentBackground,
            onAndroidDrawObserved = ::publishRuntimeDiagnostics,
        ).apply {
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
            setBuiltInZoomControls(false)
            mapScaleBar.isVisible = false
        }
    val playback = PhoneOfflinePlayback(mapView)
    private val locationMarkerLayer =
        PhoneOfflineLocationMarkerLayer(context, mapView) { observedMarker ->
            post {
                if (!disposed) {
                    PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                        event = "location_marker_draw_call_observed",
                        detail =
                            "mapView=${System.identityHashCode(mapView)} calls=${observedMarker.drawCalls} " +
                                "bitmap=${observedMarker.bitmapDrawObserved} " +
                                "result=${observedMarker.lastDrawResult}",
                    )
                    publishRuntimeDiagnostics()
                }
            }
        }
    private val tapObserver = PhoneMapsforgeTapObserver(ViewConfiguration.get(context).scaledTouchSlop.toFloat())
    private val rotationGestureTracker = PhoneMapsforgeRotationGestureTracker()
    private val centeredTouch = PhoneMapCenteredTouchSequence()
    private val rotationEcho = PhoneMapUserRotationEcho()
    private val longPressDetector =
        phoneMapLongPressDetector(context) { x, y ->
            if (disposed) return@phoneMapLongPressDetector
            runCatching {
                val point = mapView.phoneMapLatLongFromScreen(x, y)
                callbacks.onMapLongPress(PhoneMapCoordinate(point.latitude, point.longitude))
            }
        }
    private val twoFingerTapDetector =
        PhoneTwoFingerTapDetector(
            context = context,
            onTwoFingerTap = ::publishRecognizedTwoFingerMeasurement,
            onTwoFingerMove = ::publishTwoFingerMeasurement,
            measurementHandleAt = ::measurementHandleAt,
            onMeasurementPointMove = ::publishMeasurementPointMove,
            isMeasurementEnabled = {
                latestState?.measurementEnabled == true && latestState?.isInteractive == true
            },
            onMeasurementGestureStart = {
                if (!disposed) {
                    mapView.cancelPhoneMapNativeGesture()
                    rotationDetector.cancelPhoneMapRotation()
                    longPressDetector.cancelPhoneMapLongPress()
                    rotationGestureTracker.reset()
                    centeredTouch.reset()
                    PhoneMapLayerMutationCoordinator.setGestureActive(mapView, false)
                }
            },
            onMeasurementPointDragStart = { callbacks.onMeasurementDragChanged(it) },
            onMeasurementPointDragEnd = { cancelled ->
                callbacks.onMeasurementDragChanged(null)
                if (!cancelled) tapObserver.suppressNextTap = true
            },
            onCandidateCancelled = { reason -> recordMeasureGesture("measure_gesture_cancelled", "reason=$reason") },
        )
    private val rotationDetector: AndroidGesturesManager =
        phoneMapRotationGestureDetector(
            context = context,
            onRotationStart = {
                twoFingerTapDetector.cancelPendingMeasurement("rotation")
                // The bearing the state already shows, so it is not tracked as a pending user rotation.
                publishUserCameraInput { callbacks.onUserRotation(currentMapBearing()) }
            },
            onRotation = { delta ->
                val pivot = mapView.phoneMapRotationPivot()
                mapView.rotate(
                    Rotation(
                        mapsforgeRotationDegreesFor(currentMapBearing() + delta),
                        pivot.x.toFloat(),
                        pivot.y.toFloat(),
                    ),
                )
            },
        )
    private val workGate = PhoneMapsforgeRenderWorkGate()
    private val diagnosticsScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var runtimeDiagnosticsJob: Job? = null
    private val renderer =
        PhoneMapsforgeRenderer(
            context = context.applicationContext,
            mapView = mapView,
            role = rendererRole,
            canApplyBaseLayer = { currentReadiness().isReady },
            baseLayerOpacity = { latestState?.baseLayerOpacity ?: 1f },
            onMapBoundsChanged = { bounds ->
                mapBounds = bounds
                post { if (!disposed && renderActive) applyLocationFromLatestState() }
            },
            onRendererFailure = { error ->
                val failedState = latestState
                post {
                    if (!disposed && failedState?.hasSameBaseRequestAs(latestState) == true) callbacks.onMapError(error)
                }
            },
            onRuntimeChanged = {
                mapView.post {
                    if (!disposed && renderActive) {
                        resumeRendererStateAfterPreparation()
                        latestState?.baseLayerOpacity?.let(::applyBaseLayerOpacity)
                        publishRuntimeDiagnostics()
                    }
                }
            },
        )
    private val overlayLayers =
        PhoneOfflineMapsforgeOverlayLayers(
            mapView = mapView,
            baseLayer = renderer::overlayBaseLayer,
            onPoiSelected = { selected -> post { if (!disposed) callbacks.onPoiSelected(selected) } },
        )
    private val featureTapLayer =
        PhoneOfflineMapFeatureTapLayer(
            mapView = mapView,
            toleranceDp = PHONE_OFFLINE_MAP_FEATURE_TAP_TOLERANCE_DP,
            onFeatureTap = ::publishFeatureTap,
        )
    private val viewportTelemetry =
        PhoneMapViewportTelemetry { "mapsforge_${rendererRole.name.lowercase()}_${System.identityHashCode(this)}" }
    private val cameraObserver =
        Observer {
            viewportTelemetry.onCameraMoved()
            cancelMeasurementIfMapZoomed()
            publishUserRotationIfNeeded()
            publishCamera()
        }
    private val inputListener =
        object : InputListener {
            override fun onMoveEvent() {
                val reportPan =
                    !centeredTouch.isLocked &&
                        phoneMapsforgeShouldReportPan(
                            latestState?.gestureMapMode?.follow,
                            rotationGestureTracker.isTwoFingerActive,
                            playback.isFollowing,
                        )
                publishUserCameraInput {
                    if (reportPan) callbacks.onUserPan(currentMapBearing())
                }
            }

            override fun onZoomEvent() {
                // Mapsforge reports this from onScaleBegin, as soon as two fingers are down and before the map
                // zooms, so only an actual scale change may cancel a two-finger measure press.
                cancelMeasurementIfMapZoomed()
                publishUserCameraInput()
            }
        }
    private val mapViewLayoutListener =
        View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            viewportTelemetry.onRendererSize(mapView.width, mapView.height, mapView.visibleBottomInsetPx)
            onMapViewLifecycleChanged()
        }
    private val mapViewAttachListener =
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) {
                PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                    event = "mapview_attached",
                    detail = "mapView=${System.identityHashCode(mapView)}",
                )
                onMapViewLifecycleChanged()
            }

            override fun onViewDetachedFromWindow(view: View) {
                hasHadWindowFocus = false
                twoFingerTapDetector.reset()
                rotationDetector.cancelPhoneMapRotation()
                longPressDetector.cancelPhoneMapLongPress()
                rotationGestureTracker.reset()
                centeredTouch.reset()
                PhoneMapLayerMutationCoordinator.setGestureActive(mapView, false)
            }
        }

    private var latestState: PhoneOfflineMapSurfaceState? = null
    private var lastAppliedState: PhoneOfflineMapSurfaceState? = null
    private var mapBounds: BoundingBox? = null
    private var appliedCompassPresentation: PhoneMapCompassPresentation? = null
    private var redrawPosted = false
    private var lastHandledCameraCommandId: Long? = null
    private var currentLocation: PhoneMapLocation? = null
    private var currentMapMode = PhoneMapMode()
    private var hasLocationPermission = false
    private var locationFollowUnavailableReported = false

    /** Map scale when the second finger went down, to tell a pinch from a two-finger measure press. */
    private var scaleAtTwoFingerDown: Double? = null
    private var renderReadyReported = false

    /** Kept while a sheet, menu or dialog over the map holds the window's focus. */
    private var hasHadWindowFocus = false
    private var applyingProgrammaticRotation = false
    private var disposed = false
    private var panelCover = PhoneMapPanelCover()
    private var renderActive = true

    init {
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "mapview_created",
            detail = "mapView=${System.identityHashCode(mapView)}",
        )
        // Bottom-most, so markers and other overlays receive Mapsforge taps first.
        mapView.layerManager.layers.add(0, featureTapLayer)
        mapView.addOnLayoutChangeListener(mapViewLayoutListener)
        mapView.addOnAttachStateChangeListener(mapViewAttachListener)
        mapView.onFocusChangeListener = View.OnFocusChangeListener { _, _ -> onMapViewLifecycleChanged() }
        // Native rotation excludes pinch zoom; observe rotation alongside the native zoom handler.
        mapView.touchGestureHandler.setRotationEnabled(false)
        mapView.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) tapObserver.suppressNextTap = false
            if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && event.pointerCount == 2) {
                recordMeasureGesture("measure_two_finger_down", "")
                scaleAtTwoFingerDown = mapView.model.mapViewPosition.scaleFactor
            } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                scaleAtTwoFingerDown = null
            }
            val measurementOwnsGesture = twoFingerTapDetector.onTouchEvent(event)
            if (measurementOwnsGesture) {
                tapObserver.cancelCandidate()
                return@setOnTouchListener true
            }
            observeMapTap(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN,
                MotionEvent.ACTION_POINTER_DOWN,
                MotionEvent.ACTION_MOVE,
                -> PhoneMapLayerMutationCoordinator.setGestureActive(mapView, true)
                MotionEvent.ACTION_UP,
                MotionEvent.ACTION_CANCEL,
                -> PhoneMapLayerMutationCoordinator.setGestureActive(mapView, false)
            }
            val wasCenteredTouch = centeredTouch.isLocked
            centeredTouch.onTouch(event.actionMasked, event.pointerCount, latestState?.gestureMapMode ?: PhoneMapMode())
            event.toPhoneMapsforgeTouchAction()?.let { action ->
                rotationGestureTracker.onTouch(action, event.pointerCount)
                if (action == PhoneMapsforgeTouchAction.POINTER_DOWN) {
                    rotationGestureTracker.observeBearing(currentMapBearing(), reportUserRotation = true)
                }
            }
            val wasRotating = rotationDetector.rotateGestureDetector.isInProgress
            if (!wasRotating) {
                rotationDetector.rotateGestureDetector.angleThreshold =
                    phoneMapRotationActivationDegrees(latestState?.gestureMapMode ?: PhoneMapMode())
            }
            if (latestState?.gestureMapMode?.allowsManualRotation != false) {
                rotationDetector.onTouchEvent(event)
            } else {
                rotationDetector.cancelPhoneMapRotation()
            }
            if (wasRotating && !rotationDetector.rotateGestureDetector.isInProgress) {
                publishFinalUserRotation()
                // Apply any deferred camera request once the fingers release rotation.
                latestState?.let(::render)
            }
            // The final finger belongs to the pinch, rather than a new one-finger pan.
            if (wasCenteredTouch && event.pointerCount == 1) {
                if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                    mapView.cancelPhoneMapNativeGesture()
                }
                return@setOnTouchListener true
            }
            if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
                longPressDetector.cancelPhoneMapLongPress(event)
            }
            if (event.pointerCount == 1) {
                longPressDetector.onTouchEvent(event)
            }
            false
        }
        mapView.model.mapViewPosition.addObserver(cameraObserver)
        mapView.addInputListener(inputListener)
        addView(
            mapView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) onMapViewLifecycleChanged()
    }

    /** Zooms by [levels], which may be a fraction, within the map's zoom limits. */
    fun zoomBy(levels: Double) {
        if (disposed || !renderActive) return
        val position = mapView.model.mapViewPosition
        val zoom = (position.zoom + levels).coerceIn(position.zoomLevelMin.toDouble(), position.zoomLevelMax.toDouble())
        if (zoom != position.zoom) position.setZoom(zoom, false)
    }

    fun setRenderActive(active: Boolean) {
        if (renderActive == active) return
        renderActive = active
        if (!active) {
            cancelActiveGestures()
            renderer.onRenderPaused()
        } else {
            onMapViewLifecycleChanged()
        }
    }

    private fun cancelActiveGestures() {
        twoFingerTapDetector.reset()
        mapView.cancelPhoneMapNativeGesture()
        rotationDetector.cancelPhoneMapRotation()
        rotationGestureTracker.reset()
        centeredTouch.reset()
        PhoneMapLayerMutationCoordinator.setGestureActive(mapView, false)
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun render(state: PhoneOfflineMapSurfaceState) {
        if (disposed) return
        if (renderer.isPreparingBaseLayer && !state.hasSameBaseRequestAs(latestState)) {
            renderer.cancelPendingBaseLayer()
        }
        latestState = state
        if (state.gestureMapMode.northLocked) {
            // A turn still in progress, or its late reports, must not hold the map away from north.
            if (rotationDetector.rotateGestureDetector.isInProgress) rotationDetector.cancelPhoneMapRotation()
            rotationEcho.reset()
        }
        updateMapInteraction(state)
        if (state == lastAppliedState && !workGate.hasPendingWork()) return
        // Heading samples must not wait for tile/layer work or take Mapsforge's Layers monitor.
        val canUpdateCompass = renderer.isBaseLayerReady && !workGate.hasPendingWork() && currentReadiness().isReady
        if (canUpdateCompass && state.hasOnlyCompassChangesFrom(lastAppliedState)) {
            applyCompassPresentation(state.compassPresentation)
            lastAppliedState = state
            return
        }
        workGate.requestWork()
        schedulePendingRendererWorkIfReady()
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    fun orientationDiagnosticSample(): PhoneMapOrientationRenderSample? {
        if (disposed || !isShown) return null
        val state = latestState ?: return null
        val sessionId = PhoneDebugCapture.activeSessionId() ?: return null
        return PhoneMapOrientationRenderSample(
            renderer = "mapsforge_${rendererRole.name.lowercase()}_${System.identityHashCode(this)}",
            mapMode = state.mapMode,
            requestedMapDegrees = state.cameraOverride?.bearingDegrees ?: state.compassPresentation.mapBearingDegrees,
            actualMapDegrees = currentMapBearing(),
            marker = locationMarkerLayer.marker?.orientationDiagnosticSample(sessionId) ?: PhoneMapOrientationMarker(),
            cameraControl = if (state.isInteractive) "interactive" else "passive",
        )
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        diagnosticsScope.cancel()
        mapView.model.mapViewPosition.removeObserver(cameraObserver)
        viewportTelemetry.dispose()
        mapView.removeInputListener(inputListener)
        mapView.removeOnLayoutChangeListener(mapViewLayoutListener)
        mapView.removeOnAttachStateChangeListener(mapViewAttachListener)
        mapView.onFocusChangeListener = null
        rotationGestureTracker.reset()
        rotationDetector.cancelPhoneMapRotation()
        twoFingerTapDetector.reset()
        longPressDetector.cancelPhoneMapLongPress()
        overlayLayers.dispose()
        locationMarkerLayer.dispose()
        renderer.destroy()
        runCatching { mapView.destroyAll() }
        removeAllViews()
    }

    private fun onMapViewLifecycleChanged() {
        if (disposed || !renderActive) return
        val readiness = currentReadiness()
        if (readiness.isReady && !renderReadyReported) {
            renderReadyReported = true
            PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
                event = "mapview_render_ready",
                detail =
                    "mapView=${System.identityHashCode(mapView)} " +
                        "size=${mapView.width}x${mapView.height} " +
                        "overdraw=${mapView.model.frameBufferModel.overdrawFactor}",
            )
        }
        schedulePendingRendererWorkIfReady()
        latestState?.let { state -> applyMapSettings(state.mapSettings, state.initialCamera) }
        publishCamera()
        publishRuntimeDiagnostics()
    }

    private fun schedulePendingRendererWorkIfReady() {
        val generation = workGate.scheduleIfReady(currentReadiness()) ?: return
        mapView.postDelayed(
            {
                if (disposed || !workGate.consumeIfCurrent(generation, currentReadiness())) return@postDelayed
                latestState?.let(::applyRendererState)
            },
            PHONE_OFFLINE_MAP_RENDER_APPLY_DELAY_MS,
        )
    }

    private fun resumeRendererStateAfterPreparation() {
        if (!renderer.isPreparingBaseLayer) schedulePendingRendererWorkIfReady()
    }

    private fun updateMapInteraction(state: PhoneOfflineMapSurfaceState) {
        val hasPresentedBase = lastAppliedState?.hasSameBaseRequestAs(state) != false
        val enabled = renderActive && state.isInteractive && hasPresentedBase && !renderer.isPreparingBaseLayer
        if (!enabled && mapView.isEnabled) cancelActiveGestures()
        mapView.isEnabled = enabled
        mapView.isClickable = enabled
        mapView.isLongClickable = enabled
        mapView.isFocusable = enabled
    }

    private fun applyRendererState(state: PhoneOfflineMapSurfaceState) {
        if (state.isOpacityOnlyChangeFrom(lastAppliedState) && renderer.isBaseLayerReady) {
            applyBaseLayerOpacity(state.baseLayerOpacity)
            lastAppliedState = state
            return
        }
        val labelScale = state.mapSettings.mapLabelSize.scale
        renderer.updateBaseLayer(state.map, state.themeConfig.copy(labelScale = labelScale), state.initialCamera)
        updateMapInteraction(state)
        if (renderer.isPreparingBaseLayer) {
            // Apply camera commands and overlays when the matching base layer owns the viewport.
            workGate.requestWork()
            return
        }
        applyBaseLayerOpacity(state.baseLayerOpacity)
        renderer.updateTerrain(state.mapSettings, state.terrainDataVersion, state.hasTerrainData)
        applyMapSettings(state.mapSettings, state.initialCamera)
        applyCompassPresentation(state.compassPresentation)
        overlayLayers.update(state)
        currentMapMode = state.mapMode
        if (state.needsLocationUpdateFrom(lastAppliedState)) {
            updateLocation(
                state.location,
                state.mapMode,
                state.hasLocationPermission,
                state.mapSettings,
                state.locationMarkerFresh,
                state.compassConeTrustworthy,
            )
        }
        applyCameraCommand(state.cameraCommand)
        applyCameraOverride(state.cameraOverride)
        publishCamera()
        publishRuntimeDiagnostics()
        lastAppliedState = state
        updateMapInteraction(state)
    }

    private fun applyBaseLayerOpacity(opacity: Float) {
        val layer = renderer.currentBaseLayer ?: return
        val updatedOpacity = phoneOfflineBaseLayerOpacityUpdate(layer.alpha, opacity) ?: return
        layer.setAlpha(updatedOpacity)
        requestMapRedraw()
    }

    private fun applyMapSettings(
        settings: PhoneMapSettings,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        mapView.applyOfflineMapMarkerAnchor(settings.markerAnchor)
        mapView.applyPhoneMapZoomSettings(
            initialCamera = initialCamera,
            baseZoomMin = renderer.mapZoomLevelMin?.toInt(),
            baseZoomMax = renderer.mapZoomLevelMax?.toInt(),
        )
    }

    /**
     * The docked panel covers the bottom of the full-height map, or a half-screen panel one side of the
     * window-wide map; centring uses only the visible part. A map being browsed stays where it is on screen.
     */
    fun setVisibleArea(cover: PhoneMapPanelCover) {
        val previous = panelCover
        if (cover == previous) return
        panelCover = cover
        val previousCentre = mapView.phoneViewCentre()
        mapView.visibleBottomInsetPx = cover.bottomInsetPx
        mapView.visibleSideInsets = cover.sideInsets
        if (disposed) return
        val centerMoved =
            latestState?.let { state -> mapView.applyOfflineMapMarkerAnchor(state.mapSettings.markerAnchor) } == true
        val browsing = latestState?.gestureMapMode?.follow == PhoneMapFollowMode.FREE
        viewportTelemetry.ownCameraMove {
            if (mapView.mapRotation.degrees != 0f) applyMapBearing(currentMapBearing())
            when {
                // In the same step as the new view centre, so no frame shows the map moved away and back.
                browsing && cover.isPanelResizeOf(previous) -> mapView.keepMapInPlace(previousCentre)
                // Mapsforge stores a new view centre without redrawing; without a resize to redraw the map, it
                // would only show on the next camera move (the next location fix in follow mode).
                centerMoved -> mapView.model.mapViewPosition.notifyObservers()
            }
        }
        if (cover.bottomInsetPx != previous.bottomInsetPx) {
            viewportTelemetry.onInsetApplied(cover.bottomInsetPx, centerMoved)
        }
    }

    private fun applyCompassPresentation(requested: PhoneMapCompassPresentation) {
        // Consume the user's own rotation reports that this state has shown, even during the gesture.
        val lagsBehindUserRotation = rotationEcho.isStale(requested.mapBearingDegrees)
        val presentation =
            if (rotationDetector.rotateGestureDetector.isInProgress || lagsBehindUserRotation) {
                requested.withMapBearing(currentMapBearing())
            } else {
                requested
            }
        val bearingNeedsSync = phoneMapBearingNeedsSync(currentMapBearing(), presentation.mapBearingDegrees)
        val visibleChange = phoneMapCompassPresentationNeedsRedraw(appliedCompassPresentation, presentation)
        if (!bearingNeedsSync && !visibleChange) return
        if (bearingNeedsSync) {
            applyMapBearing(presentation.mapBearingDegrees)
        }
        locationMarkerLayer.marker?.heading = presentation.markerScreenRotationDegrees ?: 0f
        mapView.postInvalidateOnAnimation()
        appliedCompassPresentation = presentation
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    private fun applyCameraOverride(camera: PhoneMapCameraSnapshot?) {
        val target =
            camera?.forMapMode(latestState?.gestureMapMode ?: currentMapMode)?.let { requested ->
                // A camera copied from this map before its last user rotation keeps the bearing the fingers left.
                val lagsBehindUserRotation = rotationEcho.wouldBeStale(requested.bearingDegrees)
                if (lagsBehindUserRotation) requested.copy(bearingDegrees = currentMapBearing()) else requested
            } ?: return
        if (centeredTouch.isLocked || rotationDetector.rotateGestureDetector.isInProgress) return
        val model = mapView.model
        val mapsforgeTileSizePx = model.displayModel.tileSize.toDouble()
        val mapLibrePixelRatio = resources.displayMetrics.density.toDouble()
        val mapViewPosition = mapView.model.mapViewPosition
        val current =
            mapViewPosition.mapPosition
                .toPhoneMapCameraSnapshotOrNull(
                    mapsforgeTileSizePx = mapsforgeTileSizePx,
                    mapLibrePixelRatio = mapLibrePixelRatio,
                )
        if (current != null && !phoneMapComparisonCameraNeedsSync(current, target)) return
        // Position and bearing change together: Mapsforge can draw a frame between two separate updates,
        // and that frame's labels and symbols would be turned to the wrong bearing.
        withProgrammaticRotation {
            mapViewPosition.setMapPosition(
                target.toRendererMapPosition(
                    mapsforgeTileSizePx = mapsforgeTileSizePx,
                    mapLibrePixelRatio = mapLibrePixelRatio,
                    rotation = mapRotationFor(target.bearingDegrees),
                ),
                false,
            )
        }
        requestMapRedraw()
    }

    private fun requestMapRedraw() {
        if (disposed || !renderActive || redrawPosted) return
        redrawPosted = true
        mapView.postOnAnimation {
            redrawPosted = false
            if (!disposed && renderActive) PhoneMapLayerMutationCoordinator.redrawLayersSafely(mapView)
        }
    }

    private fun applyMapBearing(mapBearingDegrees: Float) {
        withProgrammaticRotation { mapView.rotate(mapRotationFor(mapBearingDegrees)) }
    }

    private fun mapRotationFor(mapBearingDegrees: Float): Rotation {
        val degrees = mapsforgeRotationDegreesFor(mapBearingDegrees)
        if (degrees == 0f) return Rotation.NULL_ROTATION
        val pivot = mapView.phoneMapRotationPivot()
        return Rotation(degrees, pivot.x.toFloat(), pivot.y.toFloat())
    }

    private inline fun withProgrammaticRotation(change: () -> Unit) {
        applyingProgrammaticRotation = true
        try {
            change()
        } finally {
            applyingProgrammaticRotation = false
        }
    }

    @Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
    private fun updateLocation(
        location: PhoneMapLocation?,
        mapMode: PhoneMapMode,
        hasLocationPermission: Boolean,
        mapSettings: PhoneMapSettings,
        locationMarkerFresh: Boolean,
        compassConeTrustworthy: Boolean,
    ) {
        currentLocation = location
        currentMapMode = mapMode
        this.hasLocationPermission = hasLocationPermission
        val current = location
        if (current == null) {
            locationMarkerLayer.hide()
            locationFollowUnavailableReported = false
            publishRuntimeDiagnostics()
            return
        }
        val latLong = LatLong(current.latitude, current.longitude)
        val followMode =
            if (centeredTouch.isLocked) latestState?.gestureMapMode?.follow ?: mapMode.follow else mapMode.follow
        val followDecision = phoneOfflineLocationFollowDecision(current, mapBounds, followMode)
        locationMarkerLayer.show(latLong, mapSettings.markerStyle, compassConeTrustworthy, locationMarkerFresh) {
            appliedCompassPresentation?.markerScreenRotationDegrees ?: 0f
        }
        if (followDecision.shouldCenterOnLocation && mapView.model.mapViewPosition.center != latLong) {
            mapView.setCenter(latLong)
        }
        if (followDecision.locationInsideMapBounds == false && mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION) {
            reportLocationFollowUnavailableOnce()
        } else {
            locationFollowUnavailableReported = false
        }
        publishRuntimeDiagnostics()
    }

    private fun applyLocationFromLatestState() {
        latestState?.let { state ->
            updateLocation(
                state.location,
                state.mapMode,
                state.hasLocationPermission,
                state.mapSettings,
                state.locationMarkerFresh,
                state.compassConeTrustworthy,
            )
        }
    }

    private fun applyCameraCommand(command: PhoneMapCameraCommand?) {
        if (command == null || command.id == lastHandledCameraCommandId) return
        val position = mapView.model.mapViewPosition
        val target = command.target
        val targetZoom = mapView.phoneCameraCommandZoom(command)
        if (target != null) {
            val center =
                command.visibleCenterBottomInsetPx
                    ?.let { extraInset -> mapView.phoneVisibleCenterFor(target, targetZoom, extraInset) }
                    ?: target
            mapView.setCenter(LatLong(center.latitude, center.longitude))
        }
        if (targetZoom != position.zoom) {
            position.setZoom(targetZoom, false)
        }
        if (command.northUp) applyMapBearing(0f)
        lastHandledCameraCommandId = command.id
        post { if (!disposed) callbacks.onCameraCommandHandled(command.id) }
    }

    private fun publishCamera(): Boolean {
        if (disposed || !renderActive || playback.hidesCamera) return false
        val model = mapView.model
        val mapsforgeTileSizePx = model.displayModel.tileSize.toDouble()
        val mapLibrePixelRatio = resources.displayMetrics.density.toDouble()
        val mapViewPosition = mapView.model.mapViewPosition
        val snapshot =
            if (disposed) {
                null
            } else {
                mapViewPosition.mapPosition
                    .toPhoneMapCameraSnapshotOrNull(
                        mapsforgeTileSizePx = mapsforgeTileSizePx,
                        mapLibrePixelRatio = mapLibrePixelRatio,
                    )
            }
        snapshot?.let { camera ->
            val liveMapPosition =
                mapView
                    .phoneLiveMapPositionOrNull(
                        markerLatLong = locationMarkerLayer.latestPosition ?: locationMarkerLayer.marker?.latLong,
                        location = currentLocation,
                    )?.copy(metersPerScreenPixel = camera.groundResolutionMetersPerPixel)
            post {
                if (!disposed) {
                    if (!renderActive) return@post
                    callbacks.onCameraChanged(camera)
                    liveMapPosition?.let(callbacks.onLiveMapPositionChanged)
                }
            }
            mapView.phoneMapViewportOrNull()?.let { viewport ->
                post { if (!disposed && renderActive) callbacks.onViewportChanged(viewport) }
            }
        }
        return snapshot != null
    }

    private fun reportLocationFollowUnavailableOnce() {
        if (locationFollowUnavailableReported) return
        locationFollowUnavailableReported = true
        post { callbacks.onLocationFollowUnavailable() }
    }

    private fun publishRuntimeDiagnostics() {
        if (disposed || !renderActive || rotationDetector.rotateGestureDetector.isInProgress) return
        if (runtimeDiagnosticsJob?.isActive == true) return
        val layers = mapView.layerManager.layers
        runtimeDiagnosticsJob =
            diagnosticsScope.launch {
                // Runtime reports do not need to be rebuilt at camera frame rate.
                delay(PHONE_OFFLINE_RUNTIME_DIAGNOSTICS_INTERVAL_MS)
                // Even Layers.iterator() waits for the monitor held throughout background drawing.
                val snapshot = withContext(Dispatchers.Default) { layers.toList() }
                if (!disposed && renderActive) recordRuntimeDiagnostics(snapshot)
            }
    }

    private fun recordRuntimeDiagnostics(layers: List<Layer>) {
        val rendererSnapshot = renderer.runtimeSnapshot()
        val frameBuffer = runCatching { mapView.frameBuffer }.getOrNull()
        val dimensions = runCatching { frameBuffer?.dimension }.getOrNull()
        val zoom =
            mapView.model.mapViewPosition.zoomLevel
                .toInt()
        val locationMarker = locationMarkerLayer.marker
        PhoneOfflineMapRendererDiagnostics.recordRuntime(
            PhoneOfflineMapRuntimeDiagnostics(
                role = rendererSnapshot.role,
                rendererId = rendererSnapshot.rendererId,
                generation = rendererSnapshot.generation,
                offlineMapId = rendererSnapshot.offlineMapId,
                mapViewId = System.identityHashCode(mapView),
                layerId = rendererSnapshot.layerId,
                cacheId = rendererSnapshot.cacheId,
                tileSizePx = rendererSnapshot.tileSizePx,
                firstLevelCacheCapacity = rendererSnapshot.firstLevelCacheCapacity,
                estimatedFirstLevelBitmapBytes = rendererSnapshot.estimatedFirstLevelBitmapBytes,
                configuredCacheMemoryBudgetBytes = rendererSnapshot.configuredCacheMemoryBudgetBytes,
                tileCacheStats = rendererSnapshot.tileCacheStats,
                mapViewAttached = mapView.isAttachedToWindow,
                mapViewHasWindowFocus = mapView.hasWindowFocus(),
                mapViewWidth = mapView.width,
                mapViewHeight = mapView.height,
                mapViewRenderReady = currentReadiness().isReady,
                androidMapViewDrawObserved = mapView.hasAndroidDrawObserved,
                tileLayerDrawObserved = rendererSnapshot.tileLayerDrawObserved,
                firstVisibleBaseTileObserved = rendererSnapshot.firstVisibleBaseTileObserved,
                layerCount = layers.size,
                tileLayerPresent = rendererSnapshot.layerPresentIn(layers),
                tileLayerVisible = renderer.currentBaseLayer?.isVisible,
                frameBufferDimensionAvailable = dimensions != null,
                frameBufferWidth = dimensions?.width,
                frameBufferHeight = dimensions?.height,
                // Mapsforge waits for its renderer here; never query it from the UI thread.
                frameBufferDrawingBitmapReady = null,
                zoom = zoom,
                cameraInsideMapBounds = mapView.currentCameraInside(mapBounds),
                visibleTileCount = rendererSnapshot.coverage.visibleTileCount,
                drawableVisibleTileCount = rendererSnapshot.coverage.drawableVisibleTiles,
                parentFallbackTileCount = rendererSnapshot.coverage.parentFallbackTiles,
                pendingTileJobCount = rendererSnapshot.coverage.pendingJobCount,
                locationPermissionGranted = hasLocationPermission,
                locationAvailable = currentLocation != null,
                locationAgeMillis = currentLocation?.ageMillis(android.os.SystemClock.elapsedRealtime()),
                locationAccuracyMeters = currentLocation?.accuracyMeters,
                locationInsideMapBounds = currentLocation?.let { mapBounds?.contains(it.latitude, it.longitude) },
                followMode = currentMapMode.follow,
                orientation = currentMapMode.orientation,
                locationMarkerAttached = locationMarker?.let(layers::contains) == true,
                locationMarkerVisible = locationMarker?.isVisible,
                locationMarkerDrawCalls = locationMarker?.drawCalls ?: 0,
                locationMarkerBitmapDrawObserved = locationMarker?.bitmapDrawObserved == true,
                locationMarkerLastDrawResult = locationMarker?.lastDrawResult,
            ),
        )
    }

    private fun currentMapBearing(): Float = mapsforgeMapBearingDegrees(mapView.mapRotation.degrees)

    private fun observeMapTap(event: MotionEvent) {
        if (!tapObserver.onTouch(event.actionMasked, event.pointerCount, event.x, event.y, event.eventTime)) return
        runCatching {
            val point = mapView.phoneMapLatLongFromScreen(event.x, event.y)
            callbacks.onMapTap(PhoneMapCoordinate(point.latitude, point.longitude))
        }
    }

    private fun publishFeatureTap(
        point: LatLong,
        toleranceMeters: Double,
    ) {
        // No map (a null map) has no map features to identify.
        val state = latestState?.takeIf { it.isInteractive && renderer.isBaseLayerReady && it.map != null } ?: return
        if (disposed || !renderActive || !state.mapSettings.offlineFeatureTapEnabled) return
        callbacks.onMapFeatureTap(
            PhoneOfflineMapFeatureQuery(
                mapFile = requireNotNull(state.map).file,
                point = PhoneMapCoordinate(point.latitude, point.longitude),
                zoom = mapView.model.mapViewPosition.zoomLevel,
                tileSizePx = mapView.model.displayModel.tileSize,
                toleranceMeters = toleranceMeters,
            ),
        )
    }

    private fun publishRecognizedTwoFingerMeasurement(
        firstX: Float,
        firstY: Float,
        secondX: Float,
        secondY: Float,
    ) {
        recordMeasureGesture("measure_gesture_recognized", "")
        publishTwoFingerMeasurement(firstX, firstY, secondX, secondY)
    }

    private fun publishTwoFingerMeasurement(
        firstX: Float,
        firstY: Float,
        secondX: Float,
        secondY: Float,
    ) {
        runCatching {
            val first = mapView.phoneMapLatLongFromScreen(firstX, firstY)
            val second = mapView.phoneMapLatLongFromScreen(secondX, secondY)
            callbacks.onTwoFingerTap(
                PhoneMapCoordinate(first.latitude, first.longitude),
                PhoneMapCoordinate(second.latitude, second.longitude),
            )
        }.onFailure { error ->
            recordMeasureGesture("measure_point_conversion_failed", "error=${error.javaClass.simpleName}")
        }
    }

    /** A two-finger press becomes a pinch only once the map's scale actually moved since the second finger. */
    private fun cancelMeasurementIfMapZoomed() {
        val start = scaleAtTwoFingerDown ?: return
        if (phoneMapsforgeScaleChangedForMeasure(start, mapView.model.mapViewPosition.scaleFactor)) {
            scaleAtTwoFingerDown = null
            twoFingerTapDetector.cancelPendingMeasurement("zoom")
        }
    }

    /** Diagnostics for the two-finger measure gesture, with the state that decides whether it may start. */

    private fun recordMeasureGesture(
        event: String,
        detail: String,
    ) {
        val state = latestState
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = event,
            detail =
                "renderer=${rendererRole.name.lowercase()} mapView=${System.identityHashCode(mapView)} " +
                    "measurementEnabled=${state?.measurementEnabled} interactive=${state?.isInteractive} " +
                    "renderActive=$renderActive mapEnabled=${mapView.isEnabled} $detail".trimEnd(),
        )
    }

    private fun measurementHandleAt(
        x: Float,
        y: Float,
    ): Int? =
        latestState?.distanceMeasurement?.let { measurement ->
            mapView.phoneMeasurementHandleAt(measurement, x, y)
        }

    private fun publishMeasurementPointMove(
        index: Int,
        x: Float,
        y: Float,
    ) {
        runCatching {
            val point = mapView.phoneMapLatLongFromScreen(x, y)
            callbacks.onMeasurementPointMoved(
                index,
                PhoneMapCoordinate(point.latitude, point.longitude),
            )
        }
    }

    private fun publishUserRotationIfNeeded() {
        val bearing =
            rotationGestureTracker.observeBearing(
                bearingDegrees = currentMapBearing(),
                reportUserRotation =
                    !applyingProgrammaticRotation && latestState?.gestureMapMode?.allowsManualRotation != false,
            ) ?: return
        publishUserRotation(bearing)
    }

    /** The bearing is taken now: the map has already turned, while the screen state gets it later. */
    private fun publishUserRotation(bearing: Float) {
        rotationEcho.onUserBearingReported(bearing)
        publishUserCameraInput { callbacks.onUserRotation(bearing) }
    }

    /** Reports the bearing the fingers left, which can be up to the sync tolerance past the last report. */
    private fun publishFinalUserRotation() {
        val bearing = currentMapBearing()
        if (latestState?.gestureMapMode?.allowsManualRotation != false && rotationEcho.needsFinalReport(bearing)) {
            publishUserRotation(bearing)
        }
    }

    private fun publishUserCameraInput(onInput: () -> Unit = {}) {
        post {
            if (!disposed) {
                callbacks.onUserCameraInput()
                onInput()
                publishCamera()
            }
        }
    }

    private fun currentReadiness(): PhoneMapViewRenderReadiness {
        if (renderActive && mapView.hasWindowFocus()) hasHadWindowFocus = true
        return PhoneMapViewRenderReadiness(
            attachedToWindow = mapView.isAttachedToWindow,
            width = mapView.width,
            height = mapView.height,
            hasHadWindowFocus = renderActive && hasHadWindowFocus,
        )
    }
}

private fun MapView.currentCameraInside(bounds: BoundingBox?): Boolean? = bounds?.contains(model.mapViewPosition.center)

/** True once the map scale moved by more than [PHONE_MAPSFORGE_MEASURE_ZOOM_TOLERANCE] zoom levels. */
internal fun phoneMapsforgeScaleChangedForMeasure(
    startScaleFactor: Double,
    currentScaleFactor: Double,
): Boolean {
    val valid = startScaleFactor > 0.0 && currentScaleFactor > 0.0
    return valid && abs(ln(currentScaleFactor / startScaleFactor) / ln(2.0)) > PHONE_MAPSFORGE_MEASURE_ZOOM_TOLERANCE
}

/** Zoom levels a two-finger press may drift before it counts as a pinch. */
private const val PHONE_MAPSFORGE_MEASURE_ZOOM_TOLERANCE = 0.02
