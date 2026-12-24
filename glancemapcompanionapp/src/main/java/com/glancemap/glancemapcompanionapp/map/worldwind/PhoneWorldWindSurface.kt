package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.ComponentCallbacks2
import android.content.Context
import android.os.SystemClock
import android.util.Log
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.map.compass.normalizePhoneHeadingDegrees
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureInput
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneOnlineElevationRepository
import com.glancemap.trailcore.geo.GeoPoint
import earth.worldwind.BasicWorldWindowController
import earth.worldwind.WorldWind
import earth.worldwind.WorldWindow
import earth.worldwind.frame.Frame
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Angle.Companion.degrees
import earth.worldwind.geom.LookAt
import earth.worldwind.gesture.GestureRecognizer
import earth.worldwind.gesture.GestureState
import earth.worldwind.layer.Layer
import earth.worldwind.layer.RenderableLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.BoundingBox
import java.io.Closeable
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.microedition.khronos.opengles.GL10

private const val PHONE_WORLDWIND_TILT_MS = 350

/** Loading has pauses between its first batches, so it counts as finished only after a quiet second. */
private const val PHONE_WORLDWIND_LOAD_SETTLE_MS = 1_000L

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
internal class PhoneWorldWindWindow(
    context: Context,
    val diagnostics: PhoneWorldWindDiagnostics,
    private val onCameraChanged: (PhoneMapCameraSnapshot, Double) -> Unit,
    private val onUserPan: () -> Unit,
    private val onUserRotation: (Float) -> Unit,
    private val onGestureActive: (Boolean) -> Unit,
    private val onViewportReady: () -> Unit,
    private val onFirstGlFrame: (Long) -> Unit,
) : WorldWindow(context) {
    private val createdAt = SystemClock.elapsedRealtime()
    private var firstFrame = false

    init {
        controller =
            object : BasicWorldWindowController(this) {
                override fun applyChanges() {
                    // Only a tilt gesture changes the chosen tilt; zooming out lowers the shown tilt alone.
                    if (tilting) {
                        preferredTilt =
                            phoneWorldWindTiltAfterGesture(
                                tiltGestureStart,
                                beginLookAt.tilt.inDegrees,
                                lookAt.tilt.inDegrees,
                            )
                    }
                    placeView(lookAt)
                    requestRedraw()
                    currentLookAt.copy(lookAt)
                    publishCamera(lookAt)
                }

                override fun handleTilt(recognizer: GestureRecognizer) {
                    if (recognizer.state == GestureState.BEGAN) {
                        tiltGestureStart = preferredTilt
                        measure?.onMapGesture()
                    }
                    tilting = true
                    try {
                        super.handleTilt(recognizer)
                    } finally {
                        tilting = false
                    }
                }

                override fun handlePan(recognizer: GestureRecognizer) {
                    if (recognizer.state == GestureState.BEGAN) onUserPan()
                    super.handlePan(recognizer)
                }

                override fun handlePinch(recognizer: GestureRecognizer) {
                    if (recognizer.state == GestureState.BEGAN) measure?.onMapGesture()
                    super.handlePinch(recognizer)
                }

                override fun handleRotate(recognizer: GestureRecognizer) {
                    if (recognizer.state == GestureState.BEGAN) measure?.onMapGesture()
                    super.handleRotate(recognizer)
                    if (recognizer.state == GestureState.CHANGED) onUserRotation(lookAt.heading.inDegrees.toFloat())
                }
            }
    }

    val currentLookAt = LookAt()
    val tracksLayer = RenderableLayer("Tracks")
    val trackPaths = PhoneWorldWindTrackPaths()
    val poiLayer = PhoneWorldWindPoiLayer(context)

    /** A single tap, with its view coordinates; panning, pinching and double taps are not taps. */
    var onTap: ((Float, Float) -> Unit)? = null

    /** Two quick taps, with the view coordinates of the second. */
    var onDoubleTap: ((Float, Float) -> Unit)? = null
    val tapDetector =
        GestureDetector(
            context,
            PhoneWorldWindTapListener(
                context,
                onTap = { x, y ->
                    onTap?.invoke(x, y)
                    onTap != null
                },
                onDoubleTap = { x, y -> onDoubleTap?.invoke(x, y) },
            ),
        )
    val positionLayer = RenderableLayer("Position")
    val measureLayer = PhoneWorldWindMeasureLayer(context)
    val liveDistanceLayer = PhoneWorldWindLiveDistanceLayer(context)
    var measure: PhoneWorldWindMeasure? = null
    var pointer: PhoneWorldWindPointer? = null

    var reliefLayer: PhoneWorldWindReliefLayer? = null

    @Volatile private var touching = false
    private var tilting = false
    private var tiltGestureStart = PHONE_WORLDWIND_DEFAULT_TILT_DEGREES

    /** The tilt the user chose; the shown tilt can be lower while zoomed far out. */
    var preferredTilt = PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
    private var anchoredGround = 0.0
    private var loggedGroundTarget = Double.NaN
    private val easedLookAt = LookAt()

    /** The first finger movement not yet shown on screen, so a resting finger is never counted as a slow frame. */
    private val pendingMoveNanos = AtomicLong()

    /** Activity playback flying the camera; the window then leaves the camera's height and reports to it. */
    var flyover: PhoneWorldWindFlyover? = null
    val isTouched: Boolean get() = touching
    private var paused = false

    fun applyCamera(lookAt: LookAt) {
        placeView(lookAt)
        currentLookAt.copy(lookAt)
        anchoredGround = groundElevation(lookAt)
    }

    /** Like [applyCamera], at a [ground] height that the flyover smooths itself. */
    fun flyCamera(
        lookAt: LookAt,
        ground: Double,
    ) {
        currentLookAt.copy(lookAt)
        placeView(currentLookAt)
        placeCameraAboveGround(ground)
    }

    /** Coordinates are rounded: the capture needs to compare cameras, not record an exact position. */
    fun cameraSummary(): String {
        val position = currentLookAt.position
        return String.format(
            Locale.ROOT,
            "lat=%.3f lon=%.3f range=%.0f tilt=%.1f heading=%.1f mode=%s",
            position.latitude.inDegrees,
            position.longitude.inDegrees,
            currentLookAt.range,
            currentLookAt.tilt.inDegrees,
            currentLookAt.heading.inDegrees,
            currentLookAt.altitudeMode,
        )
    }

    override fun renderFrame(frame: Frame) {
        val started = System.nanoTime()
        super.renderFrame(frame)
        diagnostics.renderFrames.record(System.nanoTime() - started)
        if (flyover?.isMoving == true) return
        if (!frame.isPickMode) pointer?.onFrame(currentLookAt)
        if (touching || currentLookAt.altitudeMode != AltitudeMode.CLAMP_TO_GROUND) return
        val anchored = anchoredGround
        val ground = groundElevation(currentLookAt)
        if (phoneWorldWindGroundMoved(anchored, ground)) {
            placeCameraAboveGround(phoneWorldWindEasedGround(anchored, ground))
            // One event per new terrain height, not one per eased frame.
            if (loggedGroundTarget.isNaN() || phoneWorldWindGroundMoved(loggedGroundTarget, ground)) {
                loggedGroundTarget = ground
                diagnostics.cameraReanchored("ground_before=$anchored ground_after=$ground")
            }
            WorldWind.requestRedraw()
        }
    }

    /** The same view as [currentLookAt], resolved at an explicit ground height while the camera eases. */
    private fun placeCameraAboveGround(ground: Double) {
        easedLookAt.copy(currentLookAt)
        easedLookAt.altitudeMode = AltitudeMode.ABSOLUTE
        easedLookAt.position.altitude = ground
        engine.cameraFromLookAtBeyondLimit(easedLookAt)
        anchoredGround = ground
    }

    fun publishCamera(lookAt: LookAt = currentLookAt) {
        val latitude =
            lookAt.position.latitude.inDegrees
                .coerceIn(-90.0, 90.0)
        val longitude =
            lookAt.position.longitude.inDegrees
                .coerceIn(-180.0, 180.0)
        onCameraChanged(
            PhoneMapCameraSnapshot(
                latitude = latitude,
                longitude = longitude,
                zoom = phoneWorldWindZoomForRange(latitude, lookAt.range),
                bearingDegrees = normalizePhoneHeadingDegrees(lookAt.heading.inDegrees.toFloat()),
            ),
            preferredTilt,
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            touching = true
            onGestureActive(true)
        }
        val handled =
            if (measure?.onTouchEvent(event) == true) {
                true
            } else {
                tapDetector.onTouchEvent(event)
                if (event.actionMasked == MotionEvent.ACTION_MOVE) pendingMoveNanos.compareAndSet(0L, System.nanoTime())
                super.onTouchEvent(event)
            }
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            touching = false
            onGestureActive(false)
        }
        return handled
    }

    override fun onResume() {
        paused = false
        removeCallbacks(releaseAfterLongPause)
        super.onResume()
    }

    override fun onPause() {
        // A movement made just before the view was hidden is not a frame waiting to be drawn.
        pendingMoveNanos.set(0L)
        measure?.reset()
        // Turning the screen off pauses the view, which would otherwise load everything again afterwards.
        keepTexturesWhilePaused(engine.renderResourceCache)
        engine.pauseKeepingElevation { super.onPause() }
        paused = true
        removeCallbacks(releaseAfterLongPause)
        if (isAttachedToWindow) postDelayed(releaseAfterLongPause, PHONE_WORLDWIND_KEEP_PAUSED_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(releaseAfterLongPause)
        super.onDetachedFromWindow()
    }

    private val releaseAfterLongPause = Runnable { releasePausedMemory("hidden") }

    private val trimWhileShown = super.componentCallbacks

    override val componentCallbacks: ComponentCallbacks2 =
        object : ComponentCallbacks2 by trimWhileShown {
            override fun onTrimMemory(level: Int) {
                trimWhileShown.onTrimMemory(level)
                if (phoneWorldWindTrimDropsPausedTextures(level)) releasePausedMemory("trim")
            }
        }

    private fun releasePausedMemory(reason: String) {
        if (!paused || !preserveEGLContextOnPause) return
        diagnostics.event("surface_memory_released", "reason=$reason")
        preserveEGLContextOnPause = false
        // GLSurfaceView gives its context up only at the moment it pauses. This pause also empties the elevation cache.
        super.onResume()
        super.onPause()
    }

    override fun onSurfaceChanged(
        unused: GL10,
        width: Int,
        height: Int,
    ) {
        super.onSurfaceChanged(unused, width, height)
        if (width > 0 && height > 0) post { onViewportReady() }
    }

    override fun onDrawFrame(unused: GL10) {
        val started = System.nanoTime()
        super.onDrawFrame(unused)
        val finished = System.nanoTime()
        diagnostics.glFrames.record(finished - started)
        val moved = pendingMoveNanos.getAndSet(0L)
        if (moved != 0L) diagnostics.movedToFrame(finished - moved)
        if (!firstFrame) {
            firstFrame = true
            val elapsed = SystemClock.elapsedRealtime() - createdAt
            post { onFirstGlFrame(elapsed) }
        }
    }
}

