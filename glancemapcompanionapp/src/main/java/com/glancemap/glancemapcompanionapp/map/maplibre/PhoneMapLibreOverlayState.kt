package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapComparisonBaseGpxSegments
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.playback.PhoneMapPlaybackInput
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.SynchronizePoiOverlay
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapShapes

internal data class PhoneMapLibreOverlayState(
    val runtime: MapRuntime,
    val gpx: GpxOverlayState,
    val overlaysVisible: Boolean,
    val hasFittedGpx: Boolean,
    val fitSegments: List<PhoneMapRouteSegment>,
    val routeAnalysis: PhoneMapRouteAnalysis?,
    val pois: List<PhoneMapPoi>,
    val poisVisible: Boolean,
    val poiSettings: PhoneMapPoiSettings,
    val selectionMarkers: List<PhoneMapPointSelectionMarker>,
    val measurement: PhoneMapDistanceMeasurement?,
    val playback: PhoneMapPlaybackInput? = null,
    val weather: () -> WeatherMapShapes? = { null },
)

@Composable
internal fun PhoneMapLibrePrimaryOverlays(
    state: PhoneMapLibreOverlayState,
    fitCallbacks: GpxFitCallbacks,
) {
    SynchronizePhoneTileOverlays(state.runtime)
    SynchronizePhoneNamesOverlay(state.runtime)
    SynchronizeGpxOverlay(
        runtime = state.runtime,
        overlayState =
            if (!state.overlaysVisible) {
                state.gpx.copy(
                    segments =
                        phoneMapComparisonBaseGpxSegments(
                            segments = state.gpx.segments,
                            comparisonOwnsSemanticOverlays = true,
                        ),
                    isVisible = false,
                )
            } else {
                state.gpx
            },
        hasFittedGpxOverlay = state.hasFittedGpx,
        fitRequest =
            GpxFitRequest(
                segments = state.fitSegments,
                isRequested = state.fitSegments.isNotEmpty(),
                isOwner = true,
            ),
        callbacks = fitCallbacks,
    )
    SynchronizeWeatherOverlay(
        runtime = state.runtime,
        weatherShown = { state.weather().takeIf { state.overlaysVisible } },
    )
    SynchronizeRouteAnalysisOverlay(
        runtime = state.runtime,
        analysis = state.routeAnalysis.takeIf { state.overlaysVisible },
    )
    SynchronizePoiOverlay(
        runtime = state.runtime,
        pois = state.pois,
        isVisible = state.poisVisible && state.overlaysVisible,
        settings = state.poiSettings,
    )
    SynchronizePointSelectionOverlay(
        runtime = state.runtime,
        markers = state.selectionMarkers.takeIf { state.overlaysVisible }.orEmpty(),
    )
    DriveOnlinePlayback(state.runtime, state.playback, fitCallbacks.onCameraInput)
    SynchronizeDistanceMeasurementOverlay(
        runtime = state.runtime,
        measurement = state.measurement.takeIf { state.overlaysVisible },
    )
}

@Composable
internal fun PhoneMapLibreComparisonOverlays(
    state: PhoneMapLibreOverlayState,
    fitRequest: GpxFitRequest,
    fitCallbacks: GpxFitCallbacks,
    rasterOpacity: Float,
) {
    SynchronizePhoneTileOverlays(state.runtime)
    SynchronizePhoneNamesOverlay(state.runtime)
    SynchronizeGpxOverlay(
        runtime = state.runtime,
        overlayState = state.gpx.copy(isVisible = state.gpx.isVisible && state.overlaysVisible),
        hasFittedGpxOverlay = state.hasFittedGpx,
        fitRequest = fitRequest,
        callbacks = fitCallbacks,
    )
    SynchronizeOnlineRasterOpacity(runtime = state.runtime, opacity = rasterOpacity)
    SynchronizeWeatherOverlay(
        runtime = state.runtime,
        weatherShown = { state.weather().takeIf { state.overlaysVisible } },
    )
    SynchronizeRouteAnalysisOverlay(
        runtime = state.runtime,
        analysis = state.routeAnalysis.takeIf { state.overlaysVisible },
    )
    SynchronizePoiOverlay(
        runtime = state.runtime,
        pois = state.pois,
        isVisible = state.poisVisible && state.overlaysVisible,
        settings = state.poiSettings,
    )
    SynchronizePointSelectionOverlay(
        runtime = state.runtime,
        markers = state.selectionMarkers.takeIf { state.overlaysVisible }.orEmpty(),
    )
    DriveOnlinePlayback(state.runtime, state.playback, fitCallbacks.onCameraInput)
    SynchronizeDistanceMeasurementOverlay(
        runtime = state.runtime,
        measurement = state.measurement.takeIf { state.overlaysVisible },
    )
}
