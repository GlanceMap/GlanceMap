package com.glancemap.glancemapcompanionapp.map.routeanalysis

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapRouteAnalysisStateTest {
    @Test
    fun publicationUsesCurrentTrackStateAndUpdatesTheSavedSlotsOnlyForValidResults() =
        runBlocking {
            val fixture = PublicationFixture()
            val item = route()
            fixture.items = listOf(item)
            startPhoneMapRouteAnalysis(
                this,
                PhoneMapCoordinate(46.0, 6.005),
                fixture.state.actions(fixture.environment),
            )
            fixture.items = emptyList()
            requireNotNull(fixture.job.value).join()
            assertNull(fixture.analysis.value)
            assertNull(fixture.saved.value)
            assertEquals(0, fixture.pointASelections)

            fixture.items = listOf(item)
            startPhoneMapRouteAnalysis(
                this,
                PhoneMapCoordinate(46.0, 6.005),
                fixture.state.actions(fixture.environment),
            )
            requireNotNull(fixture.job.value).join()
            assertEquals("route", fixture.analysis.value?.trackId)
            assertEquals("route", fixture.saved.value?.trackId)
            assertEquals(1, fixture.pointASelections)
            assertNull(fixture.pending.value)
            assertNull(fixture.job.value)

            fixture.state.validatePending(
                emptyList(),
                available = true,
                inspectionEnabled = { true },
                gpxTracksVisible = { true },
            )
            assertNull(fixture.analysis.value)
            assertNull(fixture.saved.value)
        }

    @Test
    fun removingCandidateCancelsThePendingRequest() =
        runBlocking {
            val fixture = PublicationFixture()
            fixture.items = listOf(route())
            startPhoneMapRouteAnalysis(
                this,
                PhoneMapCoordinate(46.0, 6.005),
                fixture.state.actions(fixture.environment),
            )
            val running = requireNotNull(fixture.job.value)

            fixture.state.validatePending(
                emptyList(),
                available = true,
                inspectionEnabled = { true },
                gpxTracksVisible = { true },
            )
            running.join()

            assertTrue(running.isCancelled)
            assertEquals(2L, fixture.requests.value.generation)
            assertNull(fixture.pending.value)
            assertNull(fixture.analysis.value)
        }

    @Test
    fun clearingCancelsPendingWorkInvalidatesItsGenerationAndClearsSavedSelection() {
        val item = route()
        val (requestState, request) =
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
        val result = requireNotNull(computePhoneMapRouteAnalysisRequest(request))
        val saved = mutableStateOf<PhoneMapRouteAnalysisSavedSelection?>(result.savedSelection())
        val analysis = mutableStateOf<PhoneMapRouteAnalysis?>(result.analysis)
        val selectingPointB = mutableStateOf(true)
        val revision = mutableStateOf<PhoneMapRouteAnalysisTrackRevision?>(result.trackRevision)
        val requests = mutableStateOf(requestState)
        val pending = mutableStateOf<PhoneMapRouteAnalysisRequest?>(request)
        val running = Job()
        val job = mutableStateOf<Job?>(running)
        val state =
            PhoneMapRouteAnalysisState(
                PhoneMapRouteAnalysisSlots(saved, analysis, selectingPointB, revision, requests, pending, job),
            )

        state.clear()

        assertTrue(running.isCancelled)
        assertEquals(requestState.generation + 1L, requests.value.generation)
        assertNull(saved.value)
        assertNull(analysis.value)
        assertFalse(selectingPointB.value)
        assertNull(revision.value)
        assertNull(pending.value)
        assertNull(job.value)
    }

    private fun route() =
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

    private class PublicationFixture {
        val saved = mutableStateOf<PhoneMapRouteAnalysisSavedSelection?>(null)
        val analysis = mutableStateOf<PhoneMapRouteAnalysis?>(null)
        val selectingPointB = mutableStateOf(false)
        val revision = mutableStateOf<PhoneMapRouteAnalysisTrackRevision?>(null)
        val requests = mutableStateOf(PhoneMapRouteAnalysisRequestState())
        val pending = mutableStateOf<PhoneMapRouteAnalysisRequest?>(null)
        val job = mutableStateOf<Job?>(null)
        var items = emptyList<PhoneMapGpxItem>()
        var pointASelections = 0
        val state =
            PhoneMapRouteAnalysisState(
                PhoneMapRouteAnalysisSlots(saved, analysis, selectingPointB, revision, requests, pending, job),
            )
        val environment =
            PhoneMapRouteAnalysisEnvironment(
                items = { items },
                settings = { PhoneMapGpxSettings() },
                generalSettings = { PhoneGeneralSettings() },
                available = { true },
                gpxTracksVisible = { true },
                onPointASelected = { pointASelections++ },
            )
    }
}
