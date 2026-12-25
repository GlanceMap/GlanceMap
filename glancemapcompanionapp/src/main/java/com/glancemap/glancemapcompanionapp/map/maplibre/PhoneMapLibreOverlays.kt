package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.phoneMapGpxEndpointMarkers
import com.glancemap.glancemapcompanionapp.map.maplibre.fitGpxTrackBounds
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapGpxFitIsStillEligible
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapHillshadeOpacity
import com.glancemap.glancemapcompanionapp.map.maplibre.renderDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.maplibre.renderGpxOverlays
import com.glancemap.glancemapcompanionapp.map.maplibre.renderPointSelectionMarkers
import com.glancemap.glancemapcompanionapp.map.maplibre.renderRouteAnalysisMarkers
import com.glancemap.glancemapcompanionapp.map.maplibre.setOnlineHillshade
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.phoneMapMeasurementPalette
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.routetools.PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapShapes

internal data class GpxOverlayState(
    val overlays: List<PhoneMapGpxOverlay>,
    val segments: List<PhoneMapRouteSegment>,
    val isVisible: Boolean,
    val settings: PhoneMapGpxSettings,
    /** S and E markers at the drawn tracks' ends; empty while tracks are hidden. */
    val endpointMarkers: List<PhoneMapPointSelectionMarker> = emptyList(),
)

internal data class GpxFitCallbacks(
    val onFitted: () -> Unit,
    val onCameraInput: () -> Unit,
)

internal data class GpxFitRequest(
    val segments: List<PhoneMapRouteSegment>,
    val isRequested: Boolean,
    val isOwner: Boolean,
)

@Composable
internal fun SynchronizeOnlineHillshade(
    runtime: MapRuntime,
    enabled: Boolean,
    opacity: Float,
) {
    val effectiveOpacity = phoneMapHillshadeOpacity(enabled, opacity)
    val currentRuntime by rememberUpdatedState(runtime)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOpacity by rememberUpdatedState(effectiveOpacity)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, enabled, effectiveOpacity) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            runCatching { style.setOnlineHillshade(currentEnabled, currentOpacity) }
                .onSuccess {
                    currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.HILLSHADE)
                    PhoneDebugCapture.log(
                        "PhoneOnlineDem",
                        "event=hillshade enabled=$currentEnabled opacity=$currentOpacity " +
                            "generation=${runtime.generation.renderer}",
                    )
                }.onFailure {
                    PhoneDebugCapture.log("PhoneOnlineDem", "event=hillshade_failure category=style_update")
                }
        }
    }
}

@Composable
internal fun SynchronizeOnlineRasterOpacity(
    runtime: MapRuntime,
    opacity: Float,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, opacity) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            currentRuntime.basemapOpacity?.let { basemapOpacity ->
                basemapOpacity.apply(opacity)
                currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.BASEMAP_OPACITY)
            }
        }
    }
}

@Composable
internal fun SynchronizeGpxOverlay(
    runtime: MapRuntime,
    overlayState: GpxOverlayState,
    hasFittedGpxOverlay: Boolean,
    fitRequest: GpxFitRequest,
    callbacks: GpxFitCallbacks,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOverlayState by rememberUpdatedState(overlayState)
    val currentHasFittedGpxOverlay by rememberUpdatedState(hasFittedGpxOverlay)
    val currentFitRequest by rememberUpdatedState(fitRequest)
    val currentOnOverlayFitted by rememberUpdatedState(callbacks.onFitted)
    val currentOnCameraInput by rememberUpdatedState(callbacks.onCameraInput)

    LaunchedEffect(
        runtime.map,
        runtime.mapView,
        runtime.generation.styleReplayKey,
        overlayState.overlays,
        overlayState.isVisible,
        overlayState.settings,
        fitRequest,
    ) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { activeMap, activeMapView, style ->
            val latestOverlayState = currentOverlayState
            style.renderGpxOverlays(
                overlays = latestOverlayState.overlays,
                isVisible = latestOverlayState.isVisible,
                settings = latestOverlayState.settings,
            )
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.GPX)
            if (
                fitRequest.isRequested &&
                fitRequest.segments.isNotEmpty() &&
                phoneMapGpxFitIsStillEligible(
                    rendererIsCurrent = runtime.isCurrentIn(currentRuntime),
                    fitOwner = fitRequest.isOwner,
                    alreadyFitted = currentHasFittedGpxOverlay,
                )
            ) {
                activeMap.fitGpxTrackBounds(
                    mapView = activeMapView,
                    segments = fitRequest.segments,
                    isCurrent = {
                        phoneMapGpxFitIsStillEligible(
                            rendererIsCurrent = runtime.isCurrentIn(currentRuntime),
                            fitOwner = currentFitRequest.isOwner && currentFitRequest.isRequested,
                            alreadyFitted = currentHasFittedGpxOverlay,
                        ) &&
                            currentFitRequest.segments == fitRequest.segments
                    },
                    onFitted = currentOnOverlayFitted,
                    onCameraInput = currentOnCameraInput,
                )
            }
        }
    }
}

@Composable
internal fun SynchronizeWeatherOverlay(
    runtime: MapRuntime,
    weatherShown: () -> WeatherMapShapes?,
) {
    val weather = weatherShown()
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, weather) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.renderWeather(weather)
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.WEATHER)
        }
    }
}

@Composable
internal fun SynchronizeRouteAnalysisOverlay(
    runtime: MapRuntime,
    analysis: PhoneMapRouteAnalysis?,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, analysis) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.renderRouteAnalysisMarkers(analysis)
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.ROUTE_ANALYSIS)
        }
    }
}

@Composable
internal fun SynchronizePointSelectionOverlay(
    runtime: MapRuntime,
    markers: List<PhoneMapPointSelectionMarker>,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, markers) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, view, style ->
            style.renderPointSelectionMarkers(
                markers = markers,
                measurementPalette = view.resources.phoneMapMeasurementPalette(),
            )
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.SELECTION)
        }
    }
}

@Composable
internal fun SynchronizeDistanceMeasurementOverlay(
    runtime: MapRuntime,
    measurement: PhoneMapDistanceMeasurement?,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, measurement) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, view, style ->
            style.renderDistanceMeasurement(measurement, view.resources.phoneMapMeasurementPalette())
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.DISTANCE)
        }
    }
}

@Composable
internal fun rememberGpxOverlayState(
    gpxOverlays: List<PhoneMapGpxOverlay>,
    routePreview: PhoneMapGpxOverlay?,
    showTracks: Boolean,
    settings: PhoneMapGpxSettings,
): GpxOverlayState =
    remember(gpxOverlays, routePreview, showTracks, settings) {
        val overlays =
            gpxOverlays.filterNot { it.id == PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID } +
                listOfNotNull(routePreview)
        val isVisible = showTracks || routePreview != null
        GpxOverlayState(
            overlays = overlays,
            // A casing repeats the line it lies under.
            segments = overlays.filterNot { it.trailLook?.isCasing == true }.flatMap(PhoneMapGpxOverlay::segments),
            isVisible = isVisible,
            settings = settings,
            endpointMarkers =
                if (isVisible) {
                    phoneMapGpxEndpointMarkers(overlays, skippedIds = setOf(PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID))
                } else {
                    emptyList()
                },
        )
    }