/** Applies the zoom-dependent tilt and the whole-globe zoom limit, then positions the camera. */
private fun PhoneWorldWindWindow.placeView(lookAt: LookAt) {
    val fitRange =
        phoneWorldWindGlobeFitRange(
            engine.camera.fieldOfView.inDegrees,
            width,
            height,
            engine.globe.equatorialRadius,
        )
    lookAt.range = lookAt.range.coerceAtMost(fitRange)
    lookAt.tilt = phoneWorldWindTiltForRange(preferredTilt, lookAt.range).degrees
    engine.cameraFromLookAtBeyondLimit(lookAt)
}

/**
 * WorldWind caps the range at twice the distance that fits the globe vertically, which still crops it
 * across a portrait screen. The view is straight down well before that cap, so the camera is raised by
 * the remainder and [lookAt] keeps the wanted range.
 */
private fun WorldWind.cameraFromLookAtBeyondLimit(lookAt: LookAt) {
    val wanted = lookAt.range
    // WorldWind lifts a camera out of the terrain, then aims it using this altitude even when clamped to
    // the ground. Left at sea level, a steep view in the mountains would look far too low.
    if (lookAt.altitudeMode == AltitudeMode.CLAMP_TO_GROUND) {
        lookAt.position.altitude =
            globe.getElevation(lookAt.position.latitude, lookAt.position.longitude)
    }
    cameraFromLookAt(lookAt)
    val remainder = wanted - lookAt.range
    if (remainder > 0.0) {
        camera.position.altitude += remainder
        lookAt.range = wanted
    }
}

