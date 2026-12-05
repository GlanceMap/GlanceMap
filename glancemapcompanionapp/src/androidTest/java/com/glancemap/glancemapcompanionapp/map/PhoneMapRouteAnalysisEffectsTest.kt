package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisEffectEnvironment
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisEffects
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestInput
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestResult
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisRequestState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSavedSelection
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSelectionPhase
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisSlots
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisState
import com.glancemap.glancemapcompanionapp.map.routeanalysis.computePhoneMapRouteAnalysisRequest
import com.glancemap.glancemapcompanionapp.map.routeanalysis.savedSelection
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteToolsUiState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapRouteAnalysisEffectsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun hidingTracksClearsAnalysisAndSavedPointSelection() {
        val fixture = Fixture()
        fixture.slots.saved.value = fixture.result.savedSelection()
        fixture.slots.analysis.value = fixture.result.analysis
        fixture.slots.trackRevision.value = fixture.result.trackRevision
        fixture.slots.selectingPointB.value = true
        compose.setContent { fixture.effects() }

        compose.runOnIdle {
            assertEquals(fixture.result.analysis, fixture.slots.analysis.value)
            fixture.ui.value =
                fixture.ui.value.copy(
                    contentVisibility =
                        fixture.ui.value.contentVisibility
                            .copy(gpxTracks = false),
                )
        }
        compose.runOnIdle {
            assertNull(fixture.slots.saved.value)
            assertNull(fixture.slots.analysis.value)
            assertFalse(fixture.slots.selectingPointB.value)
            assertTrue(fixture.slots.requests.value.generation > 0)
        }
    }

    @Test
    fun restoreWaitsForSourcesAndRestartsWhenSettingsChange() {
        val fixture = Fixture()
        fixture.slots.saved.value = fixture.result.savedSelection()
        fixture.sourcesReady.value = false
        val first = CompletableDeferred<PhoneMapRouteAnalysisRequestResult?>()
        val second = CompletableDeferred<PhoneMapRouteAnalysisRequestResult?>()
        val events = mutableListOf<String>()
        fixture.restore = { _, _, _, general ->
            events += "start:${general.isMetric}"
            try {
                if (general.isMetric) first.await() else second.await()
            } finally {
                events += "end:${general.isMetric}"
            }
        }
        compose.setContent { fixture.effects() }
        compose.runOnIdle {
            assertEquals(emptyList<String>(), events)
            fixture.sourcesReady.value = true
        }
        compose.runOnIdle {
            assertEquals(listOf("start:true"), events)
            fixture.general.value = fixture.general.value.copy(isMetric = false)
        }
        compose.runOnIdle {
            assertEquals(listOf("start:true", "end:true", "start:false"), events)
            second.complete(fixture.result)
        }
        compose.runOnIdle {
            assertEquals(fixture.result.analysis, fixture.slots.analysis.value)
            assertEquals(fixture.result.savedSelection(), fixture.slots.saved.value)
            assertEquals(listOf("start:true", "end:true", "start:false", "end:false"), events)
        }
    }

    private class Fixture {
        val item =
            PhoneMapGpxItem(
                id = "route",
                displayName = "Route",
                track =
                    PhoneMapGpxTrack(
                        id = "route",
                        points =
                            listOf(
                                TrailPoint(GeoPoint(46.0, 6.0), elevationMeters = 100.0),
                                TrailPoint(GeoPoint(46.0, 6.01), elevationMeters = 150.0),
                            ),
                    ),
                enabled = true,
            )
        val items = listOf(item)
        val result =
            requireNotNull(
                computePhoneMapRouteAnalysisRequest(
                    PhoneMapRouteAnalysisRequestState()
                        .begin(
                            PhoneMapRouteAnalysisRequestInput(
                                phase = PhoneMapRouteAnalysisSelectionPhase.POINT_A,
                                press = PhoneMapCoordinate(46.0, 6.005),
                                candidateItems = items,
                                currentAnalysis = null,
                                currentTrackRevision = null,
                                settings = PhoneMapGpxSettings(),
                                generalSettings = PhoneGeneralSettings(),
                            ),
                        ).second,
                ),
            )
        val slots =
            PhoneMapRouteAnalysisSlots(
                saved = mutableStateOf(null),
                analysis = mutableStateOf(null),
                selectingPointB = mutableStateOf(false),
                trackRevision = mutableStateOf(null),
                requests = mutableStateOf(PhoneMapRouteAnalysisRequestState()),
                pending = mutableStateOf(null),
                job = mutableStateOf<Job?>(null),
            )
        val state = PhoneMapRouteAnalysisState(slots)
        val ui = mutableStateOf(PhoneMapUiState())
        val gpxUi = mutableStateOf(PhoneMapGpxUiState(items = items))
        val routeTools = mutableStateOf(PhoneRouteToolsUiState())
        val poiActive = mutableStateOf(false)
        val poiPoint = mutableStateOf<PhoneMapCoordinate?>(null)
        val sourcesReady = mutableStateOf(true)
        val settings = mutableStateOf(PhoneMapGpxSettings())
        val general = mutableStateOf(PhoneGeneralSettings())
        var restore: suspend (
            PhoneMapRouteAnalysisSavedSelection,
            List<PhoneMapGpxItem>,
            PhoneMapGpxSettings,
            PhoneGeneralSettings,
        ) -> PhoneMapRouteAnalysisRequestResult? = { _, _, _, _ -> result }

        @Composable
        fun effects() {
            PhoneMapRouteAnalysisEffects(
                state = state,
                environment =
                    PhoneMapRouteAnalysisEffectEnvironment(
                        gpxUi = gpxUi,
                        mapUi = ui,
                        gpxSettings = settings,
                        generalSettings = general,
                        routeTools = routeTools,
                        poiCreationActive = poiActive,
                        poiCreationPoint = poiPoint,
                        sourcesReady = sourcesReady.value,
                        latestItems = { items },
                        tracksStillCurrent = { true },
                        restore = { selection, items, gpx, general -> restore(selection, items, gpx, general) },
                    ),
            )
        }
    }
}
