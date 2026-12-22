package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonHandover
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs
import com.glancemap.glancemapcompanionapp.map.online.PhoneMapOnlineBaseOverlayLive
import com.glancemap.glancemapcompanionapp.map.online.phoneMapOnlineBaseOverlayState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapOnlineBasePresentationTest {
    @Test
    fun baseOverlayUsesCurrentVisibilityAndFitStateWithThePresentedMapData() {
        val mode = PhoneMapMode()
        val common =
            PhoneMapOfflineSurfaceInputs(
                mapUiState = PhoneMapUiState(),
                mapSettings = PhoneMapSettings(),
                cameraState = { PhoneMapCameraState(defaultPhoneMapCamera) },
                gpx = GpxOverlayState(emptyList(), emptyList(), true, PhoneMapGpxSettings()),
                routeAnalysis = null,
                pointSelectionMarkers = emptyList(),
                distanceMeasurement = null,
                pois = emptyList(),
                poiSettings = PhoneMapPoiSettings(),
                location = MapLocationState(hasPermission = true, location = null),
                locationMarkerFresh = true,
                compassConeTrustworthy = true,
                compassPresentation = phoneMapCompassPresentation(mode, headingDegrees = null),
                compassHeading = null,
                compassRenderable = false,
                comparisonOwnsUserCamera = false,
                comparisonOwnsSemanticOverlays = false,
                comparisonOwnsFollowAndCommands = false,
                offlineComparisonActive = false,
                handover = PhoneMapComparisonHandover(true, true, true, true),
                comparisonOpacity = 0.6f,
                terrainDataVersion = 2L,
                hasElevationData = true,
            )
        val runtime = MapRuntime()
        val ui = PhoneMapUiState().let { it.copy(contentVisibility = it.contentVisibility.copy(pois = false)) }

        val live = PhoneMapOnlineBaseOverlayLive(ui, true, null, common.poiSettings, null)
        val overlay = phoneMapOnlineBaseOverlayState(common, runtime, emptyList(), live)

        assertSame(runtime, overlay.runtime)
        assertSame(common.gpx, overlay.gpx)
        assertTrue(overlay.overlaysVisible)
        assertTrue(overlay.hasFittedGpx)
        assertFalse(overlay.poisVisible)
        assertEquals(common.pointSelectionMarkers, overlay.selectionMarkers)
        assertEquals(common.distanceMeasurement, overlay.measurement)
        val measurement = PhoneMapDistanceMeasurement(PhoneMapCoordinate(46.0, 6.0), PhoneMapCoordinate(46.1, 6.1))
        val settings = common.poiSettings.copy(popupAutoCloseEnabled = false)
        val next =
            phoneMapOnlineBaseOverlayState(
                common,
                runtime,
                emptyList(),
                live.copy(
                    ui = PhoneMapUiState(),
                    hasFittedGpx = false,
                    poiSettings = settings,
                    measurement = measurement,
                ),
            )
        assertEquals(PhoneMapUiState().contentVisibility.pois, next.poisVisible)
        assertFalse(next.hasFittedGpx)
        assertEquals(settings, next.poiSettings)
        assertEquals(measurement, next.measurement)
    }
}
