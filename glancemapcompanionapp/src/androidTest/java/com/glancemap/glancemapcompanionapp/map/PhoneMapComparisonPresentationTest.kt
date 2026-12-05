package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonCoordinatorSlots
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonCoordinatorSnapshot
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonHandover
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonPresentationInputs
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapComparisonEffectsState
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapComparisonPresentationInputs
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapComparisonSurfaceState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneOnlineGestureState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreActiveSource
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapComparisonPresentationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun coordinatorPresentationUsesCurrentSlotsAfterItIsCreated() {
        val ui = mutableStateOf(PhoneMapUiState())
        val settings = mutableStateOf(PhoneMapSettings())
        val poiSettings = mutableStateOf(PhoneMapPoiSettings())
        val fitted = mutableStateOf(false)
        val measurement = mutableStateOf<PhoneMapDistanceMeasurement?>(null)
        val slots =
            PhoneMapComparisonCoordinatorSlots(
                runtime = mutableStateOf(MapRuntime()),
                camera = mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera)),
                ui = ui,
                settings = settings,
                gesture = mutableStateOf(PhoneOnlineGestureState()),
                hasFittedGpx = fitted,
                analysis = mutableStateOf(null),
                poiSettings = poiSettings,
                measurement = measurement,
                poiCreationActive = mutableStateOf(false),
                livePosition = mutableStateOf(null),
                errors = mutableStateOf(PhoneMapLibreRenderErrorState()),
            )
        val snapshot =
            PhoneMapComparisonCoordinatorSnapshot(
                common = commonInputs(),
                runtime = MapRuntime(),
                tiltDegrees = 0.0,
                compassSource = PhoneCompassSensorSource(compose.activity),
                comparisonActive = true,
                fitSegments = listOf(PhoneMapRouteSegment(emptyList())),
                comparisonOwnsInitialFit = true,
                routePointSelectionPhase = null,
                location = null,
                storageMoveActive = false,
                zoomHold = PhoneMapZoomHold(),
                gestures = PhoneMapOnlineGestureActions({ false }, { _, _ -> }, {}, {}),
                camera = defaultPhoneMapCamera,
                provider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
                visible = true,
                activeSource = PhoneMapLibreActiveSource(PhoneOnlineMapSource.OPEN_STREET_MAP, null),
            )
        val presentation = phoneMapComparisonPresentationInputs(snapshot, slots)
        ui.value = ui.value.copy(contentVisibility = ui.value.contentVisibility.copy(pois = false))
        settings.value = settings.value.copy(autoRecenterEnabled = true)
        poiSettings.value = poiSettings.value.copy(popupAutoCloseEnabled = false)
        fitted.value = true

        val updated = phoneMapComparisonEffectsState(presentation)
        assertEquals(settings.value, updated.mapSettings)
        assertEquals(poiSettings.value, updated.overlays.poiSettings)
        assertTrue(updated.overlays.hasFittedGpx)
        assertFalse(updated.overlays.poisVisible)
        assertTrue(updated.fitRequest.isOwner)

        val line = PhoneMapDistanceMeasurement(PhoneMapCoordinate(46.0, 6.0), PhoneMapCoordinate(46.1, 6.1))
        measurement.value = line
        val mode = ui.value.mapMode.detachFromLocation()
        ui.value = ui.value.copy(mapMode = mode)
        val layer = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)
        val surface = phoneMapComparisonSurfaceState(snapshot, slots, layer, "credit")
        assertEquals(mode, surface.mapMode)
        assertEquals(snapshot.camera, surface.camera)
        assertEquals(line, surface.measurement)
        assertEquals(layer.source, surface.source)
        assertEquals("credit", surface.attribution)
        assertTrue(surface.active)
        assertTrue(surface.visible)
    }

    @Test
    fun presentationUsesCurrentSettingsSelectionAndHandover() {
        val runtime = MapRuntime()
        var ui = PhoneMapUiState()
        var settings = PhoneMapSettings()
        var poiSettings = PhoneMapPoiSettings()
        var fitted = false
        val shared = commonInputs()
        val inputs =
            PhoneMapComparisonPresentationInputs(
                mapView = { null },
                runtime = runtime,
                currentCameraState = { PhoneMapCameraState(defaultPhoneMapCamera) },
                common = shared,
                currentMapUiState = { ui },
                currentMapSettings = { settings },
                tiltDegrees = 0.0,
                currentUserGestureActive = { false },
                compassSource = PhoneCompassSensorSource(compose.activity),
                comparisonActive = true,
                currentHasFittedGpx = { fitted },
                fitSegments = listOf(PhoneMapRouteSegment(emptyList())),
                currentRouteAnalysis = { null },
                currentPoiSettings = { poiSettings },
                currentMeasurement = { null },
                comparisonOwnsInitialFit = true,
            )
        val first = phoneMapComparisonEffectsState(inputs)
        assertEquals(runtime, first.runtime)
        assertEquals(defaultPhoneMapCamera, first.camera)
        assertEquals(0.6f, first.opacity, 0f)
        assertTrue(first.showOverlays)
        assertTrue(first.ownsLocationFollow)
        assertTrue(first.fitRequest.isRequested)
        assertTrue(first.fitRequest.isOwner)
        assertFalse(first.overlays.hasFittedGpx)

        ui = ui.copy(contentVisibility = ui.contentVisibility.copy(pois = false))
        settings = settings.copy(autoRecenterEnabled = true)
        poiSettings = poiSettings.copy(popupAutoCloseEnabled = false)
        fitted = true
        val updated = phoneMapComparisonEffectsState(inputs)
        assertEquals(settings, updated.mapSettings)
        assertEquals(poiSettings, updated.overlays.poiSettings)
        assertTrue(updated.overlays.hasFittedGpx)
        assertFalse(updated.overlays.poisVisible)
    }

    private fun commonInputs() =
        PhoneMapOfflineSurfaceInputs(
            mapUiState = PhoneMapUiState(),
            mapSettings = PhoneMapSettings(),
            cameraState = PhoneMapCameraState(defaultPhoneMapCamera),
            gpx = GpxOverlayState(emptyList(), emptyList(), false, PhoneMapGpxSettings()),
            routeAnalysis = null,
            pointSelectionMarkers = emptyList(),
            distanceMeasurement = null,
            pois = emptyList(),
            poiSettings = PhoneMapPoiSettings(),
            location = MapLocationState(false, null),
            locationMarkerFresh = true,
            compassConeTrustworthy = true,
            compassPresentation = PhoneMapCompassPresentation(0f, null, 0f),
            compassHeading = null,
            compassRenderable = false,
            comparisonOwnsUserCamera = true,
            comparisonOwnsSemanticOverlays = true,
            comparisonOwnsFollowAndCommands = true,
            offlineComparisonActive = false,
            handover = PhoneMapComparisonHandover(true, false, true, true),
            comparisonOpacity = 0.6f,
            terrainDataVersion = 0L,
            hasElevationData = false,
        )
}
