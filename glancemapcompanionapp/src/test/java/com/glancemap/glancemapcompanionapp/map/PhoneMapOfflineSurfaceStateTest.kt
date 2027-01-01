package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonHandover
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineCallbackActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineCallbackOwnership
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineRendererInputs
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.phoneMapOfflineBaseRendererPresentation
import com.glancemap.glancemapcompanionapp.map.offline.phoneMapOfflineBaseSurfaceState
import com.glancemap.glancemapcompanionapp.map.offline.phoneMapOfflineComparisonRendererPresentation
import com.glancemap.glancemapcompanionapp.map.offline.phoneMapOfflineComparisonSurfaceState
import com.glancemap.glancemapcompanionapp.map.playback.basePlayback
import com.glancemap.glancemapcompanionapp.map.playback.comparisonPlayback
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapOfflineSurfaceStateTest {
    private val map = PhoneOfflineMap(File("fixture.map"), "fixture")
    private val location = PhoneMapLocation(46.0, 6.0, 5f, 1L)
    private val command = PhoneMapCameraCommand(1L, zoomDelta = 1)
    private val overlay = PhoneMapGpxOverlay("route", "route", emptyList())
    private val mode = PhoneMapMode(follow = PhoneMapFollowMode.FOLLOW_LOCATION)

    @Test
    fun rendererPresentationKeepsVisibilityThemesAndZoomWithTheCurrentOwner() {
        val surfaceInputs = inputs()
        val zoomHold = PhoneMapZoomHold()
        var comparisonTheme = PhoneOfflineThemeCatalog.defaultConfig.copy(themeId = "comparison")
        val rendererInputs =
            PhoneMapOfflineRendererInputs(
                surfaceInputs = surfaceInputs,
                baseTheme = PhoneOfflineThemeCatalog.defaultConfig,
                currentComparisonTheme = { comparisonTheme },
                ownership = PhoneMapOfflineCallbackOwnership(true, true, true),
                actions = emptyActions(),
                zoomHold = zoomHold,
                visible = true,
            )
        val base = phoneMapOfflineBaseRendererPresentation(map, rendererInputs)
        val comparison = phoneMapOfflineComparisonRendererPresentation(map, rendererInputs)
        assertTrue(base.visible)
        assertTrue(comparison.visible)
        assertEquals(PhoneOfflineMapRendererRole.BASE, base.role)
        assertEquals(PhoneOfflineMapRendererRole.COMPARISON, comparison.role)
        assertNull(base.zoomHold)
        assertEquals(zoomHold, comparison.zoomHold)
        assertEquals(PhoneOfflineThemeCatalog.defaultConfig, base.state.themeConfig)
        assertEquals(comparisonTheme, comparison.state.themeConfig)

        comparisonTheme = comparisonTheme.copy(themeId = "updated")
        val restored =
            rendererInputs.copy(
                surfaceInputs = surfaceInputs.copy(comparisonOwnsFollowAndCommands = false),
                visible = false,
            )
        assertFalse(phoneMapOfflineBaseRendererPresentation(map, restored).visible)
        assertEquals(zoomHold, phoneMapOfflineBaseRendererPresentation(map, restored).zoomHold)
        val updatedComparison = phoneMapOfflineComparisonRendererPresentation(map, restored)
        assertFalse(updatedComparison.visible)
        assertNull(updatedComparison.zoomHold)
        assertEquals(comparisonTheme, updatedComparison.state.themeConfig)
    }

    @Test
    fun comparisonHandoverKeepsLocationOverlaysAndCommandsWithTheirOwner() {
        val inputs = inputs()
        val base = phoneMapOfflineBaseSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, inputs)
        val comparison = phoneMapOfflineComparisonSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, inputs)

        assertFalse(base.isInteractive)
        assertFalse(base.hasLocationPermission)
        assertNull(base.location)
        assertNull(base.cameraCommand)
        assertTrue(base.gpxOverlays.isEmpty())
        assertEquals(PhoneMapFollowMode.FREE, base.mapMode.follow)
        assertTrue(comparison.isInteractive)
        assertTrue(comparison.hasLocationPermission)
        assertEquals(location, comparison.location)
        assertEquals(command, comparison.cameraCommand)
        assertEquals(listOf(overlay), comparison.gpxOverlays)
        assertEquals(mode, comparison.mapMode)
        assertEquals(0.6f, comparison.baseLayerOpacity, 0f)

        val baseOwns =
            inputs.copy(
                comparisonOwnsUserCamera = false,
                comparisonOwnsSemanticOverlays = false,
                comparisonOwnsFollowAndCommands = false,
                offlineComparisonActive = false,
                handover = PhoneMapComparisonHandover(true, true, true, false),
            )
        val restoredBase = phoneMapOfflineBaseSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, baseOwns)
        val hiddenComparison =
            phoneMapOfflineComparisonSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, baseOwns)
        assertTrue(restoredBase.isInteractive)
        assertEquals(location, restoredBase.location)
        assertEquals(command, restoredBase.cameraCommand)
        assertEquals(listOf(overlay), restoredBase.gpxOverlays)
        assertEquals(mode, restoredBase.mapMode)
        assertFalse(hiddenComparison.isInteractive)
        assertNull(hiddenComparison.location)
        assertNull(hiddenComparison.cameraCommand)
        assertTrue(hiddenComparison.gpxOverlays.isEmpty())
        assertEquals(PhoneMapFollowMode.FREE, hiddenComparison.mapMode.follow)

        val overlap = inputs.copy(handover = PhoneMapComparisonHandover(true, true, true, true))
        val overlappingBase = phoneMapOfflineBaseSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, overlap)
        val overlappingComparison =
            phoneMapOfflineComparisonSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, overlap)
        assertEquals(listOf(overlay), overlappingBase.gpxOverlays)
        assertEquals(listOf(overlay), overlappingComparison.gpxOverlays)
        assertEquals(location, overlappingBase.location)
        assertEquals(location, overlappingComparison.location)
    }

    @Test
    fun playbackFollowsTheOverlaysAndTheMapThatOwnsTheCamera() {
        val playback = ActivityPlaybackController()
        val inputs = inputs().copy(playback = playback)
        val base = requireNotNull(inputs.basePlayback())
        val comparison = requireNotNull(inputs.comparisonPlayback())
        assertFalse(base.showsMarker)
        assertTrue(comparison.showsMarker)
        assertEquals(inputs.comparisonOwnsFollowAndCommands, comparison.movesCamera)
        assertEquals(!inputs.comparisonOwnsFollowAndCommands, base.movesCamera)
        assertFalse(comparison.hidesCamera)
        assertEquals(
            base,
            phoneMapOfflineBaseSurfaceState(map, PhoneOfflineThemeCatalog.defaultConfig, inputs).playback,
        )
    }

    @Test
    fun onlyTheBaseMapTakesTheUprightNamesSetting() {
        val theme = PhoneOfflineThemeCatalog.defaultConfig
        val off = inputs()
        val on = off.copy(mapSettings = PhoneMapSettings(offlineUprightLabelsEnabled = true))

        assertFalse(phoneMapOfflineBaseSurfaceState(map, theme, off).themeConfig.uprightLabels)
        assertEquals(theme, phoneMapOfflineBaseSurfaceState(map, theme, off).themeConfig)
        assertTrue(phoneMapOfflineBaseSurfaceState(map, theme, on).themeConfig.uprightLabels)
        // The see-through comparison map keeps names in its tiles, so they fade with it.
        assertFalse(phoneMapOfflineComparisonSurfaceState(map, theme, on).themeConfig.uprightLabels)
    }

    private fun inputs(): PhoneMapOfflineSurfaceInputs =
        PhoneMapOfflineSurfaceInputs(
            mapUiState = PhoneMapUiState(mapMode = mode, cameraCommand = command),
            mapSettings = PhoneMapSettings(),
            cameraState = { PhoneMapCameraState(defaultPhoneMapCamera) },
            gpx = GpxOverlayState(listOf(overlay), emptyList(), true, PhoneMapGpxSettings()),
            routeAnalysis = null,
            pointSelectionMarkers = emptyList(),
            distanceMeasurement = null,
            pois = emptyList(),
            poiSettings = PhoneMapPoiSettings(),
            location = MapLocationState(hasPermission = true, location = location),
            locationMarkerFresh = true,
            compassConeTrustworthy = true,
            compassPresentation = phoneMapCompassPresentation(mode, headingDegrees = null),
            compassHeading = null,
            compassRenderable = false,
            comparisonOwnsUserCamera = true,
            comparisonOwnsSemanticOverlays = true,
            comparisonOwnsFollowAndCommands = true,
            offlineComparisonActive = true,
            handover = PhoneMapComparisonHandover(true, false, true, true),
            comparisonOpacity = 0.6f,
            terrainDataVersion = 2L,
            hasElevationData = true,
        )

    private fun emptyActions() =
        PhoneMapOfflineCallbackActions(
            onBaseCameraChanged = {},
            onComparisonCameraChanged = {},
            onBaseCameraInput = {},
            onComparisonCameraInput = {},
            onLivePositionChanged = {},
            onViewportChanged = {},
            onPoiSelected = {},
            onMapTap = {},
            onMapFeatureTap = {},
            onMapLongPress = {},
            onTwoFingerTap = { _, _ -> },
            onMeasurementPointMoved = { _, _ -> },
            onMeasurementDragChanged = {},
            onUserPan = {},
            onUserRotation = {},
            onCameraCommandHandled = {},
            onBaseMapError = {},
            onComparisonMapError = {},
            onBaseFollowUnavailable = {},
            onComparisonFollowUnavailable = {},
        )
}