internal data class PhoneWorldWindPreview(
    val map: PhoneOfflineMap?,
    val onlineProvider: OnlineMapProvider?,
    val onlineElevationEnabled: Boolean,
    val theme: PhoneOfflineThemeConfig,
    val hikingThemeEnabled: Boolean = true,
    val demSource: PhoneOfflineDemSource,
    val terrainDataVersion: Long,
    val camera: PhoneMapCameraSnapshot,
    val tiltDegrees: Double = PHONE_WORLDWIND_DEFAULT_TILT_DEGREES,
)

internal data class PhoneWorldWindLiveState(
    val tracks: List<PhoneMapRouteSegment>,
    val trackColor: Int,
    /** The shown fix, none without permission; its accuracy sizes the accuracy circle. */
    val fix: PhoneMapLocation?,
    val locationFresh: Boolean,
    val mode: PhoneMapMode,
    val compassBearingDegrees: Float,
    val cameraCommand: PhoneMapCameraCommand?,
    val mapSettings: PhoneMapSettings,
    /** Empty while POIs are hidden. */
    val pois: List<PhoneMapPoi> = emptyList(),
    val poiSettings: PhoneMapPoiSettings = PhoneMapPoiSettings(),
    /** The point chosen for a new POI, marked until it is saved or dismissed. */
    val selectedPoint: PhoneMapCoordinate? = null,
    val measure: PhoneMapMeasureInput? = null,
    val playback: ActivityPlaybackController? = null,
) {
    val location: GeoPoint? = fix?.let { GeoPoint(it.latitude, it.longitude) }
}

