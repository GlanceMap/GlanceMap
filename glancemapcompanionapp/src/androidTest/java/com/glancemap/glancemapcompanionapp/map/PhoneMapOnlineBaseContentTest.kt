package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.maplibre.GpxOverlayState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapLocationState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreOverlayState
import com.glancemap.glancemapcompanionapp.map.online.PhoneMapOnlineBaseActions
import com.glancemap.glancemapcompanionapp.map.online.PhoneMapOnlineBaseContent
import com.glancemap.glancemapcompanionapp.map.online.PhoneMapOnlineBaseInputs
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapOnlineBaseContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun baseContentReadsLiveStateAndComposesItsSurfaceWithoutAMapView() {
        var uiReads = 0
        var settingsReads = 0
        var overlaysRead = 0
        var surfaces = 0
        val runtime = MapRuntime()
        val settings = PhoneMapSettings()
        compose.setContent {
            val context = LocalContext.current
            val compass = remember(context) { PhoneCompassSensorSource(context) }
            val inputs =
                PhoneMapOnlineBaseInputs(
                    mapView = { null },
                    runtime = runtime,
                    locationState = MapLocationState(false, null),
                    currentMapUiState = {
                        uiReads++
                        PhoneMapUiState()
                    },
                    currentMapSettings = {
                        settingsReads++
                        settings
                    },
                    tiltDegrees = 0.0,
                    currentUserGestureActive = { false },
                    compassSource = compass,
                    compass = PhoneMapCompassPresentation(0f, null, 0f),
                    locationFresh = false,
                    compassConeTrustworthy = false,
                    showOverlays = true,
                    comparisonOwnsFollow = false,
                    comparisonOwnsOverlays = false,
                    comparisonOwnsCamera = false,
                    currentOverlays = {
                        overlaysRead++
                        PhoneMapLibreOverlayState(
                            runtime = runtime,
                            gpx = GpxOverlayState(emptyList(), emptyList(), false, PhoneMapGpxSettings()),
                            overlaysVisible = true,
                            hasFittedGpx = true,
                            fitSegments = emptyList(),
                            routeAnalysis = null,
                            pois = emptyList(),
                            poisVisible = true,
                            poiSettings = PhoneMapPoiSettings(),
                            selectionMarkers = emptyList(),
                            measurement = null,
                        )
                    },
                    storageMoveActive = false,
                    pois = emptyList(),
                    routePointSelectionPhase = null,
                    currentPoiCreationActive = { false },
                    location = null,
                    gestures = PhoneMapOnlineGestureActions({ false }, { _, _ -> }, {}, {}),
                    zoomHold = PhoneMapZoomHold(),
                    currentCameraState = { PhoneMapCameraState(defaultPhoneMapCamera) },
                )
            PhoneMapOnlineBaseContent(
                inputs = inputs,
                actions = PhoneMapOnlineBaseActions({}, {}, {}, {}, {}, {}, {}, {}),
                surface = { SideEffect { surfaces++ } },
            )
        }
        compose.runOnIdle {
            assertTrue(uiReads > 0)
            assertTrue(settingsReads > 0)
            assertTrue(overlaysRead > 0)
            assertTrue(surfaces > 0)
        }
    }
}
