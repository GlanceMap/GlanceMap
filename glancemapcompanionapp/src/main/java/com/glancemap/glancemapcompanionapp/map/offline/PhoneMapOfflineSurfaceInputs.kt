package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonHandover
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapSurfaceState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.playback.basePlayback
import com.glancemap.glancemapcompanionapp.map.playback.comparisonPlayback
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.weather.WeatherMapShapes

internal data class PhoneMapOfflineSurfaceInputs(
    val mapUiState: PhoneMapUiState,
    val mapSettings: PhoneMapSettings,
    /** Read in the slot of the map that needs it, so a map move does not compose the other layers again. */
    val cameraState: () -> PhoneMapCameraState,
    val gpx: GpxOverlayState,
    val routeAnalysis: PhoneMapRouteAnalysis?,
    val pointSelectionMarkers: List<PhoneMapPointSelectionMarker>,
    val distanceMeasurement: PhoneMapDistanceMeasurement?,
    val pois: List<PhoneMapPoi>,
    val poiSettings: PhoneMapPoiSettings,
    val location: MapLocationState,
    val locationMarkerFresh: Boolean,
    val compassConeTrustworthy: Boolean,
    val compassPresentation: PhoneMapCompassPresentation,
    val compassHeading: Float?,
    val compassRenderable: Boolean,
    val comparisonOwnsUserCamera: Boolean,
    val comparisonOwnsSemanticOverlays: Boolean,
    val comparisonOwnsFollowAndCommands: Boolean,
    val offlineComparisonActive: Boolean,
    val handover: PhoneMapComparisonHandover,
    val comparisonOpacity: Float,
    val terrainDataVersion: Long,
    val hasElevationData: Boolean,
    val playback: ActivityPlaybackController? = null,
    /** Read in the slot of the map, like [cameraState]: sliding through the hours composes nothing else. */
    val weather: () -> WeatherMapShapes? = { null },
)

/** The mode of the map that only copies the other one's camera; the north lock holds for both. */
private fun PhoneMapOfflineSurfaceInputs.detachedMapMode(): PhoneMapMode =
    PhoneMapMode(
        follow = PhoneMapFollowMode.FREE,
        manualBearingDegrees = cameraState().camera.bearingDegrees.takeUnless { mapUiState.mapMode.northLocked },
        northLocked = mapUiState.mapMode.northLocked,
    )

/** A null [map] is No map: the same surface and overlays with no map file. */
internal fun phoneMapOfflineBaseSurfaceState(
    map: PhoneOfflineMap?,
    theme: PhoneOfflineThemeConfig,
    inputs: PhoneMapOfflineSurfaceInputs,
): PhoneOfflineMapSurfaceState {
    val cameraState = inputs.cameraState()
    val ownsFollow = inputs.comparisonOwnsFollowAndCommands
    val showOverlays = inputs.handover.baseOverlays
    val locationVisible = inputs.location.hasPermission && showOverlays
    val detachedMode = inputs.detachedMapMode()
    return PhoneOfflineMapSurfaceState(
        map = map,
        gestureMapMode = inputs.mapUiState.mapMode,
        // The see-through comparison map keeps names in its tiles, so they fade with its opacity.
        themeConfig = theme.copy(uprightLabels = inputs.mapSettings.offlineUprightLabelsEnabled),
        isInteractive = !inputs.comparisonOwnsUserCamera,
        initialCamera = cameraState.camera,
        measurementEnabled = inputs.mapSettings.distanceMeasurementEnabled && !inputs.comparisonOwnsSemanticOverlays,
        mapSettings = inputs.mapSettings,
        terrainDataVersion = inputs.terrainDataVersion,
        hasTerrainData = inputs.hasElevationData,
        cameraOverride = cameraState.cameraForSynchronization(PhoneMapCameraRenderer.BASE),
        weather = inputs.weather().takeIf { showOverlays },
        gpxOverlays = if (showOverlays) inputs.gpx.overlays else emptyList(),
        gpxSettings = inputs.gpx.settings,
        routeAnalysis = inputs.routeAnalysis.takeIf { showOverlays },
        pointSelectionMarkers = inputs.pointSelectionMarkers.takeIf { showOverlays }.orEmpty(),
        playback = inputs.basePlayback(),
        distanceMeasurement = inputs.distanceMeasurement.takeIf { showOverlays },
        pois =
            if (showOverlays) {
                inputs.pois.takeIf { inputs.mapUiState.contentVisibility.pois }.orEmpty()
            } else {
                emptyList()
            },
        poiSettings = inputs.poiSettings,
        mapMode = if (ownsFollow) detachedMode else inputs.mapUiState.mapMode,
        compassPresentation =
            if (ownsFollow) {
                phoneMapCompassPresentation(
                    mapMode = detachedMode,
                    headingDegrees = inputs.compassHeading.takeIf { showOverlays && inputs.compassRenderable },
                )
            } else {
                inputs.compassPresentation
            },
        location = inputs.location.location.takeIf { locationVisible },
        locationMarkerFresh = inputs.locationMarkerFresh && locationVisible,
        compassConeTrustworthy = inputs.compassConeTrustworthy && locationVisible,
        hasLocationPermission = locationVisible,
        cameraCommand = inputs.mapUiState.cameraCommand.takeUnless { ownsFollow },
    )
}