internal data class PhoneWorldWindCallbacks(
    val onCameraChanged: (PhoneMapCameraSnapshot, Double) -> Unit,
    val onUserPan: () -> Unit,
    val onUserRotation: (Float) -> Unit,
    val onCommandHandled: (Long) -> Unit,
    /** The terrain point under a single tap. */
    val onTerrainTap: (PhoneMapCoordinate) -> Unit = {},
    /** The visible ground under the pointer at the centre of the screen. */
    val onPointerGround: (PhoneMapCoordinate) -> Unit = {},
)

private class PhoneWorldWindResources(
    val imagery: Layer,
    val imageryOwner: Closeable?,
    val elevation: PhoneWorldWindElevation?,
    val elevationStatus: Int?,
    /** Null when online elevation is off or local elevation already covers the center. */
    val onlineStatus: PhoneWorldWindOnlineElevationStatus?,
    val diagnostics: PhoneWorldWindDiagnostics,
) : AutoCloseable {
    override fun close() {
        elevation?.close()
        imageryOwner?.close()
        diagnostics.close()
    }
}

/**
 * Resumes [window] while the screen is resumed and pauses it once when that ends. Keyed on being resumed rather
 * than on every lifecycle state, so leaving the screen pauses the view once instead of at each later state.
 * A view starts running, so one shown without ever being resumed is still paused when it goes.
 */
