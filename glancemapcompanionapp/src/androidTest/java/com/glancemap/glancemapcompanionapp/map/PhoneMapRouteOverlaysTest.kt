package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMap2DInfoOverlayInputs
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMap2DInfoOverlaySlots
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMap2DInfoOverlays
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapRouteOverlayActions
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapRouteOverlayState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapRouteOverlays
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisLeg
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisPosition
import com.glancemap.glancemapcompanionapp.map.routeanalysis.rememberPhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsViewModel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.rememberPhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapRouteOverlaysTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun infoOverlaysKeepNoticesAheadOfTheSavedRoute() {
        val offlineError = mutableStateOf<PhoneOfflineMapError?>(PhoneOfflineMapError.INVALID)
        val locationMessage = mutableStateOf<Int?>(null)
        compose.setContent {
            val context = LocalContext.current
            val viewModel = remember { PhoneRouteToolsViewModel(compose.activity.application) }
            val services = rememberPhoneMapFileServices(context)
            val preferences = rememberPhoneMapPreferences(context)
            val scope = rememberCoroutineScope()
            val ui = remember { mutableStateOf(PhoneMapUiState()) }
            val mapSettings = remember { mutableStateOf(PhoneMapSettings()) }
            val generalSettings = remember { mutableStateOf(PhoneGeneralSettings()) }
            val measurement = remember { mutableStateOf<PhoneMapDistanceMeasurement?>(null) }
            val terrainVersion = remember { mutableStateOf(0L) }
            val livePosition = remember { mutableStateOf<PhoneMapLiveMetricsPosition?>(null) }
            val renderErrors = remember { mutableStateOf(PhoneMapLibreRenderErrorState()) }
            val gpxUi = remember { mutableStateOf(PhoneMapGpxUiState()) }
            val routeTools = remember { mutableStateOf(PhoneRouteToolsUiState(message = "saved")) }
            val analysis = rememberPhoneMapRouteAnalysisState()
            val dialogs = remember { PhoneMapContentDialogState() }
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMap2DInfoOverlays(
                        inputs =
                            PhoneMap2DInfoOverlayInputs(
                                services = services,
                                preferences = preferences,
                                scope = scope,
                                routeToolsViewModel = viewModel,
                                liveRoute = null,
                                location = null,
                                liveElevation = null,
                                missingStartupOfflineMap = false,
                                activeRenderErrors = emptyList(),
                                hikeMessage = null,
                                hikeController = null,
                                dialogs = dialogs,
                            ),
                        slots =
                            PhoneMap2DInfoOverlaySlots(
                                ui = ui,
                                mapSettings = mapSettings,
                                generalSettings = generalSettings,
                                measurement = measurement,
                                terrainVersion = terrainVersion,
                                livePosition = livePosition,
                                offlineError = offlineError,
                                renderErrors = renderErrors,
                                locationMessage = locationMessage,
                                gpxUi = gpxUi,
                                routeTools = routeTools,
                                routeAnalysis = analysis,
                            ),
                    )
                }
            }
        }
        val saved = compose.onNodeWithText(compose.activity.getString(R.string.route_builder_saved))
        compose.onNodeWithText(compose.activity.getString(R.string.map_offline_map_invalid)).assertIsDisplayed()
        saved.assertDoesNotExist()
        compose.runOnIdle { offlineError.value = null }
        saved.assertIsDisplayed()
        compose.runOnIdle { locationMessage.value = R.string.map_location_outside_offline_map }
        saved.assertDoesNotExist()
        compose
            .onNodeWithText(compose.activity.getString(R.string.map_location_outside_offline_map))
            .assertIsDisplayed()
    }

    @Test
    fun savedRouteWaitsForOfflineAndLocationNotices() {
        var offlineError by mutableStateOf<PhoneOfflineMapError?>(null)
        var locationMessage by mutableStateOf<Int?>(null)
        compose.setContent {
            val viewModel = remember { PhoneRouteToolsViewModel(compose.activity.application) }
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapRouteOverlays(
                        state =
                            PhoneMapRouteOverlayState(
                                viewModel = viewModel,
                                routeTools = PhoneRouteToolsUiState(message = "saved"),
                                gpxItems = emptyList(),
                                offlineError = offlineError,
                                locationMessage = locationMessage,
                                analysis = null,
                                isMetric = true,
                                selectingPointB = false,
                            ),
                        actions = PhoneMapRouteOverlayActions({}, null, {}, {}),
                    )
                }
            }
        }
        val saved = compose.onNodeWithText(compose.activity.getString(R.string.route_builder_saved))
        saved.assertIsDisplayed()
        compose.runOnIdle { offlineError = PhoneOfflineMapError.INVALID }
        saved.assertDoesNotExist()
        compose.runOnIdle {
            offlineError = null
            locationMessage = R.string.map_location_outside_offline_map
        }
        saved.assertDoesNotExist()
        compose.runOnIdle { locationMessage = null }
        saved.assertIsDisplayed()
    }

    @Test
    fun routeAnalysisCanStartPointBSelectionAndDismissIt() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        val leg = PhoneMapRouteAnalysisLeg(1.0, 2.0, 3.0, 4.0)
        var analysis by mutableStateOf<PhoneMapRouteAnalysis?>(
            PhoneMapRouteAnalysis(
                "track",
                "Track",
                point,
                PhoneMapRouteAnalysisPosition(0, 0.5),
                startToA = leg,
                aToEnd = leg,
            ),
        )
        var selecting by mutableStateOf(false)
        val events = mutableListOf<String>()
        compose.setContent {
            val viewModel = remember { PhoneRouteToolsViewModel(compose.activity.application) }
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapRouteOverlays(
                        state =
                            PhoneMapRouteOverlayState(
                                viewModel = viewModel,
                                routeTools = PhoneRouteToolsUiState(),
                                gpxItems = emptyList(),
                                offlineError = null,
                                locationMessage = null,
                                analysis = analysis,
                                isMetric = true,
                                selectingPointB = selecting,
                            ),
                        actions =
                            PhoneMapRouteOverlayActions(
                                onRename = {},
                                onOpenHike = null,
                                onDismissAnalysis = {
                                    events += "dismiss"
                                    analysis = null
                                },
                                onSelectPointB = {
                                    events += "select"
                                    selecting = true
                                },
                            ),
                    )
                }
            }
        }
        val context = compose.activity
        compose.onNodeWithText(context.getString(R.string.map_route_analyzer_add_second_point)).performClick()
        compose.onNodeWithText(context.getString(R.string.map_route_analyzer_select_point_b)).assertExists()
        compose.onNodeWithText(context.getString(R.string.common_action_cancel)).performClick()
        compose.runOnIdle {
            assertEquals(listOf("select", "dismiss"), events)
            assertEquals(null, analysis)
        }
    }
}
