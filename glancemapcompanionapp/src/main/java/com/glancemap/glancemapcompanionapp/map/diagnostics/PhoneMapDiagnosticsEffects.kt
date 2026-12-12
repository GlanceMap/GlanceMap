package com.glancemap.glancemapcompanionapp.map.diagnostics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocationSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderDiagnostics
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

internal data class PhoneMapFeatureDiagnosticInputs(
    val overlays: List<PhoneMapGpxOverlay> = emptyList(),
    val gpxLoading: Boolean = false,
    val markerCount: Int = 0,
    val measurementActive: Boolean = false,
    val routeAnalysis: PhoneMapRouteAnalysis? = null,
    val selectingPointB: Boolean = false,
    val routePointSelectionPhase: () -> PhoneMapPointSelectionPhase? = { null },
    val poiCreationActive: Boolean = false,
    val searchSelected: Boolean = false,
)

internal data class PhoneMapFeatureDiagnosticSummary(
    val visibleGpxPointCount: Int,
    val selectionMarkerCount: Int,
    val measurementEndpointCount: Int,
    val routeAnalysisPointCount: Int,
    val selectionPhase: String,
)

internal fun phoneMapFeatureDiagnosticSummary(
    inputs: PhoneMapFeatureDiagnosticInputs,
): PhoneMapFeatureDiagnosticSummary {
    val visibleGpxPointCount = inputs.overlays.sumOf { overlay -> overlay.segments.sumOf { it.points.size } }
    val measurementEndpointCount = if (inputs.measurementActive) 2 else 0
    val routeAnalysisPointCount = inputs.routeAnalysis?.let { if (it.pointB == null) 1 else 2 } ?: 0
    val selectionPhase =
        when {
            inputs.selectingPointB -> "route_analysis_point_b"
            routeAnalysisPointCount > 0 -> "route_analysis_complete"
            inputs.routePointSelectionPhase() != null ->
                inputs.routePointSelectionPhase()?.name?.lowercase() ?: "none"
            inputs.poiCreationActive -> "poi_location"
            inputs.searchSelected -> "search_result"
            else -> "none"
        }
    return PhoneMapFeatureDiagnosticSummary(
        visibleGpxPointCount,
        inputs.markerCount - measurementEndpointCount,
        measurementEndpointCount,
        routeAnalysisPointCount,
        selectionPhase,
    )
}

internal data class PhoneMapCaptureDiagnosticsState(
    val sessionId: Long,
    val active: Boolean,
    val currentSessionId: () -> Long,
    val currentActive: () -> Boolean,
    val currentGpxLoading: () -> Boolean,
)

@Composable
internal fun PhoneMapDiagnosticsEffects(
    snapshotInputs: PhoneMapDiagnosticSnapshotInputs,
    capture: PhoneMapCaptureDiagnosticsState,
    features: PhoneMapFeatureDiagnosticInputs,
    mapLocationSource: PhoneMapLocationSource,
) {
    val snapshot = phoneMapDiagnosticSnapshot(snapshotInputs)
    val mapDiagnosticState = snapshot.state
    val offlineMapRevisionSelections = snapshot.offlineMapSelections
    LaunchedEffect(mapDiagnosticState, offlineMapRevisionSelections, capture.sessionId, capture.active) {
        PhoneMapStateDiagnostics.record(
            state = mapDiagnosticState,
            captureSessionId = capture.currentSessionId(),
            captureActive = capture.currentActive(),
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
    LaunchedEffect(capture.sessionId, capture.active, mapLocationSource) {
        if (capture.currentActive()) {
            PhoneMapLibreRenderDiagnostics.publishCaptureSnapshot()
            mapLocationSource.publishCaptureSnapshot()
            while (isActive) {
                delay(5_000L)
                PhoneDebugCapture.checkpoint()
            }
        }
    }
    PhoneMapFeatureDiagnosticsEffects(features, capture, mapDiagnosticState.overlayOwner)
}

@Composable
private fun PhoneMapFeatureDiagnosticsEffects(
    features: PhoneMapFeatureDiagnosticInputs,
    capture: PhoneMapCaptureDiagnosticsState,
    overlayOwner: String,
) {
    val summary = phoneMapFeatureDiagnosticSummary(features)
    LaunchedEffect(
        capture.sessionId,
        capture.active,
        features.gpxLoading,
        features.overlays.size,
        summary.visibleGpxPointCount,
        overlayOwner,
    ) {
        if (capture.currentActive()) {
            PhoneDebugCapture.log(
                "PhoneMapFeature",
                "event=gpx_overlay_state loading=${capture.currentGpxLoading()} tracks=${features.overlays.size} " +
                    "points=${summary.visibleGpxPointCount} owner=$overlayOwner",
            )
        }
    }
    LaunchedEffect(
        capture.sessionId,
        capture.active,
        summary.selectionMarkerCount,
        summary.selectionPhase,
        summary.routeAnalysisPointCount,
        summary.measurementEndpointCount,
        overlayOwner,
    ) {
        if (capture.currentActive()) {
            PhoneDebugCapture.log(
                "PhoneMapFeature",
                "event=map_selection_state phase=${summary.selectionPhase} markers=${summary.selectionMarkerCount} " +
                    "route_analysis_points=${summary.routeAnalysisPointCount} " +
                    "measurement_endpoints=${summary.measurementEndpointCount} owner=$overlayOwner",
            )
        }
    }
}