@Composable
private fun PhoneWorldWindLifecycleEffect(
    window: PhoneWorldWindWindow?,
    resumed: Boolean,
    diagnostics: PhoneWorldWindDiagnostics?,
) {
    val running = remember(window) { AtomicBoolean(true) }
    DisposableEffect(window, resumed) {
        val captured = diagnostics
        if (window != null && resumed) {
            window.onResume()
            running.set(true)
            captured?.event("surface_resume", window.cameraSummary())
        }
        onDispose {
            if (window != null && running.getAndSet(false)) {
                window.onPause()
                captured?.event("surface_pause", window.cameraSummary())
            }
        }
    }
}

@Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
    "TooGenericExceptionCaught",
) // Keeps the existing failure handling, branch order unchanged.
@Composable
internal fun PhoneWorldWindSurface(
    preview: PhoneWorldWindPreview,
    onlineElevation: PhoneOnlineElevationRepository,
    tiltControl: PhoneWorldWindTiltControl,
    live: PhoneWorldWindLiveState,
    callbacks: PhoneWorldWindCallbacks,
) {
    val context = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val latestCallbacks by rememberUpdatedState(callbacks)
    val tapScope = rememberCoroutineScope()
    val activity = remember(preview) { PhoneWorldWindActivity() }
    val progress by activity.progress.collectAsStateWithLifecycle()
    var gestureActive by remember(preview) { mutableStateOf(false) }
    var viewportReady by remember(preview) { mutableStateOf(false) }
    var resources by remember(preview) { mutableStateOf<PhoneWorldWindResources?>(null) }
    var failure by remember(preview) { mutableStateOf(false) }
    var window by remember(preview) { mutableStateOf<PhoneWorldWindWindow?>(null) }
    var firstFrame by remember(preview) { mutableStateOf(false) }
    LaunchedEffect(preview) {
        val map = preview.map
        val provider = preview.onlineProvider
        // With no map and no provider (No map) the terrain gets a plain surface instead of imagery.
        if (map == null && provider != null && provider.rasterTileUrlTemplate.isBlank()) {
            failure = true
            return@LaunchedEffect
        }
        val started = SystemClock.elapsedRealtime()
        var prepared: PhoneWorldWindResources? = null
        try {
            withContext(Dispatchers.IO) {
                prepared =
                    runCatching {
                        val diagnostics = PhoneWorldWindDiagnostics()
                        var offlineImagery: PhoneWorldWindMapsforgeLayer? = null
                        var onlineImagery: PhoneWorldWindMapImagery? = null
                        try {
                            offlineImagery =
                                map?.takeUnless(PhoneOfflineMap::isMbtiles)?.let {
                                    PhoneWorldWindMapsforgeLayer(
                                        context.applicationContext,
                                        it,
                                        preview.theme,
                                        preview.hikingThemeEnabled,
                                        diagnostics,
                                        activity,
                                    )
                                }
                            if (offlineImagery == null) {
                                onlineImagery =
                                    phoneWorldWindImageryWithoutMap(
                                        context.applicationContext,
                                        map,
                                        provider,
                                        diagnostics,
                                        activity,
                                    )
                            }
                            val imagery = offlineImagery?.layer ?: requireNotNull(onlineImagery).layer
                            val bounds = offlineImagery?.bounds ?: BoundingBox(-85.0, -180.0, 85.0, 180.0)
                            val repository = PhoneElevationRepository(context.applicationContext, includeFine = true)
                            val hasData = repository.hasData()
                            repository.onTileAccess = { hit, tile -> diagnostics.demAccess(hit, tile?.axisLength) }
                            repository.onTileFailure = diagnostics::demFailure
                            val centerSample =
                                if (hasData) {
                                    repository.elevationSampleAt(
                                        preview.camera.latitude,
                                        preview.camera.longitude,
                                    )
                                } else {
                                    null
                                }
                            val centerHasData = centerSample != null
                            val online = onlineElevation.takeIf { provider != null && preview.onlineElevationEnabled }
                            val resolution = phoneWorldWindDemResolutionSeconds(centerSample?.axisLen, online != null)
                            val elevation =
                                if (hasData || online != null) {
                                    PhoneWorldWindElevation(
                                        repository.takeIf { hasData },
                                        bounds,
                                        online,
                                        resolution,
                                        diagnostics,
                                        activity,
                                    )
                                } else {
                                    null
                                }
                            val status =
                                when {
                                    online != null -> null
                                    !hasData && provider != null -> R.string.phone_worldwind_online_dem_disabled
                                    !hasData -> R.string.phone_worldwind_missing_dem
                                    !centerHasData -> R.string.phone_worldwind_no_dem_here
                                    else -> null
                                }
                            val imageryOwner = offlineImagery ?: onlineImagery
                            PhoneWorldWindResources(
                                imagery,
                                imageryOwner,
                                elevation,
                                status,
                                elevation?.onlineStatus?.takeIf { online != null && !centerHasData },
                                diagnostics,
                            )
                        } catch (error: Exception) {
                            offlineImagery?.close()
                            onlineImagery?.close()
                            diagnostics.close()
                            throw error
                        }
                    }.onFailure { Log.e("PhoneWorldWind", "Unable to prepare terrain", it) }.getOrNull()
            }
            resources = prepared
            failure = prepared == null
            prepared?.diagnostics?.event("surface_preparation", "elapsed_ms=${SystemClock.elapsedRealtime() - started}")
            awaitCancellation()
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { prepared?.close() }
        }
    }
    PhoneWorldWindLifecycleEffect(window, lifecycle.isAtLeast(Lifecycle.State.RESUMED), resources?.diagnostics)

    DisposableEffect(tiltControl, failure) {
        tiltControl.visible = !failure
        onDispose { tiltControl.visible = false }
    }
    PhoneWorldWindTiltEffects(window.takeUnless { failure }, viewportReady, gestureActive, tiltControl)
    PhoneWorldWindDoubleTapZoomEffect(window.takeUnless { failure }, viewportReady, gestureActive, live.mode)
    LaunchedEffect(resources, firstFrame, progress) {
        // The ring starts empty and follows loading only once something is drawn.
        if (resources == null || !firstFrame) {
            tiltControl.startLoading()
            return@LaunchedEffect
        }
        tiltControl.updateLoading(progress.fraction)
        if (progress.complete) {
            delay(PHONE_WORLDWIND_LOAD_SETTLE_MS)
            tiltControl.finishLoading()
        }
    }
    PhoneWorldWindOverlayEffects(window, live)
    PhoneWorldWindMeasureEffects(window, live.measure)
    PhoneWorldWindPlaybackEffect(
        window,
        live.playback,
        PhoneWorldWindPlaybackReadiness(viewportReady, firstFrame, progress.complete, failure),
    )
    PhoneWorldWindPointerEffect(window, callbacks.onPointerGround, live)
    LaunchedEffect(window, live.pois, live.poiSettings, live.selectedPoint) {
        val view = window ?: return@LaunchedEffect
        view.poiLayer.update(live.pois, live.poiSettings, live.selectedPoint)
        WorldWind.requestRedraw()
    }
    // A plain No map surface takes the stronger offline relief, since it has no shading of its own.
    PhoneWorldWind3dSettingsEffects(window, live.mapSettings, offline = preview.onlineProvider == null)
    PhoneWorldWindCameraEffects(window, viewportReady, gestureActive, live) { commandId ->
        latestCallbacks.onCommandHandled(commandId)
    }
    Box(Modifier.fillMaxSize()) {
        val prepared = resources
        if (prepared != null) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { viewContext ->
                runCatching {
                    PhoneWorldWindWindow(
                        context = viewContext,
                        diagnostics = prepared.diagnostics,
                        onCameraChanged = { camera, tilt -> latestCallbacks.onCameraChanged(camera, tilt) },
                        onUserPan = { latestCallbacks.onUserPan() },
                        onUserRotation = { latestCallbacks.onUserRotation(it) },
                        onGestureActive = { gestureActive = it },
                        onViewportReady = { viewportReady = true },
                        onFirstGlFrame = { ms ->
                            firstFrame = true
                            prepared.diagnostics.event("first_gl_frame", "elapsed_ms=$ms")
                        },
                    ).also { view ->
                        view.engine.layers.clearLayers()
                        view.engine.globe.elevationModel
                            .clearCoverages()
                        view.engine.tessellator = phoneWorldWindTessellator(prepared.elevation?.coverage)
                        view.engine.globe.verticalExaggeration = phoneWorldWindExaggeration(1.0)
                        view.reliefLayer = phoneWorldWindEnableRelief(view)
                        view.engine.layers.addLayer(prepared.imagery)
                        view.engine.layers.addLayer(phoneWorldWindSkyLayer())
                        prepared.elevation?.let {
                            view.engine.globe.elevationModel
                                .addCoverage(it.coverage)
                        }
                        view.engine.layers.addLayer(view.tracksLayer)
                        view.engine.layers.addLayer(view.poiLayer.layer)
                        view.onTap = { x, y ->
                            tapScope.launch {
                                // WorldWind picks against the terrain it last drew, so the point follows the relief.
                                val picked = view.pickAsync(x, y).await()
                                val ground = picked.terrainPickedObject?.terrainPosition
                                ground?.let {
                                    latestCallbacks.onTerrainTap(
                                        PhoneMapCoordinate(it.latitude.inDegrees, it.longitude.inDegrees),
                                    )
                                }
                            }
                        }
                        view.engine.layers.addLayer(view.positionLayer)
                        phoneWorldWindSetCamera(view, preview.camera, preview.tiltDegrees)
                        prepared.diagnostics.event(
                            "surface_start",
                            "imagery=${if (preview.map != null) "offline" else "online"} ${view.cameraSummary()}",
                        )
                        window = view
                        WorldWind.requestRedraw()
                    }
                }.getOrElse { error ->
                    Log.e("PhoneWorldWind", "Unable to initialize WorldWind", error)
                    PhoneDebugCapture.log("PhoneWorldWind", "WARN init failed ${error.javaClass.simpleName}")
                    failure = true
                    View(viewContext)
                }
            })
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(start = 16.dp, top = 120.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (failure) {
                val message =
                    if (preview.onlineProvider?.styleUrl != null) {
                        R.string.phone_worldwind_vector_unavailable
                    } else {
                        R.string.phone_worldwind_unavailable
                    }
                PhoneWorldWindNotice(message)
            }
            prepared?.elevationStatus?.let { PhoneWorldWindNotice(it) }
            prepared?.onlineStatus?.let { PhoneWorldWindOnlineElevationBanner(it) }
        }
    }
}

