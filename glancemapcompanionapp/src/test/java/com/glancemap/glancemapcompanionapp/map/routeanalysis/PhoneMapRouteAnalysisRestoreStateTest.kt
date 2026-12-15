package com.glancemap.glancemapcompanionapp.map.routeanalysis

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapRouteAnalysisRestoreStateTest {
    @Test
    fun invalidatedRestoreCannotPublishItsOldResult() =
        runTest {
            val fixture = Fixture()
            val result = CompletableDeferred<PhoneMapRouteAnalysisRequestResult?>()
            val restore = launch { fixture.state.restoreIfReady(fixture.environment { _, _, _, _ -> result.await() }) }
            runCurrent()
            fixture.state.invalidate()
            result.complete(fixture.result)
            restore.join()

            assertNull(fixture.analysis.value)
            assertEquals(fixture.result.savedSelection(), fixture.saved.value)
            assertEquals(1L, fixture.requests.value.generation)
        }

    @Test
    fun successfulRestorePublishesAnalysisAndKeepsSavedSelection() =
        runTest {
            val fixture = Fixture()

            fixture.state.restoreIfReady(fixture.environment { _, _, _, _ -> fixture.result })

            assertEquals(fixture.result.analysis, fixture.analysis.value)
            assertEquals(fixture.result.trackRevision, fixture.revision.value)
            assertEquals(fixture.result.savedSelection(), fixture.saved.value)
        }

    @Test
    fun missingTrackClearsTheSavedSelection() =
        runTest {
            val fixture = Fixture()

            fixture.state.restoreIfReady(fixture.environment { _, _, _, _ -> null })

            assertNull(fixture.saved.value)
            assertNull(fixture.analysis.value)
            assertEquals(1L, fixture.requests.value.generation)
        }

    @Test
    fun disabledInspectionClearsWithoutStartingRestore() =
        runTest {
            val fixture = Fixture()
            var restoreStarted = false
            val environment =
                fixture
                    .environment { _, _, _, _ ->
                        restoreStarted = true
                        fixture.result
                    }.copy(settings = { PhoneMapGpxSettings(inspectionEnabled = false) })

            fixture.state.restoreIfReady(environment)

            assertNull(fixture.saved.value)
            assertFalse(restoreStarted)
            assertEquals(1L, fixture.requests.value.generation)
        }

    private class Fixture {
        val item =
            PhoneMapGpxItem(
                id = "route",
                displayName = "route",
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
        val requestPair =
            PhoneMapRouteAnalysisRequestState().begin(
                PhoneMapRouteAnalysisRequestInput(
                    phase = PhoneMapRouteAnalysisSelectionPhase.POINT_A,
                    press = PhoneMapCoordinate(46.0, 6.005),
                    candidateItems = listOf(item),
                    currentAnalysis = null,
                    currentTrackRevision = null,
                    settings = PhoneMapGpxSettings(),
                    generalSettings = PhoneGeneralSettings(),
                ),
            )
        val request = requestPair.second
        val result = requireNotNull(computePhoneMapRouteAnalysisRequest(request))
        val saved = mutableStateOf<PhoneMapRouteAnalysisSavedSelection?>(result.savedSelection())
        val analysis = mutableStateOf<PhoneMapRouteAnalysis?>(null)
        val selectingPointB = mutableStateOf(false)
        val revision = mutableStateOf<PhoneMapRouteAnalysisTrackRevision?>(null)
        val requests = mutableStateOf(PhoneMapRouteAnalysisRequestState())
        val pending = mutableStateOf<PhoneMapRouteAnalysisRequest?>(null)
        val job = mutableStateOf<Job?>(null)
        val state =
            PhoneMapRouteAnalysisState(
                PhoneMapRouteAnalysisSlots(saved, analysis, selectingPointB, revision, requests, pending, job),
            )

        fun environment(
            restore: suspend (
                PhoneMapRouteAnalysisSavedSelection,
                List<PhoneMapGpxItem>,
                PhoneMapGpxSettings,
                PhoneGeneralSettings,
            ) -> PhoneMapRouteAnalysisRequestResult?,
        ) = PhoneMapRouteRestoreEnvironment(
            sourcesReady = true,
            items = { listOf(item) },
            latestItems = { listOf(item) },
            settings = { PhoneMapGpxSettings() },
            generalSettings = { PhoneGeneralSettings() },
            gpxTracksVisible = { true },
            tracksStillCurrent = { true },
            restore = restore,
        )
    }
}
