package com.glancemap.glancemapcompanionapp.map.diagnostics

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassDiagnostics
import com.glancemap.glancemapcompanionapp.map.compass.normalizePhoneHeadingDegrees
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderThread
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapLibreRenderThread
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import org.maplibre.android.location.LocationComponentConstants
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.sources.GeoJsonSource

/** Poll SDK state on the UI thread only while the map is resumed and an explicit capture is active. */
@Composable
internal fun PhoneMapOrientationTelemetry(
    renderer: Any?,
    beforeSample: suspend () -> Unit = {},
    readSample: () -> PhoneMapOrientationRenderSample?,
) {
    val currentBeforeSample by rememberUpdatedState(beforeSample)
    val currentReadSample by rememberUpdatedState(readSample)
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(renderer, lifecycleOwner) {
        if (renderer == null) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            PhoneDebugCapture.state
                .map { state -> state.sessionId.takeIf { state.active } }
                .distinctUntilChanged()
                .collectLatest { sessionId ->
                    if (sessionId == null) return@collectLatest
                    val diagnostics = PhoneMapOrientationDiagnostics()
                    while (isActive) {
                        currentBeforeSample()
                        currentReadSample()?.let { render ->
                            diagnostics.record(
                                sessionId,
                                SystemClock.elapsedRealtime(),
                                PhoneCompassDiagnostics.orientationSample(sessionId),
                                render,
                            )
                        }
                        delay(250L)
                    }
                }
        }
    }
}

/**
 * [PhoneMapOrientationTelemetry] for a MapLibre map, with a [PhoneMapLibreMarkerReader] that asks the map's render
 * thread first, so that a capture never makes the UI thread wait for a long MapLibre frame.
 */
@Composable
internal fun PhoneMapLibreOrientationTelemetry(
    mapView: MapView?,
    renderer: Any?,
    readSample: (PhoneMapLibreMarkerReader) -> PhoneMapOrientationRenderSample?,
) {
    val markerReader = remember(mapView) { PhoneMapLibreMarkerReader(mapView?.phoneMapLibreRenderThread()) }
    PhoneMapOrientationTelemetry(
        renderer = renderer,
        beforeSample = markerReader::checkRenderThread,
        readSample = { readSample(markerReader) },
    )
}

/**
 * Reads the MapLibre location marker's compass bearing for the capture. `querySourceFeatures` waits on the UI
 * thread until MapLibre's render thread answers, and a heavy style (Open Waters: Seamap on a Galaxy S8 Active)
 * can hold that thread for 10 seconds or more, which froze the whole screen while a capture ran. MapLibre's frame
 * listeners report such a frame too late to rely on. The marker is therefore read only right after the render
 * thread has answered [checkRenderThread], and never on a style that brings its own layers; meanwhile the last
 * reading is reported with its own age (`markerAgeMs`), so the observation does not flip between values while the
 * map moves. Every member runs on the UI thread.
 */
internal class PhoneMapLibreMarkerReader(
    private val renderThread: PhoneMapLibreRenderThread?,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private var renderThreadIdle = false
    private var lastReading: PhoneMapOrientationMarker? = null

    suspend fun checkRenderThread() {
        renderThreadIdle = false
        renderThreadIdle = renderThread?.awaitIdle(RENDER_THREAD_ANSWER_MS) == true
    }

    fun read(
        style: Style?,
        mapBearing: Float?,
        animationEnabled: Boolean,
    ): PhoneMapOrientationMarker {
        val bringsOwnLayers = style?.uri?.startsWith("http") == true
        return when {
            bringsOwnLayers -> PhoneMapOrientationMarker(observedVia = "heavy_style")
            !renderThreadIdle -> lastReading ?: PhoneMapOrientationMarker(observedVia = "render_busy")
            else -> readSource(style, mapBearing, animationEnabled).also { lastReading = it }
        }
    }

    private fun readSource(
        style: Style?,
        mapBearing: Float?,
        animationEnabled: Boolean,
    ): PhoneMapOrientationMarker {
        // MapLibre 13.6.1 animates this numeric source property; never serialize feature geometry.
        val worldBearing =
            style
                ?.takeIf { it.isFullyLoaded }
                ?.getSourceAs<GeoJsonSource>(LocationComponentConstants.LOCATION_SOURCE)
                ?.querySourceFeatures(null)
                ?.firstOrNull()
                ?.getNumberProperty("mapbox-property-compass-bearing")
                ?.toFloat()
        return PhoneMapOrientationMarker(
            screenDegrees =
                if (worldBearing?.isFinite() == true && mapBearing != null) {
                    normalizePhoneHeadingDegrees(worldBearing - mapBearing)
                } else {
                    null
                },
            observedVia = if (worldBearing == null) "source_unavailable" else "maplibre_source",
            animationEnabled = animationEnabled,
            sampleElapsedMs = nowMs(),
        )
    }

    fun MapLibreMap.orientationDiagnosticSample(
        renderer: String,
        mapMode: PhoneMapMode,
        requestedMapDegrees: Float,
        markerExpected: Boolean,
        cameraControl: String,
    ): PhoneMapOrientationRenderSample {
        val bearing = runCatching { cameraPosition.bearing.toFloat() }.getOrNull()
        val marker =
            runCatching {
                val component = locationComponent
                when {
                    !markerExpected -> PhoneMapOrientationMarker(observedVia = "not_owner_or_no_permission")
                    !component.isLocationComponentActivated || !component.isLocationComponentEnabled ->
                        PhoneMapOrientationMarker(observedVia = "disabled")
                    component.renderMode != RenderMode.COMPASS -> PhoneMapOrientationMarker(observedVia = "no_compass")
                    else ->
                        read(
                            style = style,
                            mapBearing = bearing,
                            animationEnabled = component.getLocationComponentOptions().compassAnimationEnabled(),
                        )
                }
            }.getOrElse { PhoneMapOrientationMarker(observedVia = "read_failed") }
        return PhoneMapOrientationRenderSample(renderer, mapMode, requestedMapDegrees, bearing, marker, cameraControl)
    }
}

/** Longer than a normal frame, so a map in motion is still read; no more than a pause in the capture's own polling. */
private const val RENDER_THREAD_ANSWER_MS = 100L