@Composable
private fun PhoneWorldWind3dSettingsEffects(
    window: PhoneWorldWindWindow?,
    settings: PhoneMapSettings,
    offline: Boolean,
) {
    LaunchedEffect(window, settings.terrain3dReliefStrengthPercent, offline) {
        val view = window ?: return@LaunchedEffect
        val relief = view.reliefLayer ?: return@LaunchedEffect
        val strength = phoneWorldWindReliefStrength(settings.terrain3dReliefStrengthPercent, offline)
        relief.terrainLambert = strength
        relief.isEnabled = strength > 0f
        view.diagnostics.reliefStrengthChanged(settings.terrain3dReliefStrengthPercent)
        WorldWind.requestRedraw()
    }
}

@Composable
private fun PhoneWorldWindOverlayEffects(
    window: PhoneWorldWindWindow?,
    live: PhoneWorldWindLiveState,
) {
    LaunchedEffect(window, live.tracks, live.trackColor) {
        val view = window ?: return@LaunchedEffect
        view.tracksLayer.clearRenderables()
        view.tracksLayer.addAllRenderables(view.trackPaths.update(live.tracks, live.trackColor))
        WorldWind.requestRedraw()
    }
    PhoneWorldWindAccuracyCircleEffect(window, live)
    LaunchedEffect(window, live.location, live.locationFresh) {
        val view = window ?: return@LaunchedEffect
        view.positionLayer.clearRenderables()
        live.location?.let { view.positionLayer.addRenderable(phoneWorldWindLocationMarker(it, live.locationFresh)) }
        WorldWind.requestRedraw()
    }
}

