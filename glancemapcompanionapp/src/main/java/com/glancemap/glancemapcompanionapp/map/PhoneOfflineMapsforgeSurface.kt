@file:Suppress("TooManyFunctions") // Mapsforge touch helpers share the stable map surface lifecycle.

package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.core.graphics.withMatrix
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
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
import org.mapsforge.core.model.MapPosition
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.core.util.Parameters
import org.mapsforge.map.android.graphics.AndroidBitmap
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.overlay.Circle
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.overlay.Polyline
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.model.common.Observer
import org.mapsforge.map.util.MapPositionUtil
import org.mapsforge.map.view.FrameBuffer
import org.mapsforge.map.view.InputListener
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PHONE_OFFLINE_MAP_RENDER_APPLY_DELAY_MS = 16L
private const val PHONE_OFFLINE_RUNTIME_DIAGNOSTICS_INTERVAL_MS = 250L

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
)

internal fun PhoneOfflineMapSurfaceState.isOpacityOnlyChangeFrom(previous: PhoneOfflineMapSurfaceState?): Boolean =
    previous != null &&
        baseLayerOpacity != previous.baseLayerOpacity &&
        copy(baseLayerOpacity = previous.baseLayerOpacity) == previous

private fun PhoneOfflineMapSurfaceState.hasSameBaseRequestAs(other: PhoneOfflineMapSurfaceState?): Boolean =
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
internal fun offlineMapSurface(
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
        phoneMapOrientationTelemetry(holder) { holder?.orientationDiagnosticSample() }
        val viewport = rememberPhoneOfflineMapVisibleArea(holder)
        driveOfflineZoomHold(holder, zoomHold)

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
                    created.render(state)
                }
            },
            update = { activeHolder ->
                activeHolder.setPhoneMapSurfaceVisible(isVisible) { offlineSurfaceDetail(rendererRole, renderActive) }
                activeHolder.setRenderActive(renderActive)
                activeHolder.render(state)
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
private fun driveOfflineZoomHold(
    holder: PhoneOfflineMapsforgeView?,
    zoomHold: PhoneMapZoomHold?,
) {
    LaunchedEffect(holder, zoomHold) {
        val activeHolder = holder ?: return@LaunchedEffect
        zoomHold?.drive(onStart = {}, zoomBy = activeHolder::zoomBy)
    }
}

/** Feeds the docked panel's covered height to the renderer without recomposing the surface. */
@Composable
private fun rememberPhoneOfflineMapVisibleArea(holder: PhoneOfflineMapsforgeView?): PhoneMapVisibleArea {
    val viewport = LocalPhoneMapVisibleArea.current
    LaunchedEffect(holder, viewport) {
        val activeHolder = holder ?: return@LaunchedEffect
        snapshotFlow { viewport.bottomInsetPx }.collect(activeHolder::setVisibleBottomInset)
    }
    return viewport
}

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
    private val rotationGestureTracker = PhoneMapsforgeRotationGestureTracker()
    private val centeredTouch = PhoneMapCenteredTouchSequence()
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
                if (!cancelled) suppressNextMapTap = true
            },
            onCandidateCancelled = { reason -> recordMeasureGesture("measure_gesture_cancelled", "reason=$reason") },
        )
    private val rotationDetector: AndroidGesturesManager =
        phoneMapRotationGestureDetector(
            context = context,
            onRotationStart = {
                twoFingerTapDetector.cancelPendingMeasurement("rotation")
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
            baseLayer = renderer::currentBaseLayer,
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
    private var locationMarker: PhoneOfflineLocationMarker? = null
    private var pendingLocationMarkerRemoval: PhoneOfflineLocationMarker? = null

    /** Latest marker coordinate remains available while layer mutations are deferred during gestures. */
    private var latestLocationMarkerPosition: LatLong? = null
    private var currentLocation: PhoneMapLocation? = null
    private var currentMapMode = PhoneMapMode()
    private var hasLocationPermission = false
    private var locationFollowUnavailableReported = false
    private var suppressNextMapTap = false

    /** Map scale when the second finger went down, to tell a pinch from a two-finger measure press. */
    private var scaleAtTwoFingerDown: Double? = null
    private var renderReadyReported = false
    private var applyingProgrammaticRotation = false
    private var disposed = false
    private var renderActive = true
    private var tapCandidate = false
    private var tapDownX = 0f
    private var tapDownY = 0f
    private var tapDownTimeMs = 0L
    private val tapSlopPx = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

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
            if (event.actionMasked == MotionEvent.ACTION_DOWN) suppressNextMapTap = false
            if (event.actionMasked == MotionEvent.ACTION_POINTER_DOWN && event.pointerCount == 2) {
                recordMeasureGesture("measure_two_finger_down", "")
                scaleAtTwoFingerDown = mapView.model.mapViewPosition.scaleFactor
            } else if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                scaleAtTwoFingerDown = null
            }
            val measurementOwnsGesture = twoFingerTapDetector.onTouchEvent(event)
            if (measurementOwnsGesture) {
                tapCandidate = false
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
        if (!active) cancelActiveGestures() else onMapViewLifecycleChanged()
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
            marker = locationMarker?.orientationDiagnosticSample(sessionId) ?: PhoneMapOrientationMarker(),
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
        disposeLocationMarkers()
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
        applyMapMarkerAnchor(settings.markerAnchor)
        applyMapZoomSettings(settings, initialCamera)
    }

    /** The docked panel covers this much of the full-height map; centring uses only the visible part. */
    fun setVisibleBottomInset(insetPx: Int) {
        if (mapView.visibleBottomInsetPx == insetPx) return
        mapView.visibleBottomInsetPx = insetPx
        if (disposed) return
        val centerMoved = latestState?.let { state -> applyMapMarkerAnchor(state.mapSettings.markerAnchor) } == true
        viewportTelemetry.ownCameraMove {
            if (mapView.mapRotation.degrees != 0f) applyMapBearing(currentMapBearing())
            // Mapsforge stores a new view centre without redrawing; without a resize to redraw the map, it
            // would only show on the next camera move (the next location fix in follow mode).
            if (centerMoved) mapView.model.mapViewPosition.notifyObservers()
        }
        viewportTelemetry.onInsetApplied(insetPx, centerMoved)
    }

    /** Returns whether the camera centre moved on screen. */
    private fun applyMapMarkerAnchor(anchor: PhoneMapMarkerAnchor): Boolean {
        val rendererHeightPx = mapView.height
        if (rendererHeightPx <= 0) return false
        val heightPx = phoneMapVisibleHeightPx(rendererHeightPx, mapView.visibleBottomInsetPx)
        val density = resources.displayMetrics.density
        val visibleCenterY =
            if (anchor == PhoneMapMarkerAnchor.LOWER) {
                (0.82f - 10f * density / heightPx).coerceIn(0.74f, 0.86f)
            } else {
                0.5f
            }
        val desiredCenterY =
            phoneMapRendererCenterFraction(visibleCenterY, rendererHeightPx, mapView.visibleBottomInsetPx)
        val moved = abs(mapView.mapViewCenterY - desiredCenterY) > 0.001f
        if (moved) mapView.setMapViewCenterY(desiredCenterY)
        return moved
    }

    private fun applyMapZoomSettings(
        settings: PhoneMapSettings,
        initialCamera: PhoneMapCameraSnapshot,
    ) {
        val baseZoomMin = renderer.mapZoomLevelMin?.toInt()
        val baseZoomMax = renderer.mapZoomLevelMax?.toInt()
        val viewportWidthPx = mapView.width.toDouble()
        val tileSizePx =
            mapView.model.displayModel.tileSize
                .toDouble()
        if (baseZoomMin != null && baseZoomMax != null && viewportWidthPx > 0.0) {
            val center = mapView.model.mapViewPosition.center
            val settingsZoomMin =
                phoneMapZoomForScale(
                    latitudeDegrees = center.latitude,
                    scaleMeters = settings.zoomMinScaleMeters,
                    viewportWidthPx = viewportWidthPx,
                    tileSizePx = tileSizePx,
                )?.roundToInt()
            val settingsZoomMax =
                phoneMapZoomForScale(
                    latitudeDegrees = center.latitude,
                    scaleMeters = settings.zoomMaxScaleMeters,
                    viewportWidthPx = viewportWidthPx,
                    tileSizePx = tileSizePx,
                )?.roundToInt()
            val zoomMin = maxOf(baseZoomMin, settingsZoomMin ?: baseZoomMin)
            val zoomMax = minOf(baseZoomMax, settingsZoomMax ?: baseZoomMax)
            val mapViewPosition = mapView.model.mapViewPosition
            if (zoomMin <= zoomMax) {
                mapViewPosition.setZoomLevelRange(zoomMin.toByte(), zoomMax.toByte())
            }
            if (initialCamera == defaultPhoneMapCamera) {
                phoneMapZoomForScale(
                    latitudeDegrees = center.latitude,
                    scaleMeters = settings.zoomDefaultScaleMeters,
                    viewportWidthPx = viewportWidthPx,
                    tileSizePx = tileSizePx,
                )?.let { defaultZoom ->
                    mapView.model.mapViewPosition.setZoom(defaultZoom, false)
                }
            }
        }
    }

    private fun applyCompassPresentation(requested: PhoneMapCompassPresentation) {
        val presentation =
            if (rotationDetector.rotateGestureDetector.isInProgress) {
                requested.withMapBearing(currentMapBearing())
            } else {
                requested
            }
        val bearingNeedsSync = phoneMapBearingNeedsSync(currentMapBearing(), presentation.mapBearingDegrees)
        if (presentation == appliedCompassPresentation && !bearingNeedsSync) return
        if (bearingNeedsSync) {
            applyMapBearing(presentation.mapBearingDegrees)
        }
        locationMarker?.heading = presentation.markerScreenRotationDegrees ?: 0f
        mapView.postInvalidateOnAnimation()
        appliedCompassPresentation = presentation
    }

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    private fun applyCameraOverride(camera: PhoneMapCameraSnapshot?) {
        val target = camera?.forMapMode(latestState?.gestureMapMode ?: currentMapMode) ?: return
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

    @Suppress(
        "CyclomaticComplexMethod",
        "LongMethod",
        "LongParameterList",
    ) // Keeps the existing branch order, explicit inputs unchanged.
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
            latestLocationMarkerPosition = null
            removeLocationMarker()
            locationFollowUnavailableReported = false
            publishRuntimeDiagnostics()
            return
        }
        val latLong = LatLong(current.latitude, current.longitude)
        latestLocationMarkerPosition = latLong
        val followMode =
            if (centeredTouch.isLocked) latestState?.gestureMapMode?.follow ?: mapMode.follow else mapMode.follow
        val followDecision = phoneOfflineLocationFollowDecision(current, mapBounds, followMode)
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, LOCATION_MUTATION_KEY) { layers ->
            pendingLocationMarkerRemoval?.let { previous ->
                layers.remove(previous)
                previous.onDestroy()
                pendingLocationMarkerRemoval = null
            }
            val marker =
                if (locationMarker?.markerStyle != mapSettings.markerStyle) {
                    locationMarker?.let { previous ->
                        layers.remove(previous)
                        previous.onDestroy()
                    }
                    null
                } else {
                    locationMarker
                } ?: PhoneOfflineLocationMarker(
                    latLong,
                    mapSettings.markerStyle,
                    context,
                    mapViewPosition = mapView.model.mapViewPosition,
                    displayFrameOwner = mapView,
                ) { observedMarker ->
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
                }.also { created ->
                    locationMarker = created
                    layers.add(created)
                }
            marker.updateAppearance(compassConeTrustworthy, locationMarkerFresh)
            if (marker.latLong != latLong) marker.latLong = latLong
            marker.heading = appliedCompassPresentation?.markerScreenRotationDegrees ?: 0f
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

    private fun removeLocationMarker() {
        val marker = locationMarker ?: return
        locationMarker = null
        pendingLocationMarkerRemoval = marker
        val remove = { layers: Layers ->
            if (pendingLocationMarkerRemoval === marker) {
                layers.remove(marker)
                marker.onDestroy()
                pendingLocationMarkerRemoval = null
            }
        }
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, LOCATION_MUTATION_KEY, remove)
    }

    private fun disposeLocationMarkers() {
        val markers = listOfNotNull(locationMarker, pendingLocationMarkerRemoval).distinct()
        latestLocationMarkerPosition = null
        if (markers.isEmpty()) return
        locationMarker = null
        pendingLocationMarkerRemoval = null
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(mapView) { layers ->
            markers.forEach { marker ->
                layers.remove(marker)
                marker.onDestroy()
            }
        }
    }

    private fun liveMapPositionOrNull(): PhoneMapLiveMetricsPosition? =
        if (mapView.width <= 0 || mapView.height <= 0) {
            null
        } else {
            val rotationDegrees = mapView.mapRotation.degrees.toDouble()
            val pivot = mapView.phoneMapRotationPivot()
            val screenCenter = pivot
            val mapSpaceCenter =
                phoneMapsforgeMapPointFromScreen(
                    point = screenCenter,
                    pivot = pivot,
                    rotationDegrees = rotationDegrees,
                    offsetX = mapView.offsetX.toDouble(),
                    offsetY = mapView.offsetY.toDouble(),
                )
            val target =
                runCatching {
                    mapView.mapViewProjection.fromPixels(mapSpaceCenter.x, mapSpaceCenter.y)
                }.getOrNull()
            target?.let { resolvedTarget ->
                val markerLatLong = latestLocationMarkerPosition ?: locationMarker?.latLong
                val originLatLong =
                    resolvePhoneMapLiveMetricsOrigin(
                        markerPosition =
                            markerLatLong?.let { marker ->
                                PhoneMapCoordinate(marker.latitude, marker.longitude)
                            },
                        locationFallback =
                            currentLocation?.let { location ->
                                PhoneMapCoordinate(location.latitude, location.longitude)
                            },
                    )?.let { marker -> LatLong(marker.latitude, marker.longitude) }
                val userScreenPoint =
                    originLatLong?.let { origin ->
                        runCatching {
                            val mapPoint =
                                mapView.mapViewProjection.toPixels(
                                    origin,
                                )
                            phoneMapsforgeScreenPointForMapPoint(
                                point = mapPoint,
                                pivot = pivot,
                                rotationDegrees = rotationDegrees,
                                offsetX = mapView.offsetX.toDouble(),
                                offsetY = mapView.offsetY.toDouble(),
                            )
                        }.getOrNull()
                    }
                PhoneMapLiveMetricsPosition(
                    target = PhoneMapCoordinate(resolvedTarget.latitude, resolvedTarget.longitude),
                    userScreenPoint = userScreenPoint,
                    origin = originLatLong?.let { origin -> PhoneMapCoordinate(origin.latitude, origin.longitude) },
                )
            }
        }

    private fun applyCameraCommand(command: PhoneMapCameraCommand?) {
        if (command == null || command.id == lastHandledCameraCommandId) return
        val position = mapView.model.mapViewPosition
        val target = command.target
        val requestedZoom =
            command.requestedZoom(
                currentZoom = position.zoom,
                settings = latestState?.mapSettings ?: PhoneMapSettings(),
                viewportWidthPx = mapView.width.toDouble(),
                tileSizePx =
                    mapView.model.displayModel.tileSize
                        .toDouble(),
            )
        val rendererZoom =
            command.restoredZoom?.let {
                phoneMapsforgeZoomForMapLibreZoom(
                    it,
                    mapView.model.displayModel.tileSize
                        .toDouble(),
                    resources.displayMetrics.density.toDouble(),
                )
            } ?: requestedZoom
        val targetZoom = rendererZoom.coerceIn(position.zoomLevelMin.toDouble(), position.zoomLevelMax.toDouble())
        if (target != null) {
            val center =
                command.visibleCenterBottomInsetPx
                    ?.let { extraInset -> visibleCenterFor(target, targetZoom, extraInset) }
                    ?: target
            mapView.setCenter(LatLong(center.latitude, center.longitude))
        }
        if (targetZoom != position.zoom) {
            position.setZoom(targetZoom, false)
        }
        lastHandledCameraCommandId = command.id
        post { if (!disposed) callbacks.onCameraCommandHandled(command.id) }
    }

    /** Camera centre that puts [target] mid-way up the visible map, above [extraBottomInsetPx] of bar. */
    private fun visibleCenterFor(
        target: PhoneMapCoordinate,
        zoom: Double,
        extraBottomInsetPx: Int,
    ): PhoneMapCoordinate {
        val rendererHeightPx = mapView.height
        if (rendererHeightPx <= 0) return target
        val metersPerPixel =
            phoneGroundResolutionMetersPerPixel(
                latitudeDegrees = target.latitude,
                zoom = zoom,
                tileSizePx =
                    mapView.model.displayModel.tileSize
                        .toDouble(),
            )
        return phoneMapCenterShowingTargetAt(
            target = target,
            bearingDegrees = mapsforgeMapBearingDegrees(mapView.model.mapViewPosition.mapPosition.rotation.degrees),
            metersPerPixel = metersPerPixel,
            centerYPx = mapView.mapViewCenterY.toDouble() * rendererHeightPx,
            targetYPx =
                phoneMapVisibleCenterYPx(rendererHeightPx, mapView.visibleBottomInsetPx + extraBottomInsetPx)
                    .toDouble(),
        )
    }

    private fun publishCamera(): Boolean {
        if (disposed || !renderActive) return false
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
            val liveMapPosition = liveMapPositionOrNull()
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
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                tapCandidate = true
                tapDownX = event.x
                tapDownY = event.y
                tapDownTimeMs = event.eventTime
            }

            MotionEvent.ACTION_POINTER_DOWN -> tapCandidate = false
            MotionEvent.ACTION_MOVE -> {
                if (
                    event.pointerCount != 1 ||
                    hypot(event.x - tapDownX, event.y - tapDownY) > tapSlopPx
                ) {
                    tapCandidate = false
                }
            }

            MotionEvent.ACTION_UP -> {
                if (suppressNextMapTap) {
                    suppressNextMapTap = false
                    tapCandidate = false
                    return
                }
                val isTap =
                    tapCandidate &&
                        event.pointerCount == 1 &&
                        event.eventTime - tapDownTimeMs <= MAX_TAP_DURATION_MS
                tapCandidate = false
                if (isTap) {
                    runCatching {
                        val point = mapView.phoneMapLatLongFromScreen(event.x, event.y)
                        callbacks.onMapTap(PhoneMapCoordinate(point.latitude, point.longitude))
                    }
                }
            }

            MotionEvent.ACTION_CANCEL -> {
                tapCandidate = false
                suppressNextMapTap = false
            }
        }
    }

    private fun publishFeatureTap(
        point: LatLong,
        toleranceMeters: Double,
    ) {
        val state = latestState?.takeIf { it.isInteractive && renderer.isBaseLayerReady } ?: return
        if (disposed || !renderActive) return
        callbacks.onMapFeatureTap(
            PhoneOfflineMapFeatureQuery(
                mapFile = state.map.file,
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
    ): Int? {
        val measurement = latestState?.distanceMeasurement ?: return null
        val rotationDegrees = mapView.mapRotation.degrees.toDouble()
        val pivot = mapView.phoneMapRotationPivot()

        fun screenPoint(point: PhoneMapCoordinate): PhoneMapScreenPoint? =
            runCatching {
                phoneMapsforgeScreenPointForMapPoint(
                    point = mapView.mapViewProjection.toPixels(LatLong(point.latitude, point.longitude)),
                    pivot = pivot,
                    rotationDegrees = rotationDegrees,
                    offsetX = mapView.offsetX.toDouble(),
                    offsetY = mapView.offsetY.toDouble(),
                )
            }.getOrNull()?.let { value -> PhoneMapScreenPoint(value.x, value.y) }
        return phoneMapMeasurementHandleIndex(
            first = screenPoint(measurement.first),
            second = screenPoint(measurement.second),
            x = x,
            y = y,
            maxDistancePx = 36f * resources.displayMetrics.density,
        )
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
        publishUserCameraInput { callbacks.onUserRotation(bearing) }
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

    private fun currentReadiness(): PhoneMapViewRenderReadiness =
        PhoneMapViewRenderReadiness(
            attachedToWindow = mapView.isAttachedToWindow,
            width = mapView.width,
            height = mapView.height,
            hasWindowFocus = renderActive && mapView.hasWindowFocus(),
        )

    private companion object {
        const val MAX_TAP_DURATION_MS = 500L
        const val LOCATION_MUTATION_KEY = "phone_mapsforge_location"
    }
}

private data class PhoneMapsforgeMarkerFrame(
    val zoomLevel: Byte,
    val bounds: BoundingBox,
    val topLeft: Point,
    val rotation: Rotation,
    val matrixValues: FloatArray,
)

/** Captures Android traversal separately from Mapsforge base-layer drawing. */
internal class PhoneOfflineMapsforgeMapView(
    context: Context,
    transparentBackground: Boolean,
    private val onAndroidDrawObserved: () -> Unit,
) : MapView(context) {
    private val androidDrawObserved = AtomicBoolean(false)
    private val displayFrameObserver = Observer { updateDisplayFrameTransform() }
    private val markerMatrix = Matrix()

    /** Read by Mapsforge's layer thread, which MapView starts before this class is built. */
    @Volatile
    private var alphaFrameBuffer: PhoneMapsforgeAlphaFrameBuffer? =
        if (transparentBackground) PhoneMapsforgeAlphaFrameBuffer(this) else null

    override fun getFrameBuffer(): FrameBuffer = alphaFrameBuffer?.frameBuffer ?: super.getFrameBuffer()

    @Volatile private var displayFrame: PhoneMapsforgeMarkerFrame? = null

    var locationMarker: PhoneOfflineLocationMarker? = null
        set(value) {
            field = value
            postInvalidateOnAnimation()
        }

    /** Bottom part of this full-height view covered by the docked tool panel (see [PhoneMapVisibleArea]). */
    var visibleBottomInsetPx = 0

    /** Constant-size markers (tap pin, hike markers), drawn on the displayed frame like the location marker. */
    private val screenMarkers = mutableListOf<PhoneOfflineScreenMarker>()

    fun addScreenMarker(marker: PhoneOfflineScreenMarker) {
        if (marker !in screenMarkers) screenMarkers += marker
        postInvalidateOnAnimation()
    }

    fun removeScreenMarker(marker: PhoneOfflineScreenMarker) {
        screenMarkers -= marker
        postInvalidateOnAnimation()
    }

    init {
        Parameters.FRACTIONAL_ZOOM = true
        // Set before the first layout and before observers, so the first frame buffer uses it.
        model.frameBufferModel.overdrawFactor = PHONE_MAPSFORGE_OVERDRAW_FACTOR
        if (transparentBackground) {
            model.displayModel.setBackgroundColor(Color.TRANSPARENT)
            setBackgroundColor(Color.TRANSPARENT)
        }
        // Run after Mapsforge's controllers, including when it swaps in an older layer frame.
        model.mapViewPosition.addObserver(displayFrameObserver)
        model.frameBufferModel.addObserver(displayFrameObserver)
        model.mapViewDimension.addObserver(displayFrameObserver)
        model.displayModel.addObserver(displayFrameObserver)
    }

    private fun updateDisplayFrameTransform() {
        if (!Parameters.ROTATION_MATRIX) return
        // Preserve the watch and Mapsforge FrameBufferController's lock order.
        synchronized(model.mapViewPosition) {
            synchronized(frameBuffer) {
                val bufferPosition = model.frameBufferModel.mapPosition
                val viewDimension = model.mapViewDimension.dimension
                if (bufferPosition != null && viewDimension != null && frameBuffer.dimension != null) {
                    val position = model.mapViewPosition
                    val camera =
                        PhoneMapsforgeDisplayFrameCamera(
                            position.mapPosition,
                            viewDimension,
                            if (model.frameBufferModel.isScaleEnabled) {
                                position.scaleFactor
                            } else {
                                Math.pow(2.0, bufferPosition.zoomLevel.toDouble())
                            },
                            position.pivot,
                            Point(position.mapViewCenterX.toDouble(), position.mapViewCenterY.toDouble()),
                        )
                    val transform =
                        PhoneMapsforgeDisplayFrameTransform(bufferPosition, camera, model.displayModel.tileSize)
                    transform.applyTo(frameBuffer)
                    val dimension = frameBuffer.dimension
                    val tileSize = model.displayModel.tileSize
                    val projection =
                        MapPosition(bufferPosition.latLong, bufferPosition.zoomLevel.toDouble(), Rotation.NULL_ROTATION)
                    displayFrame =
                        PhoneMapsforgeMarkerFrame(
                            bufferPosition.zoomLevel,
                            MapPositionUtil.getBoundingBox(
                                projection,
                                Rotation.NULL_ROTATION,
                                tileSize,
                                dimension,
                                0.5f,
                                0.5f,
                            ),
                            MapPositionUtil.getTopLeftPoint(projection, dimension, tileSize),
                            transform.rotation,
                            transform.matrixValues(dimension),
                        )
                }
            }
        }
    }

    val hasAndroidDrawObserved: Boolean
        get() = androidDrawObserved.get()

    override fun onDraw(canvas: Canvas) {
        if (androidDrawObserved.compareAndSet(false, true)) post(onAndroidDrawObserved)
        val alphaBuffer = alphaFrameBuffer
        if (alphaBuffer == null) {
            super.onDraw(canvas)
        } else {
            // super.onDraw would allocate and draw Mapsforge's own buffer, which has no alpha channel.
            alphaBuffer.draw(canvas, mapRotation)
        }
        // Match the image actually displayed, including a buffer swap while drawing it.
        val frame = displayFrame.takeIf { Parameters.ROTATION_MATRIX } ?: return
        val marker = locationMarker
        val markers = screenMarkers.toList()
        if (marker == null && markers.isEmpty()) return
        markerMatrix.setValues(frame.matrixValues)
        canvas.withMatrix(markerMatrix) {
            val graphics = AndroidGraphicFactory.createGraphicContext(canvas)
            try {
                markers.forEach { screenMarker ->
                    screenMarker.drawDisplayFrame(
                        frame.bounds,
                        frame.zoomLevel,
                        graphics,
                        frame.topLeft,
                        frame.rotation,
                    )
                }
                marker?.drawDisplayFrame(frame.bounds, frame.zoomLevel, graphics, frame.topLeft, frame.rotation)
            } finally {
                graphics.destroy()
            }
        }
    }

    override fun destroy() {
        locationMarker = null
        screenMarkers.clear()
        displayFrame = null
        model.mapViewPosition.removeObserver(displayFrameObserver)
        model.frameBufferModel.removeObserver(displayFrameObserver)
        model.mapViewDimension.removeObserver(displayFrameObserver)
        model.displayModel.removeObserver(displayFrameObserver)
        super.destroy()
        alphaFrameBuffer?.destroy()
    }
}

private fun MapView.currentCameraInside(bounds: BoundingBox?): Boolean? = bounds?.contains(model.mapViewPosition.center)

/** Keeps semantic GPX and POI overlays above the persistent base renderer layer. */
internal class PhoneOfflineMapsforgeOverlayLayers(
    private val mapView: MapView,
    private val baseLayer: () -> TileRendererLayer?,
    private val onPoiSelected: (PhoneMapPoi) -> Unit,
) {
    private val gpxLayersById = mutableMapOf<String, MutableList<Polyline>>()
    private val poiMarkersById = mutableMapOf<String, PhoneOfflinePoiMarker>()
    private val poiMarkerBitmapCache =
        mutableMapOf<PhoneMapPoiMarkerAppearanceKey, Map<PhoneMapPoiIcon, AndroidBitmap>>()
    private val routeAnalysisMarkerBitmaps =
        mapOf(
            "A" to AndroidBitmap(createRouteAnalysisMarkerBitmap("A", Color.rgb(250, 204, 21))),
            "B" to AndroidBitmap(createRouteAnalysisMarkerBitmap("B", Color.rgb(251, 146, 60))),
        )
    private val routeAnalysisMarkers = mutableMapOf<String, Marker>()
    private val pointSelectionMarkerBitmaps = mutableMapOf<PointSelectionMarkerKey, AndroidBitmap>()
    private val pointSelectionMarkers = mutableListOf<Layer>()
    private val distanceMeasurementLines = mutableListOf<Polyline>()
    private val measurementPalette = mapView.resources.phoneMapMeasurementPalette()
    private var locationAccuracyCircle: Circle? = null
    private var appliedGpxOverlays: List<PhoneMapGpxOverlay> = emptyList()
    private var appliedGpxSettings = PhoneMapGpxSettings()
    private var appliedRouteAnalysis: PhoneMapRouteAnalysis? = null
    private var appliedPointSelectionMarkers: List<PhoneMapPointSelectionMarker> = emptyList()
    private var appliedDistanceMeasurement: PhoneMapDistanceMeasurement? = null
    private var appliedPois: List<PhoneMapPoi> = emptyList()
    private var appliedPoiSettings = PhoneMapPoiSettings()
    private var appliedMapSettings = PhoneMapSettings()
    private var appliedLocation: PhoneMapLocation? = null
    private var updatePending = false
    private var disposed = false

    fun update(state: PhoneOfflineMapSurfaceState) {
        // Marker bitmaps are released on dispose, so a late update must not add markers again.
        if (disposed || (!updatePending && matchesAppliedState(state))) return
        // Even a return to the applied state must replace an older gesture-deferred update.
        updatePending = true
        PhoneMapLayerMutationCoordinator.mutateLayers(mapView, OVERLAY_MUTATION_KEY) { layers ->
            if (disposed) return@mutateLayers
            if (appliedGpxOverlays != state.gpxOverlays || appliedGpxSettings != state.gpxSettings) {
                syncGpxLayers(layers, state.gpxOverlays, state.gpxSettings)
            }
            if (appliedRouteAnalysis != state.routeAnalysis) {
                syncRouteAnalysisMarkers(layers, state.routeAnalysis)
            }
            if (appliedDistanceMeasurement != state.distanceMeasurement) {
                syncDistanceMeasurementLine(layers, state.distanceMeasurement)
            }
            if (appliedPois != state.pois || appliedPoiSettings != state.poiSettings) {
                syncPoiMarkers(layers, state.pois, state.poiSettings)
            }
            if (appliedPointSelectionMarkers != state.pointSelectionMarkers) {
                syncPointSelectionMarkers(layers, state.pointSelectionMarkers)
            }
            if (appliedMapSettings != state.mapSettings || appliedLocation != state.location) {
                syncLocationAccuracyCircle(layers, state.mapSettings, state.location)
            }
            appliedGpxOverlays = state.gpxOverlays
            appliedGpxSettings = state.gpxSettings
            appliedRouteAnalysis = state.routeAnalysis
            appliedPointSelectionMarkers = state.pointSelectionMarkers
            appliedDistanceMeasurement = state.distanceMeasurement
            appliedPois = state.pois
            appliedPoiSettings = state.poiSettings
            appliedMapSettings = state.mapSettings
            appliedLocation = state.location
            updatePending = false
        }
    }

    private fun matchesAppliedState(state: PhoneOfflineMapSurfaceState): Boolean =
        appliedGpxOverlays == state.gpxOverlays &&
            appliedGpxSettings == state.gpxSettings &&
            appliedRouteAnalysis == state.routeAnalysis &&
            appliedPointSelectionMarkers == state.pointSelectionMarkers &&
            appliedDistanceMeasurement == state.distanceMeasurement &&
            appliedPois == state.pois &&
            appliedPoiSettings == state.poiSettings &&
            appliedMapSettings == state.mapSettings &&
            appliedLocation == state.location

    fun dispose() {
        if (disposed) return
        disposed = true
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(mapView) { layers ->
            gpxLayersById.values.flatten().forEach { layer ->
                layers.remove(layer)
                layer.latLongs.clear()
            }
            gpxLayersById.clear()
            routeAnalysisMarkers.values.forEach(layers::remove)
            routeAnalysisMarkers.clear()
            // These markers are removed without onDestroy, so the cached bitmaps hold the only reference.
            routeAnalysisMarkerBitmaps.values.forEach(AndroidBitmap::decrementRefCount)
            clearDistanceMeasurementLines(layers)
            pointSelectionMarkers.forEach(layers::remove)
            pointSelectionMarkers.clear()
            pointSelectionMarkerBitmaps.values.forEach(AndroidBitmap::decrementRefCount)
            pointSelectionMarkerBitmaps.clear()
            poiMarkersById.values.forEach { marker -> removePoiMarker(layers, marker) }
            poiMarkersById.clear()
            poiMarkerBitmapCache.values.forEach { bitmaps -> bitmaps.values.forEach { it.decrementRefCount() } }
            poiMarkerBitmapCache.clear()
            locationAccuracyCircle?.let { circle -> layers.remove(circle) }
            locationAccuracyCircle = null
        }
    }

    private fun syncGpxLayers(
        layers: Layers,
        gpxOverlays: List<PhoneMapGpxOverlay>,
        gpxSettings: PhoneMapGpxSettings,
    ) {
        val overlaysById = gpxOverlays.associateBy(PhoneMapGpxOverlay::id)
        (gpxLayersById.keys - overlaysById.keys).forEach { id ->
            gpxLayersById.remove(id)?.forEach { layer ->
                layers.remove(layer)
                layer.latLongs.clear()
            }
        }
        overlaysById.values.forEach { overlay ->
            val settings = overlay.settings ?: gpxSettings
            val segments = overlay.segments.toPhoneMapGpxRenderSegments(settings)
            val current = gpxLayersById.getOrPut(overlay.id) { mutableListOf() }
            val previousOverlay = appliedGpxOverlays.firstOrNull { previous -> previous.id == overlay.id }
            val canAppendLiveTail =
                canAppendLiveGpxTail(
                    overlay = overlay,
                    previousOverlay = previousOverlay,
                    currentLayerCount = current.size,
                    segmentCount = segments.size,
                    currentSettings = settings,
                )
            while (current.size > segments.size) {
                val layer = current.removeAt(current.lastIndex)
                layers.remove(layer)
                layer.latLongs.clear()
            }
            while (current.size < segments.size) {
                current += Polyline(createTrackPaint(settings), AndroidGraphicFactory.INSTANCE)
            }
            var pointsBeforeSegment = 0
            current.forEachIndexed { index, layer ->
                if (!layers.contains(layer)) layers.add(gpxLayerInsertionIndex(layers), layer)
                val segment = segments[index]
                layer.setPaintStroke(createTrackPaint(settings, segment.colorArgb, segment.widthScale))
                val originalStartIndex =
                    overlay.segments.getOrNull(index)?.recordingStartIndex ?: pointsBeforeSegment
                val firstChangedInSegment =
                    (overlay.renderStartIndex - originalStartIndex).coerceIn(0, segment.points.size)
                if (canAppendLiveTail && firstChangedInSegment <= layer.latLongs.size) {
                    while (layer.latLongs.size > firstChangedInSegment) {
                        layer.latLongs.removeAt(layer.latLongs.lastIndex)
                    }
                    for (pointIndex in firstChangedInSegment until segment.points.size) {
                        val point = segment.points[pointIndex]
                        layer.latLongs.add(LatLong(point.latitude, point.longitude))
                    }
                } else {
                    val points = segment.points.map { point -> LatLong(point.latitude, point.longitude) }
                    if (layer.latLongs != points) {
                        layer.latLongs.clear()
                        layer.latLongs.addAll(points)
                    }
                }
                pointsBeforeSegment += segment.points.size
            }
        }
    }

    private fun canAppendLiveGpxTail(
        overlay: PhoneMapGpxOverlay,
        previousOverlay: PhoneMapGpxOverlay?,
        currentLayerCount: Int,
        segmentCount: Int,
        currentSettings: PhoneMapGpxSettings,
    ): Boolean =
        overlay.renderRevision != null &&
            previousOverlay?.renderRevision == overlay.renderBaseRevision &&
            appliedGpxSettings == currentSettings &&
            currentSettings.colorMode == PhoneMapGpxColorMode.SOLID &&
            !currentSettings.directionArrowsEnabled &&
            currentLayerCount == segmentCount

    private fun syncRouteAnalysisMarkers(
        layers: Layers,
        analysis: PhoneMapRouteAnalysis?,
    ) {
        routeAnalysisMarkers.values.forEach(layers::remove)
        routeAnalysisMarkers.clear()
        analysis ?: return

        fun addMarker(
            label: String,
            point: PhoneMapCoordinate,
        ) {
            routeAnalysisMarkers[label] =
                Marker(
                    LatLong(point.latitude, point.longitude),
                    requireNotNull(routeAnalysisMarkerBitmaps[label]),
                    0,
                    0,
                ).also(layers::add)
        }
        addMarker("A", analysis.pointA)
        analysis.pointB?.let { point -> addMarker("B", point) }
    }

    private fun syncDistanceMeasurementLine(
        layers: Layers,
        measurement: PhoneMapDistanceMeasurement?,
    ) {
        if (measurement == null) {
            clearDistanceMeasurementLines(layers)
            return
        }
        if (distanceMeasurementLines.isEmpty()) {
            val density = mapView.resources.displayMetrics.density
            distanceMeasurementLines +=
                Polyline(
                    createDistanceMeasurementPaint(
                        measurementPalette.casing,
                        PHONE_MAP_MEASUREMENT_CASING_WIDTH * density,
                    ),
                    AndroidGraphicFactory.INSTANCE,
                )
            distanceMeasurementLines +=
                Polyline(
                    createDistanceMeasurementPaint(
                        measurementPalette.accent,
                        PHONE_MAP_MEASUREMENT_LINE_WIDTH * density,
                    ),
                    AndroidGraphicFactory.INSTANCE,
                )
            distanceMeasurementLines.forEach(layers::add)
        }
        val points =
            listOf(
                LatLong(measurement.first.latitude, measurement.first.longitude),
                LatLong(measurement.second.latitude, measurement.second.longitude),
            )
        distanceMeasurementLines.forEach { it.setPoints(points) }
    }

    private fun clearDistanceMeasurementLines(layers: Layers) {
        distanceMeasurementLines.forEach { line ->
            layers.remove(line)
            line.clear()
        }
        distanceMeasurementLines.clear()
    }

    private fun syncPointSelectionMarkers(
        layers: Layers,
        markers: List<PhoneMapPointSelectionMarker>,
    ) {
        pointSelectionMarkers.forEach(layers::remove)
        pointSelectionMarkers.clear()
        markers.forEach { marker ->
            val latLong = LatLong(marker.point.latitude, marker.point.longitude)
            val bitmapKey =
                PointSelectionMarkerKey(
                    marker.kind,
                    marker.label,
                    marker.isDraggedMeasurementEndpoint,
                    marker.colorArgb,
                )
            val bitmap =
                pointSelectionMarkerBitmaps.getOrPut(bitmapKey) {
                    AndroidBitmap(
                        createPhoneMapPointSelectionMarkerBitmap(
                            marker.kind,
                            marker.label,
                            measurementPalette,
                            marker.isDraggedMeasurementEndpoint,
                            marker.colorArgb ?: marker.kind.colorArgb,
                        ),
                    )
                }
            // A plain Mapsforge marker would grow and blur between zoom levels.
            pointSelectionMarkers +=
                PhoneOfflineScreenMarker(
                    position = latLong,
                    bitmap = bitmap,
                    mapViewPosition = mapView.model.mapViewPosition,
                    displayFrameOwner = mapView as? PhoneOfflineMapsforgeMapView,
                ).also(layers::add)
        }
    }

    private fun syncPoiMarkers(
        layers: Layers,
        pois: List<PhoneMapPoi>,
        settings: PhoneMapPoiSettings,
    ) {
        val appearanceKey = settings.markerAppearanceKey
        val markerBitmapByIcon =
            poiMarkerBitmapCache.getOrPut(appearanceKey) {
                PhoneMapPoiIcon.entries.associateWith { icon ->
                    AndroidBitmap(mapView.context.phoneMapPoiMarkerBitmap(icon, settings))
                }
            }
        val poisById = pois.associateBy(PhoneMapPoi::id)
        (poiMarkersById.keys - poisById.keys).forEach { id ->
            poiMarkersById.remove(id)?.let { marker -> removePoiMarker(layers, marker) }
        }
        poisById.values.forEach { poi ->
            val existing = poiMarkersById[poi.id]
            if (existing?.poi == poi && existing.appearanceKey == appearanceKey) return@forEach
            if (existing != null) removePoiMarker(layers, existing)
            poiMarkersById[poi.id] =
                PhoneOfflinePoiMarker(
                    poi = poi,
                    mapView = mapView,
                    appearanceKey = appearanceKey,
                    bitmap = requireNotNull(markerBitmapByIcon[poi.icon]),
                    onPoiSelected = onPoiSelected,
                ).also(layers::add)
        }
        // Every remaining marker now uses the current appearance; markers own their own references.
        (poiMarkerBitmapCache.keys - appearanceKey).forEach { staleKey ->
            poiMarkerBitmapCache.remove(staleKey)?.values?.forEach(AndroidBitmap::decrementRefCount)
        }
    }

    private fun removePoiMarker(
        layers: Layers,
        marker: PhoneOfflinePoiMarker,
    ) {
        layers.remove(marker)
        marker.onDestroy()
    }

    private fun syncLocationAccuracyCircle(
        layers: Layers,
        mapSettings: PhoneMapSettings,
        location: PhoneMapLocation?,
    ) {
        val accuracyMeters = location?.accuracyMeters?.takeIf { it.isFinite() && it > 0f }
        if (!mapSettings.gpsAccuracyCircleEnabled || accuracyMeters == null) {
            locationAccuracyCircle?.let { circle -> layers.remove(circle) }
            locationAccuracyCircle = null
            return
        }
        val latLong = LatLong(location.latitude, location.longitude)
        val circle =
            locationAccuracyCircle
                ?: Circle(
                    latLong,
                    accuracyMeters,
                    AndroidGraphicFactory.INSTANCE.createPaint().apply {
                        setColor(Color.argb(42, 25, 118, 210))
                        setStyle(org.mapsforge.core.graphics.Style.FILL)
                    },
                    AndroidGraphicFactory.INSTANCE.createPaint().apply {
                        setColor(Color.argb(160, 25, 118, 210))
                        setStrokeWidth(2f)
                        setStyle(org.mapsforge.core.graphics.Style.STROKE)
                    },
                ).also { created ->
                    locationAccuracyCircle = created
                    layers.add(created)
                }
        circle.setLatLong(latLong)
        circle.setRadius(accuracyMeters)
    }

    private fun gpxLayerInsertionIndex(layers: Layers): Int {
        val baseIndex = baseLayer()?.let(layers::indexOf) ?: -1
        return if (baseIndex >= 0) baseIndex + 1 else layers.size()
    }

    private companion object {
        const val OVERLAY_MUTATION_KEY = "phone_mapsforge_overlays"
    }
}

internal fun List<PhoneMapRouteSegment>.toMapsforgeSegments(): List<List<LatLong>> =
    map { segment -> segment.points.map { point -> LatLong(point.latitude, point.longitude) } }
        .filter { points -> points.size >= MINIMUM_RENDERABLE_SEGMENT_POINTS }

internal fun mapsforgeViewportOrNull(
    bounds: BoundingBox?,
    zoom: Byte,
): PhoneMapViewport? =
    runCatching {
        val activeBounds = bounds ?: return null
        PhoneMapViewport(
            minLat = activeBounds.minLatitude,
            maxLat = activeBounds.maxLatitude,
            minLon = activeBounds.minLongitude,
            maxLon = activeBounds.maxLongitude,
            zoom = zoom.toInt().toDouble(),
        )
    }.getOrNull()

private class PhoneOfflinePoiMarker(
    val poi: PhoneMapPoi,
    private val mapView: MapView,
    val appearanceKey: PhoneMapPoiMarkerAppearanceKey,
    bitmap: AndroidBitmap,
    private val onPoiSelected: (PhoneMapPoi) -> Unit,
) : Marker(
        LatLong(poi.location.latitude, poi.location.longitude),
        bitmap,
        0,
        0,
    ) {
    init {
        // The cache and each marker own separate references to this shared bitmap.
        bitmap.incrementRefCount()
    }

    override fun onTap(
        tapLatLong: LatLong,
        tapXY: Point,
        viewXY: Point,
    ): Boolean {
        if (!contains(tapXY, viewXY, mapView)) return false
        onPoiSelected(poi)
        return true
    }
}

internal fun phoneMapsforgeScreenPointForMapPoint(
    point: Point,
    pivot: Point,
    rotationDegrees: Double,
    offsetX: Double = 0.0,
    offsetY: Double = 0.0,
): PhoneMapScreenPoint {
    val radians = Math.toRadians(rotationDegrees)
    val cosine = cos(radians)
    val sine = sin(radians)
    val deltaX = point.x - pivot.x
    val deltaY = point.y - pivot.y
    return PhoneMapScreenPoint(
        x = (pivot.x + deltaX * cosine - deltaY * sine + offsetX).toFloat(),
        y = (pivot.y + deltaX * sine + deltaY * cosine + offsetY).toFloat(),
    )
}

internal fun phoneMapsforgeMapPointFromScreen(
    point: Point,
    pivot: Point,
    rotationDegrees: Double,
    offsetX: Double = 0.0,
    offsetY: Double = 0.0,
): Point {
    val radians = Math.toRadians(rotationDegrees)
    val cosine = cos(radians)
    val sine = sin(radians)
    val deltaX = point.x - offsetX - pivot.x
    val deltaY = point.y - offsetY - pivot.y
    return Point(
        pivot.x + deltaX * cosine + deltaY * sine,
        pivot.y - deltaX * sine + deltaY * cosine,
    )
}

// Centre of the visible area: below a docked panel the full-height view extends out of sight.
private fun MapView.phoneMapRotationPivot(): Point =
    Point(
        width / 2.0,
        phoneMapVisibleCenterYPx(height, (this as? PhoneOfflineMapsforgeMapView)?.visibleBottomInsetPx ?: 0).toDouble(),
    )

private fun MapView.phoneMapPointFromScreen(
    x: Float,
    y: Float,
): Point =
    phoneMapsforgeMapPointFromScreen(
        point = Point(x.toDouble(), y.toDouble()),
        pivot = phoneMapRotationPivot(),
        rotationDegrees = mapRotation.degrees.toDouble(),
        offsetX = offsetX.toDouble(),
        offsetY = offsetY.toDouble(),
    )

private fun MapView.phoneMapLatLongFromScreen(
    x: Float,
    y: Float,
): LatLong {
    val mapPoint = phoneMapPointFromScreen(x, y)
    return mapViewProjection.fromPixels(mapPoint.x, mapPoint.y)
}

private fun MotionEvent.toPhoneMapsforgeTouchAction(): PhoneMapsforgeTouchAction? =
    when (actionMasked) {
        MotionEvent.ACTION_DOWN -> PhoneMapsforgeTouchAction.DOWN
        MotionEvent.ACTION_POINTER_DOWN -> PhoneMapsforgeTouchAction.POINTER_DOWN
        MotionEvent.ACTION_MOVE -> PhoneMapsforgeTouchAction.MOVE
        MotionEvent.ACTION_POINTER_UP -> PhoneMapsforgeTouchAction.POINTER_UP
        MotionEvent.ACTION_UP -> PhoneMapsforgeTouchAction.UP
        MotionEvent.ACTION_CANCEL -> PhoneMapsforgeTouchAction.CANCEL
        else -> null
    }

private fun MapView.phoneMapViewportOrNull(): PhoneMapViewport? =
    mapsforgeViewportOrNull(
        bounds = runCatching { boundingBox }.getOrNull(),
        zoom = model.mapViewPosition.zoomLevel,
    )

private fun createTrackPaint(
    settings: PhoneMapGpxSettings,
    colorArgb: Int = settings.trackColorArgb,
    widthScale: Float = 1f,
): org.mapsforge.core.graphics.Paint =
    AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(colorArgb.withAlphaPercent(settings.trackOpacityPercent))
        setStrokeWidth(settings.trackWidth * widthScale)
        setStyle(org.mapsforge.core.graphics.Style.STROKE)
    }

private fun createDistanceMeasurementPaint(
    color: Int,
    width: Float,
): org.mapsforge.core.graphics.Paint =
    AndroidGraphicFactory.INSTANCE.createPaint().apply {
        setColor(color)
        setStrokeWidth(width)
        setStrokeCap(org.mapsforge.core.graphics.Cap.ROUND)
        setStyle(org.mapsforge.core.graphics.Style.STROKE)
    }

private fun Int.withAlphaPercent(percent: Int): Int =
    Color.argb(
        (Color.alpha(this) * percent.coerceIn(0, 100)) / 100,
        Color.red(this),
        Color.green(this),
        Color.blue(this),
    )

private fun createRouteAnalysisMarkerBitmap(
    label: String,
    fillColor: Int,
): Bitmap {
    val size = 64
    val center = size / 2f
    val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            textSize = 26f
            typeface = Typeface.DEFAULT_BOLD
        }
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).apply {
        drawCircle(
            center,
            center,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillColor },
        )
        drawCircle(
            center,
            center,
            24f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 4f
            },
        )
        drawText(
            label,
            center,
            center - (textPaint.fontMetrics.ascent + textPaint.fontMetrics.descent) / 2f,
            textPaint,
        )
    }
    return bitmap
}

