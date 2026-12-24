package com.glancemap.glancemapwearos.presentation.features.navigate

import android.content.res.Resources
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.core.service.diagnostics.CompassDeepTraceDiagnostics
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.core.service.diagnostics.ScreenOffActivityDiagnostics
import com.glancemap.glancemapwearos.core.service.diagnostics.isCompassTelemetryCaptureActive
import com.glancemap.glancemapwearos.core.service.location.model.LocationScreenState
import com.glancemap.glancemapwearos.core.service.location.model.isInteractive
import com.glancemap.glancemapwearos.domain.sensors.COMPASS_TELEMETRY_TAG
import com.glancemap.glancemapwearos.domain.sensors.CompassMagneticQuality
import com.glancemap.glancemapwearos.domain.sensors.CompassRenderState
import com.glancemap.glancemapwearos.domain.sensors.CompassTrackingState
import com.glancemap.glancemapwearos.domain.sensors.shortestAngleDiffDeg
import com.glancemap.glancemapwearos.presentation.features.navigate.motion.MarkerMotionTelemetry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import java.util.Locale

@Composable
internal fun rememberMarkerMotionDebugOverlayLabel(
    refreshEnabled: Boolean,
    renderStateFlow: StateFlow<CompassRenderState>,
    renderedHeadingDeg: () -> Float,
): String? {
    val resources = LocalResources.current
    var markerMotionDebugOverlayLabel by remember { mutableStateOf<String?>(null) }
    val latestRenderedHeadingDeg by rememberUpdatedState(renderedHeadingDeg)
    LaunchedEffect(refreshEnabled, renderStateFlow) {
        if (!refreshEnabled) {
            markerMotionDebugOverlayLabel = null
            return@LaunchedEffect
        }

        while (isActive) {
            ScreenOffActivityDiagnostics.recordDebugOverlayTick()
            markerMotionDebugOverlayLabel =
                MarkerMotionTelemetry.latestSnapshot().overlayLabel(resources) +
                "\n" +
                compassIntegrityDebugOverlayLabel(
                    renderState = renderStateFlow.value,
                    renderedHeadingDeg = latestRenderedHeadingDeg(),
                    resources = resources,
                )
            delay(250L)
        }
    }
    return markerMotionDebugOverlayLabel
}

internal fun shouldRefreshMarkerMotionDebugOverlay(
    gpsDebugTelemetry: Boolean,
    gpsDebugTelemetryPopupEnabled: Boolean,
    offlineMode: Boolean,
    screenState: LocationScreenState,
): Boolean =
    gpsDebugTelemetry &&
        gpsDebugTelemetryPopupEnabled &&
        !offlineMode &&
        screenState.isInteractive

internal fun compassIntegrityDebugOverlayLabel(
    renderState: CompassRenderState,
    renderedHeadingDeg: Float,
    resources: Resources,
): String {
    val state = compassDisplayedHeadingDebugState(renderState, renderedHeadingDeg)
    val display =
        when (state) {
            "held/frozen anchor" -> resources.getString(R.string.debug_held_frozen_anchor)
            "live trusted" -> resources.getString(R.string.debug_live_trusted)
            "degraded/live" -> resources.getString(R.string.debug_degraded_live)
            else -> state
        }
    return "I:${renderState.trackingState.name}(${renderState.trackingReason.telemetryToken})\n" +
        "F:${renderState.magneticFieldUt.formatDebugOrNa(1)}µT M:${renderState.magneticQuality.telemetryToken} " +
        "Q:${if (renderState.quarantineActive) "yes" else "no"}\n" +
        "D:$display B:${renderState.northBasis.telemetryToken}"
}

internal fun compassDisplayedHeadingDebugState(
    renderState: CompassRenderState,
    renderedHeadingDeg: Float,
): String {
    val visiblyHeldAnchor =
        renderState.trackingState == CompassTrackingState.DEGRADED &&
            renderState.magneticQuality == CompassMagneticQuality.INTERFERENCE &&
            kotlin.math.abs(shortestAngleDiffDeg(renderState.headingDeg, renderedHeadingDeg)) >=
            HELD_ANCHOR_DISPLAY_DELTA_DEG
    return when {
        !renderState.headingRenderable || renderState.headingSampleStale || visiblyHeldAnchor ->
            "held/frozen anchor"
        renderState.headingTrusted -> "live trusted"
        else -> "degraded/live"
    }
}

internal fun reportCompassIssueNow(
    renderState: CompassRenderState,
    renderedHeadingDeg: Float,
    renderedMapRotationDeg: Float,
    screenState: LocationScreenState,
) {
    if (!isCompassTelemetryCaptureActive()) return
    val nowElapsedMs = SystemClock.elapsedRealtime()
    val sampleAgeMs =
        renderState.headingSampleElapsedRealtimeMs
            ?.let { (nowElapsedMs - it).coerceAtLeast(0L) }
    DebugTelemetry.log(
        COMPASS_TELEMETRY_TAG,
        "user_report heading_looks_wrong " +
            "provider=${renderState.providerType.name} source=${renderState.headingSource.telemetryToken} " +
            "sourceReady=${
                renderState.headingSampleElapsedRealtimeMs != null &&
                    !renderState.headingSampleStale
            } screenState=${screenState.name} " +
            "heading=${renderState.headingDeg.formatDebug(1)} " +
            "rendered=${renderedHeadingDeg.formatDebug(1)} " +
            "mapRotation=${renderedMapRotationDeg.formatDebug(1)} " +
            "renderDelta=${compassDebugDeltaDeg(renderState.headingDeg, renderedHeadingDeg).formatDebug(1)} " +
            "headingError=${renderState.headingErrorDeg.formatDebugOrNa(1)} " +
            "conservativeError=${renderState.conservativeHeadingErrorDeg.formatDebugOrNa(1)} " +
            "sampleAgeMs=${sampleAgeMs ?: "na"} stale=${renderState.headingSampleStale} " +
            "trackingState=${renderState.trackingState.telemetryToken} " +
            "trackingReason=${renderState.trackingReason.telemetryToken} " +
            "renderable=${renderState.headingRenderable} trusted=${renderState.headingTrusted} " +
            "northBasis=${renderState.northBasis.telemetryToken} " +
            "magneticQuality=${renderState.magneticQuality.telemetryToken} " +
            "magneticInterference=${renderState.magneticInterference} " +
            "magneticFieldUt=${renderState.magneticFieldUt.formatDebugOrNa(1)} " +
            "quarantine=${renderState.quarantineActive} " +
            "display=${compassDisplayedHeadingDebugState(renderState, renderedHeadingDeg)}",
    )
    CompassDeepTraceDiagnostics.recordMarker(
        type = "heading_looks_wrong",
        detail =
            "provider=${renderState.providerType.name} source=${renderState.headingSource.telemetryToken} " +
                "target=${renderState.headingDeg.formatDebug(1)} rendered=${renderedHeadingDeg.formatDebug(1)}",
        atElapsedMs = nowElapsedMs,
    )
}

private fun compassDebugDeltaDeg(
    firstDeg: Float,
    secondDeg: Float,
): Float {
    val normalized = ((firstDeg - secondDeg + 540f) % 360f) - 180f
    return kotlin.math.abs(normalized)
}

private fun Float.formatDebug(decimals: Int): String = "%.${decimals}f".format(Locale.US, this)

private fun Float?.formatDebugOrNa(decimals: Int): String = this?.takeIf(Float::isFinite)?.formatDebug(decimals) ?: "na"

private const val HELD_ANCHOR_DISPLAY_DELTA_DEG = 15f
