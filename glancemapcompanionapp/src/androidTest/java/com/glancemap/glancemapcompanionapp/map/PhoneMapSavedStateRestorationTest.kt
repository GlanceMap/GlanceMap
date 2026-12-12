package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapDistanceMeasurement
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisHit
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisPosition
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestResult
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSavedSelection
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisTrackRevision
import com.glancemap.glancemapcompanionapp.map.routeanalysis.buildPhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.routeanalysis.rememberPhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.restorePhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.routeanalysis.savedSelection
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.search.phoneMapSearchResultSaver
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneMapSavedStateRestorationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun weatherSelectionUpdatesRestoredToolbarAndSearchSlots() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var slots: PhoneMapWeatherSelectionSlots
        restoration.setContent {
            val toolbar = rememberSaveable { mutableStateOf(false) }
            val search = rememberSaveable { mutableStateOf(false) }
            val fitted = rememberSaveable { mutableStateOf(false) }
            val picking = rememberSaveable { mutableStateOf(false) }
            val pending = rememberSaveable { mutableStateOf(false) }
            val open = rememberSaveable { mutableStateOf(false) }
            val poiActive = rememberSaveable { mutableStateOf(false) }
            val poiPoint = remember { mutableStateOf<PhoneMapCoordinate?>(null) }
            val poiDialog = remember { mutableStateOf(false) }
            val poi = remember { mutableStateOf<PhoneMapPoi?>(null) }
            val selected =
                rememberSaveable(stateSaver = phoneMapSearchResultSaver) {
                    mutableStateOf<PhoneMapSearchResult?>(null)
                }
            val ui = rememberSaveable(stateSaver = phoneMapUiStateSaver) { mutableStateOf(PhoneMapUiState()) }
            slots =
                PhoneMapWeatherSelectionSlots(
                    toolbar,
                    search,
                    fitted,
                    picking,
                    pending,
                    open,
                    poiActive,
                    poiPoint,
                    poiDialog,
                    poi,
                    selected,
                    ui,
                )
        }
        composeRule.runOnIdle {
            slots.toolbarHidden.value = true
            slots.searchOpen.value = true
            slots.discoveryPicking.value = true
        }
        val oldToolbar = slots.toolbarHidden
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle {
            assertNotSame(oldToolbar, slots.toolbarHidden)
            assertTrue(slots.toolbarHidden.value)
            assertTrue(slots.searchOpen.value)
            assertTrue(slots.discoveryPicking.value)
            enterPhoneMapWeatherSelection(slots, clearRouteAnalysis = {}, cancelSearch = {}, bearing = { 42f })
            assertFalse(slots.toolbarHidden.value)
            assertFalse(slots.searchOpen.value)
            assertFalse(slots.discoveryPicking.value)
            assertTrue(oldToolbar.value)
        }
    }

    @Test
    fun discoveryPointSelectionClearsRestoredSearchState() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var slots: PhoneMapDiscoveryPointSlots
        val point = PhoneMapCoordinate(46.0, 7.0)
        val selected = PhoneMapSearchResult("place", "Place", "Detail", point)
        restoration.setContent {
            val picking = rememberSaveable { mutableStateOf(false) }
            val pending = rememberSaveable { mutableStateOf(false) }
            val searchPoint = remember { mutableStateOf<PhoneMapCoordinate?>(null) }
            val searchSelection =
                rememberSaveable(stateSaver = phoneMapSearchResultSaver) {
                    mutableStateOf<PhoneMapSearchResult?>(null)
                }
            val poi = remember { mutableStateOf<PhoneMapPoi?>(null) }
            val fitted = rememberSaveable { mutableStateOf(false) }
            val ui = rememberSaveable(stateSaver = phoneMapUiStateSaver) { mutableStateOf(PhoneMapUiState()) }
            slots = PhoneMapDiscoveryPointSlots(picking, pending, searchPoint, searchSelection, poi, fitted, ui)
        }
        composeRule.runOnIdle {
            slots.pickingPoint.value = true
            slots.searchSelection.value = selected
        }
        val oldSearchSelection = slots.searchSelection
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle {
            assertNotSame(oldSearchSelection, slots.searchSelection)
            assertEquals(selected, slots.searchSelection.value)
            assertTrue(slots.pickingPoint.value)
            selectPhoneMapDiscoveryPoint(point, slots, submit = {}, bearing = { 42f })
            assertNull(slots.searchSelection.value)
            assertFalse(slots.pickingPoint.value)
            assertEquals(selected, oldSearchSelection.value)
            assertEquals(point, slots.searchPoint.value)
        }
    }

    @Test
    fun discoveryActionsUseRestoredSelectionAndPanelState() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var ui: MutableState<PhoneMapUiState>
        lateinit var open: MutableState<Boolean>
        lateinit var picking: MutableState<Boolean>
        lateinit var pending: MutableState<Boolean>
        lateinit var fitted: MutableState<Boolean>
        lateinit var actions: PhoneMapDiscoveryPanelActions
        var permissionRequests = 0
        restoration.setContent {
            ui = rememberSaveable(stateSaver = phoneMapUiStateSaver) { mutableStateOf(PhoneMapUiState()) }
            open = rememberSaveable { mutableStateOf(false) }
            picking = rememberSaveable { mutableStateOf(false) }
            pending = rememberSaveable { mutableStateOf(false) }
            val preview = remember { mutableStateOf<PublishedTrail?>(null) }
            fitted = rememberSaveable { mutableStateOf(true) }
            actions =
                PhoneMapDiscoveryPanelActions(
                    PhoneMapDiscoveryPanelSlots(ui, open, picking, pending, preview, fitted),
                    PhoneMapDiscoveryPanelDependencies(
                        currentCamera = { defaultPhoneMapCamera },
                        hasLocationPermission = { false },
                        requestLocationPermission = { permissionRequests++ },
                        currentPointer = { PhoneMapCoordinate(46.0, 7.0) },
                        selectPoint = {},
                        searchPlace = {},
                    ),
                )
        }
        composeRule.runOnIdle {
            ui.value = PhoneMapUiState().openToolPage(MapTool.GPX, featureSettings = false)
            open.value = true
            picking.value = true
            fitted.value = false
        }
        val oldPicking = picking
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle {
            assertNotSame(oldPicking, picking)
            assertTrue(open.value)
            assertTrue(picking.value)
            assertFalse(pending.value)
            assertFalse(fitted.value)
            assertEquals(MapTool.GPX, ui.value.toolPanel.activeTool)
            actions.mapActions().onNearMe()
            assertFalse(picking.value)
            assertTrue(pending.value)
            assertTrue(oldPicking.value)
            assertEquals(1, permissionRequests)
        }
    }

    @Test
    fun composeRestorationKeepsAllThreeComparisonModesCameraAndMeasurement() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var ui: MutableState<PhoneMapUiState>
        lateinit var camera: MutableState<PhoneMapCameraState>
        lateinit var measurement: MutableState<PhoneMapDistanceMeasurement?>
        lateinit var fittedGpx: MutableState<Boolean>
        lateinit var centerInitialLocation: MutableState<Boolean>
        restoration.setContent {
            ui = rememberSaveable(stateSaver = phoneMapUiStateSaver) { mutableStateOf(PhoneMapUiState()) }
            camera =
                rememberSaveable(stateSaver = phoneMapCameraStateSaver) {
                    mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera))
                }
            measurement =
                rememberSaveable(stateSaver = phoneMapDistanceMeasurementSaver) {
                    mutableStateOf<PhoneMapDistanceMeasurement?>(null)
                }
            fittedGpx = rememberSaveable { mutableStateOf(false) }
            centerInitialLocation = rememberSaveable { mutableStateOf(true) }
        }
        val offline = PhoneOfflineMap(File(composeRule.activity.cacheDir, "restoration.map"), contentRevision = "fixture")
        val combinations =
            listOf(
                PhoneMapSource.Online to PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
                PhoneMapSource.Online to PhoneMapComparisonLayer.Offline(offline),
                PhoneMapSource.Offline(offline) to PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP),
            )
        val expectedCamera =
            PhoneMapCameraState(
                PhoneMapCameraSnapshot(46.5, 7.5, 12.75, 123f, 2.75),
                PhoneMapCameraRenderer.COMPARISON,
            )
        val expectedMeasurement =
            PhoneMapDistanceMeasurement(PhoneMapCoordinate(46.0, 7.0), PhoneMapCoordinate(46.5, 7.5))
        combinations.forEach { (source, layer) ->
            listOf(0f, 25f, 50f, 75f, 100f).forEach { transparency ->
                val expectedUi =
                    PhoneMapUiState(
                        source = source,
                        comparison = PhoneMapComparisonState(layer, transparency),
                        toolPanel = MapToolPanelState(MapTool.LAYER, MapToolPanelMode.EXPANDED),
                        mapMode = PhoneMapMode(PhoneMapOrientation.HEADING_UP, PhoneMapFollowMode.FREE, 123f),
                    )
                val previousUi = ui
                composeRule.runOnIdle {
                    ui.value = expectedUi
                    camera.value = expectedCamera
                    measurement.value = expectedMeasurement
                    fittedGpx.value = true
                    centerInitialLocation.value = false
                }

                restoration.emulateSavedInstanceStateRestore()

                composeRule.runOnIdle {
                    assertNotSame(previousUi, ui)
                    assertEquals(expectedUi, ui.value)
                    assertEquals(expectedCamera, camera.value)
                    assertEquals(expectedMeasurement, measurement.value)
                    assertTrue(fittedGpx.value)
                    assertFalse(centerInitialLocation.value)
                }
            }
        }
    }

    @Test
    fun routeInspectionRestoresAAndBSelectingPhaseAndSummaryIdWithoutSavingTrackGeometry() {
        lateinit var selection: MutableState<PhoneMapRouteAnalysisSavedSelection?>
        lateinit var selectingB: MutableState<Boolean>
        lateinit var summaryId: MutableState<String?>
        lateinit var routeState: PhoneMapRouteAnalysisState
        val content: @Composable () -> Unit = {
            routeState = rememberPhoneMapRouteAnalysisState()
            selection = routeState.slots.saved
            selectingB = routeState.slots.selectingPointB
            summaryId = rememberSaveable { mutableStateOf(null) }
        }
        composeRule.setContent(content)
        val item =
            PhoneMapGpxItem(
                "fixture",
                "Fixture",
                PhoneMapGpxTrack(
                    "fixture",
                    listOf(TrailPoint(GeoPoint(46.0, 7.0), 10.0), TrailPoint(GeoPoint(46.01, 7.01), 100.0)),
                ),
                enabled = true,
            )
        val pointA =
            PhoneMapRouteAnalysisHit(
                item,
                PhoneMapRouteAnalysisPosition(0, 0.25),
                PhoneMapCoordinate(46.0025, 7.0025),
                0.0,
            )
        val pointB =
            pointA.copy(
                position = PhoneMapRouteAnalysisPosition(0, 0.75),
                coordinate = PhoneMapCoordinate(46.0075, 7.0075),
            )
        listOf(null, pointB).forEach { second ->
            val expected =
                PhoneMapRouteAnalysisRequestResult(
                    buildPhoneMapRouteAnalysis(pointA, second, PhoneMapGpxSettings(), PhoneGeneralSettings()),
                    PhoneMapRouteAnalysisTrackRevision(item.id, item.displayName, item.track),
                )
            composeRule.runOnIdle {
                selection.value = expected.savedSelection()
                selectingB.value = second == null
                summaryId.value = item.id
            }

            composeRule.activityRule.scenario.recreate()
            composeRule.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }

            composeRule.runOnIdle {
                val restored =
                    restorePhoneMapRouteAnalysis(
                        requireNotNull(selection.value),
                        listOf(item.copy(track = item.track.copy(points = item.track.points.toList()))),
                        PhoneMapGpxSettings(),
                        PhoneGeneralSettings(),
                    )
                assertEquals(expected.analysis, restored?.analysis)
                assertEquals(second == null, selectingB.value)
                assertEquals(item.id, summaryId.value)
                routeState.clear()
                assertNull(selection.value)
                assertFalse(selectingB.value)
            }
        }
    }
}