/** Tilts to the next preset on request; a map gesture takes over from an unfinished animation. */
@Composable
private fun PhoneWorldWindTiltEffects(
    window: PhoneWorldWindWindow?,
    viewportReady: Boolean,
    gestureActive: Boolean,
    control: PhoneWorldWindTiltControl,
) {
    var target by remember(window) { mutableStateOf<Double?>(null) }
    DisposableEffect(window, viewportReady, control) {
        control.onCycle =
            window?.takeIf { viewportReady }?.let { view ->
                { target = phoneWorldWindNextTiltPreset(target ?: view.preferredTilt) }
            }
        onDispose { control.onCycle = null }
    }
    LaunchedEffect(window, target, gestureActive) {
        val view = window ?: return@LaunchedEffect
        val tilt = target ?: return@LaunchedEffect
        if (!gestureActive) {
            val spec = tween<Float>(PHONE_WORLDWIND_TILT_MS)
            animate(view.preferredTilt.toFloat(), tilt.toFloat(), animationSpec = spec) { value, _ ->
                view.preferredTilt = value.toDouble()
                view.applyCamera(LookAt(view.currentLookAt))
                WorldWind.requestRedraw()
            }
        }
        // Reports the tilt reached, so it survives leaving the map.
        view.publishCamera()
        target = null
    }
}