internal fun phoneMapOfflineComparisonSurfaceState(
    map: PhoneOfflineMap,
    theme: PhoneOfflineThemeConfig,
    inputs: PhoneMapOfflineSurfaceInputs,
): PhoneOfflineMapSurfaceState {
    val cameraState = inputs.cameraState()
    val ownsFollow = inputs.comparisonOwnsFollowAndCommands
    val showOverlays = inputs.handover.comparisonOverlays
    val locationVisible = inputs.location.hasPermission && showOverlays
    return PhoneOfflineMapSurfaceState(
        map = map,
        gestureMapMode = inputs.mapUiState.mapMode,
        themeConfig = theme,
        initialCamera = cameraState.camera,
        transparentBackground = true,
        isInteractive = inputs.offlineComparisonActive,
        measurementEnabled = inputs.mapSettings.distanceMeasurementEnabled && inputs.offlineComparisonActive,
        cameraOverride = cameraState.cameraForSynchronization(PhoneMapCameraRenderer.COMPARISON),
        mapSettings = inputs.mapSettings,
        baseLayerOpacity = inputs.comparisonOpacity,
        terrainDataVersion = 0L,
        hasTerrainData = false,
        weather = inputs.weather().takeIf { showOverlays },
        gpxOverlays = if (showOverlays) inputs.gpx.overlays else emptyList(),
        gpxSettings = inputs.gpx.settings,
        routeAnalysis = inputs.routeAnalysis.takeIf { showOverlays },
        pointSelectionMarkers = inputs.pointSelectionMarkers.takeIf { showOverlays }.orEmpty(),
        playback = inputs.comparisonPlayback(),
        distanceMeasurement = inputs.distanceMeasurement.takeIf { showOverlays },
        pois =
            if (showOverlays) {
                inputs.pois.takeIf { inputs.mapUiState.contentVisibility.pois }.orEmpty()
            } else {
                emptyList()
            },
        poiSettings = inputs.poiSettings,
        mapMode =
            if (ownsFollow) {
                inputs.mapUiState.mapMode
            } else {
                inputs.detachedMapMode()
            },
        compassPresentation = inputs.compassPresentation,
        location = inputs.location.location.takeIf { locationVisible },
        locationMarkerFresh = inputs.locationMarkerFresh && locationVisible,
        compassConeTrustworthy = inputs.compassConeTrustworthy && locationVisible,
        hasLocationPermission = locationVisible,
        cameraCommand = inputs.mapUiState.cameraCommand.takeIf { ownsFollow },
    )
}