internal fun MapPosition.toPhoneMapCameraSnapshotOrNull(
    mapsforgeTileSizePx: Double = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX,
    mapLibrePixelRatio: Double = 1.0,
): PhoneMapCameraSnapshot? =
    runCatching {
        val groundResolution =
            phoneGroundResolutionMetersPerPixel(
                latitudeDegrees = latLong.latitude,
                zoom = zoom,
                tileSizePx = mapsforgeTileSizePx,
            )
        PhoneMapCameraSnapshot(
            latitude = latLong.latitude,
            longitude = latLong.longitude,
            zoom = phoneMapLibreZoomForGroundResolution(latLong.latitude, groundResolution, mapLibrePixelRatio),
            bearingDegrees = mapsforgeMapBearingDegrees(rotation.degrees),
            groundResolutionMetersPerPixel = groundResolution,
        )
    }.getOrNull()

private const val MINIMUM_RENDERABLE_SEGMENT_POINTS = 2

internal fun mapsforgeMapBearingDegrees(rotationDegrees: Float): Float = normalizePhoneHeadingDegrees(-rotationDegrees)

/** Finger tolerance for identifying drawn map features, matching common touch-target guidance. */
private const val PHONE_OFFLINE_MAP_FEATURE_TAP_TOLERANCE_DP = 24f

