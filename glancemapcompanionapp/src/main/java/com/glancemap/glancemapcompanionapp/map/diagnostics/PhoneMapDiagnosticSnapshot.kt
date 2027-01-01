package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRef
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapDiagnosticSnapshotInputs(
    val mapUiState: PhoneMapUiState,
    val baseOfflineMap: PhoneOfflineMap?,
    val missingStartupOfflineMap: Boolean,
    val preferredOnlineSource: PhoneOnlineMapSource,
    val activeBaseProviderId: String,
    val activeComparisonProviderId: String?,
    val offlineMapsLoaded: Boolean,
    val offlineMaps: List<PhoneOfflineMap>,
    val offlineRendererRefs: Map<PhoneOfflineMapRendererRole, PhoneOfflineMapRendererRef>,
    val baseRuntime: MapRuntime,
    val comparisonRuntime: MapRuntime,
    val comparisonOverlayAlpha: Float,
    val cameraPublisher: PhoneMapCameraRenderer,
    val comparisonOwnsUserCamera: Boolean,
    val comparisonOwnsSemanticOverlays: Boolean,
    val offlineComparisonActive: Boolean,
    val onlineComparisonActive: Boolean,
    val comparisonOwnsFollowAndCommands: Boolean,
)

internal data class PhoneMapDiagnosticSnapshot(
    val state: PhoneMapDiagnosticState,
    val offlineMapSelections: Map<PhoneOfflineMapRendererRole, PhoneMapOfflineRevisionSelection>,
)

internal fun phoneMapDiagnosticSnapshot(inputs: PhoneMapDiagnosticSnapshotInputs): PhoneMapDiagnosticSnapshot {
    val selectedComparisonLayer = inputs.mapUiState.comparison.layer
    val diagnosticSources =
        phoneMapDiagnosticSources(
            PhoneMapDiagnosticSourceInputs(
                baseMap = inputs.baseOfflineMap,
                missingStartupOfflineMap = inputs.missingStartupOfflineMap,
                preferredOnlineSource = inputs.preferredOnlineSource,
                activeBaseProviderId = inputs.activeBaseProviderId,
                comparison = selectedComparisonLayer,
                activeComparisonProviderId = inputs.activeComparisonProviderId,
                offlineMaps = PhoneMapDiagnosticOfflineMaps(inputs.offlineMapsLoaded, inputs.offlineMaps),
            ),
        )
    val mapDiagnosticState = phoneMapDiagnosticState(inputs, diagnosticSources, selectedComparisonLayer)
    val offlineMapRevisionSelections =
        buildMap<PhoneOfflineMapRendererRole, PhoneMapOfflineRevisionSelection> {
            inputs.baseOfflineMap?.let { map ->
                put(
                    PhoneOfflineMapRendererRole.BASE,
                    PhoneMapOfflineRevisionSelection(map.selectionIdentity, diagnosticSources.requestedBase),
                )
            }
            (selectedComparisonLayer as? PhoneMapComparisonLayer.Offline)
                ?.map
                ?.let { map ->
                    put(
                        PhoneOfflineMapRendererRole.COMPARISON,
                        PhoneMapOfflineRevisionSelection(map.selectionIdentity, diagnosticSources.requestedComparison),
                    )
                }
        }

    return PhoneMapDiagnosticSnapshot(mapDiagnosticState, offlineMapRevisionSelections)
}

private fun phoneMapDiagnosticState(
    inputs: PhoneMapDiagnosticSnapshotInputs,
    diagnosticSources: PhoneMapDiagnosticSources,
    selectedComparisonLayer: PhoneMapComparisonLayer?,
): PhoneMapDiagnosticState =
    PhoneMapDiagnosticState(
        requestedBaseSourceId = diagnosticSources.requestedBase,
        effectiveBaseSourceId = diagnosticSources.effectiveBase,
        baseFallbackReason = diagnosticSources.baseFallback,
        requestedComparisonSourceId = diagnosticSources.requestedComparison,
        effectiveComparisonSourceId = diagnosticSources.effectiveComparison,
        comparisonFallbackReason = diagnosticSources.comparisonFallback,
        baseRenderer =
            inputs.baseOfflineMap?.let {
                offlineMapDiagnosticRenderer(it, PhoneOfflineMapRendererRole.BASE, inputs.offlineRendererRefs)
            } ?: mapLibreDiagnosticRenderer(
                "maplibre-base",
                inputs.baseRuntime.generation.renderer,
                inputs.baseRuntime.mapView,
            ),
        comparisonRenderer = phoneMapDiagnosticComparisonRenderer(inputs, selectedComparisonLayer),
        comparisonMode =
            when (selectedComparisonLayer) {
                null -> "none"
                is PhoneMapComparisonLayer.Online -> "online"
                is PhoneMapComparisonLayer.Offline -> "offline"
            },
        comparisonTransparencyPercent =
            inputs.mapUiState.comparison.transparencyPercent
                .takeIf { selectedComparisonLayer != null },
        appliedComparisonOpacity =
            inputs.comparisonOverlayAlpha
                .takeIf { selectedComparisonLayer != null },
        cameraAuthority =
            inputs.cameraPublisher.name
                .lowercase(),
        touchOwner = if (inputs.comparisonOwnsUserCamera) "comparison" else "base",
        overlayOwner = if (inputs.comparisonOwnsSemanticOverlays) "comparison" else "base",
        locationOwner =
            phoneMapDiagnosticLocationOwner(inputs.offlineComparisonActive, inputs.onlineComparisonActive),
        locationFollowOwner = if (inputs.comparisonOwnsFollowAndCommands) "comparison" else "base",
        followMode =
            if (inputs.mapUiState.mapMode.isOffline) {
                "offline"
            } else {
                inputs.mapUiState.mapMode.follow.name
                    .lowercase()
            },
        orientation =
            inputs.mapUiState.mapMode.orientation.name
                .lowercase(),
        panelMode =
            inputs.mapUiState.toolPanel.mode.name
                .lowercase(),
        panelTool =
            inputs.mapUiState.toolPanel.activeTool
                ?.name
                ?.lowercase() ?: "none",
        panelContent =
            inputs.mapUiState.toolPanel.contentMode.name
                .lowercase(),
        toolLauncherExpanded = inputs.mapUiState.toolLauncherExpanded,
    )

private fun phoneMapDiagnosticComparisonRenderer(
    inputs: PhoneMapDiagnosticSnapshotInputs,
    layer: PhoneMapComparisonLayer?,
): PhoneMapDiagnosticRenderer? =
    when (layer) {
        null -> null
        is PhoneMapComparisonLayer.Online ->
            mapLibreDiagnosticRenderer(
                "maplibre-comparison",
                inputs.comparisonRuntime.generation.renderer,
                inputs.comparisonRuntime.mapView,
            )
        is PhoneMapComparisonLayer.Offline ->
            offlineMapDiagnosticRenderer(layer.map, PhoneOfflineMapRendererRole.COMPARISON, inputs.offlineRendererRefs)
    }