@Composable
private fun PhoneWorldWindCameraEffects(
    window: PhoneWorldWindWindow?,
    viewportReady: Boolean,
    gestureActive: Boolean,
    live: PhoneWorldWindLiveState,
    onCommandHandled: (Long) -> Unit,
) {
    LaunchedEffect(window, viewportReady, live.cameraCommand?.id) {
        val view = window ?: return@LaunchedEffect
        if (!viewportReady) return@LaunchedEffect
        val command = live.cameraCommand ?: return@LaunchedEffect
        val lookAt = phoneWorldWindCommandCamera(view.currentLookAt, command, view.width.toDouble())
        view.applyCamera(lookAt)
        view.publishCamera(lookAt)
        WorldWind.requestRedraw()
        onCommandHandled(command.id)
    }
    LaunchedEffect(window, viewportReady, live.location, live.mode, live.compassBearingDegrees, gestureActive) {
        val view = window ?: return@LaunchedEffect
        if (!viewportReady || gestureActive) return@LaunchedEffect
        val lookAt =
            phoneWorldWindFollowCamera(view.currentLookAt, live.mode, live.location, live.compassBearingDegrees)
                ?: return@LaunchedEffect
        view.applyCamera(lookAt)
        view.publishCamera(lookAt)
        WorldWind.requestRedraw()
    }
}

internal fun phoneWorldWindSetCamera(
    window: PhoneWorldWindWindow,
    camera: PhoneMapCameraSnapshot,
    tilt: Double,
) {
    val lookAt =
        LookAt().set(
            camera.latitude.degrees,
            camera.longitude.degrees,
            0.0,
            AltitudeMode.CLAMP_TO_GROUND,
            phoneWorldWindRangeMeters(camera.latitude, camera.zoom),
            camera.bearingDegrees.toDouble().degrees,
            phoneWorldWindClampedTilt(tilt).degrees,
            0.0.degrees,
        )
    window.preferredTilt = phoneWorldWindClampedTilt(tilt)
    window.applyCamera(lookAt)
    WorldWind.requestRedraw()
}

private fun phoneWorldWindEnableRelief(window: WorldWindow): PhoneWorldWindReliefLayer {
    window.engine.lightDirectionProvider = { context ->
        phoneWorldWindReliefDirection(
            context.camera.position.latitude.inRadians,
            context.camera.position.longitude.inRadians,
            context.lightDirection,
        )
    }
    // Strength comes from the 3D settings, which start with relief off.
    return PhoneWorldWindReliefLayer(0f)
        .apply { isEnabled = false }
        .also(window.engine.layers::addLayer)
}