/**
 * Invisible bottom layer that receives Mapsforge's confirmed single taps only when no layer above
 * it, such as a POI marker, consumed the tap. It never consumes the tap itself.
 */
private class PhoneOfflineMapFeatureTapLayer(
    private val mapView: MapView,
    private val toleranceDp: Float,
    private val onFeatureTap: (LatLong, Double) -> Unit,
) : Layer() {
    override fun draw(
        boundingBox: BoundingBox,
        zoomLevel: Byte,
        canvas: org.mapsforge.core.graphics.Canvas,
        topLeftPoint: Point,
        rotation: Rotation,
    ) = Unit

    // Mapsforge passes layerXY = toPixels(getPosition()), which is null for a layer without a
    // position like this one, so the Java arguments must stay nullable here.
    override fun onTap(
        tapLatLong: LatLong?,
        layerXY: Point?,
        tapXY: Point?,
    ): Boolean {
        if (tapLatLong == null) return false
        runCatching {
            val metersPerPixel =
                MercatorProjection.calculateGroundResolutionWithScaleFactor(
                    tapLatLong.latitude,
                    mapView.model.mapViewPosition.scaleFactor,
                    mapView.model.displayModel.tileSize,
                )
            val tolerancePx = toleranceDp * mapView.resources.displayMetrics.density
            val toleranceMeters = metersPerPixel * tolerancePx
            if (toleranceMeters.isFinite() && toleranceMeters > 0.0) onFeatureTap(tapLatLong, toleranceMeters)
        }
        return false
    }
}

/** A point-selection bitmap is cached per kind, label and measurement drag state. */
private data class PointSelectionMarkerKey(
    val kind: PhoneMapPointSelectionMarkerKind,
    val label: String?,
    val isDraggedMeasurementEndpoint: Boolean,
    val colorArgb: Int?,
)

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
