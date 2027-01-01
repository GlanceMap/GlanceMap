package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import com.glancemap.glancemapwearos.presentation.features.navigate.LocationMarkerTrustPolicy
import com.glancemap.glancemapwearos.presentation.features.navigate.LocationMarkerTrustState
import com.glancemap.glancemapwearos.presentation.features.navigate.RetainedLocationAnchor
import com.glancemap.glancemapwearos.presentation.features.navigate.resolveLocationMarkerTrustReason

/** Logs, during a full diagnostics capture, why the marker became trusted or lost its trust. */
@Composable
@Suppress("FunctionNaming") // Compose naming.
internal fun MarkerTrustTelemetryEffect(
    trustState: LocationMarkerTrustState,
    anchor: RetainedLocationAnchor?,
    currentPolicy: () -> LocationMarkerTrustPolicy,
) {
    var previousState by remember { mutableStateOf<LocationMarkerTrustState?>(null) }
    LaunchedEffect(trustState) {
        val previous = previousState
        previousState = trustState
        if (previous == null || previous == trustState || !DebugTelemetry.isFullDiagnosticsCaptureEnabled()) {
            return@LaunchedEffect
        }
        val policy = currentPolicy()
        val ageMs =
            anchor
                ?.fixElapsedRealtimeMs
                ?.takeIf { it > 0L }
                ?.let { (policy.nowElapsedRealtimeMs - it).coerceAtLeast(0L) }
        val reason =
            resolveLocationMarkerTrustReason(
                retainedLocationAnchor = anchor,
                policy = policy,
                trustState = trustState,
            )
        DebugTelemetry.log(
            NAV_MARKER_TELEMETRY_TAG,
            "markerTrust old=${previous.name} new=${trustState.name} " +
                "reason=$reason ageMs=${ageMs ?: "unknown"} thresholdMs=${policy.freshnessMaxAgeMs}",
        )
    }
}
