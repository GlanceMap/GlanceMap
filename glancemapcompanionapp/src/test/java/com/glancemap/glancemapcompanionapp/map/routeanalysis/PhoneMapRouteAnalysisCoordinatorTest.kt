package com.glancemap.glancemapcompanionapp.map.routeanalysis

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapRouteAnalysisCoordinatorTest {
    @Test
    fun replacingPendingRequestKeepsTheNewRequestAndPublishesOnlyItsResult() =
        runBlocking {
            val items = listOf(route("first", 46.0), route("second", 47.0))
            var requestState = PhoneMapRouteAnalysisRequestState()
            var pending: PhoneMapRouteAnalysisRequest? = null
            var job: Job? = null
            val published = mutableListOf<String>()
            val actions =
                PhoneMapRouteAnalysisActions(
                    phase = { PhoneMapRouteAnalysisSelectionPhase.POINT_A },
                    analysis = { null },
                    trackRevision = { null },
                    items = { items },
                    settings = { PhoneMapGpxSettings() },
                    generalSettings = { PhoneGeneralSettings() },
                    clear = { throw AssertionError("Unexpected clear") },
                    invalidate = { throw AssertionError("Unexpected invalidation") },
                    cancelJob = {
                        job?.cancel()
                        job = null
                        pending = null
                    },
                    requestState = { requestState },
                    setRequestState = { requestState = it },
                    pendingRequest = { pending },
                    setPendingRequest = { pending = it },
                    setJob = { job = it },
                    publishIfCurrent = { request, result, _ ->
                        val current = request.generation == requestState.generation
                        if (current) published.add(result.analysis.trackId)
                        current
                    },
                )

            startPhoneMapRouteAnalysis(this, PhoneMapCoordinate(46.0, 6.005), actions)
            startPhoneMapRouteAnalysis(this, PhoneMapCoordinate(47.0, 6.005), actions)
            assertEquals(2L, requestState.generation)
            assertEquals(2L, pending?.generation)
            requireNotNull(job).join()
            assertEquals(listOf("second"), published)
            assertNull(pending)
            assertNull(job)
        }

    @Test
    fun validRequestPublishesAndClearsItsPendingState() =
        runBlocking {
            val item = route("route", 46.0)
            var requestState = PhoneMapRouteAnalysisRequestState()
            var pending: PhoneMapRouteAnalysisRequest? = null
            var job: Job? = null
            var published: PhoneMapRouteAnalysis? = null
            val actions =
                PhoneMapRouteAnalysisActions(
                    phase = { PhoneMapRouteAnalysisSelectionPhase.POINT_A },
                    analysis = { null },
                    trackRevision = { null },
                    items = { listOf(item) },
                    settings = { PhoneMapGpxSettings() },
                    generalSettings = { PhoneGeneralSettings() },
                    clear = { throw AssertionError("Unexpected clear") },
                    invalidate = { throw AssertionError("Unexpected invalidation") },
                    cancelJob = { job?.cancel() },
                    requestState = { requestState },
                    setRequestState = { requestState = it },
                    pendingRequest = { pending },
                    setPendingRequest = { pending = it },
                    setJob = { job = it },
                    publishIfCurrent = { request, result, phase ->
                        assertEquals(PhoneMapRouteAnalysisSelectionPhase.POINT_A, phase)
                        assertEquals(requestState.generation, request.generation)
                        published = result.analysis
                        true
                    },
                )

            startPhoneMapRouteAnalysis(this, PhoneMapCoordinate(46.0, 6.005), actions)
            assertNotNull(pending)
            requireNotNull(job).join()
            assertEquals("route", published?.trackId)
            assertNull(pending)
            assertNull(job)
        }

    @Test
    fun emptyPointBSelectionClearsWhileEmptyPointAInvalidates() =
        runBlocking {
            var phase = PhoneMapRouteAnalysisSelectionPhase.POINT_A
            var clears = 0
            var invalidations = 0
            var job: Job? = null
            val actions =
                PhoneMapRouteAnalysisActions(
                    phase = { phase },
                    analysis = { null },
                    trackRevision = { null },
                    items = { emptyList() },
                    settings = { PhoneMapGpxSettings() },
                    generalSettings = { PhoneGeneralSettings() },
                    clear = { clears++ },
                    invalidate = { invalidations++ },
                    cancelJob = {},
                    requestState = { PhoneMapRouteAnalysisRequestState() },
                    setRequestState = {},
                    pendingRequest = { null },
                    setPendingRequest = {},
                    setJob = { job = it },
                    publishIfCurrent = { _, _, _ -> false },
                )

            startPhoneMapRouteAnalysis(this, PhoneMapCoordinate(46.0, 6.0), actions)
            assertEquals(1, invalidations)
            assertEquals(0, clears)
            assertNull(job)
            phase = PhoneMapRouteAnalysisSelectionPhase.POINT_B
            startPhoneMapRouteAnalysis(this, PhoneMapCoordinate(46.0, 6.0), actions)
            assertEquals(1, invalidations)
            assertEquals(1, clears)
            assertNull(job)
        }

    private fun route(
        id: String,
        latitude: Double,
    ): PhoneMapGpxItem =
        PhoneMapGpxItem(
            id = id,
            displayName = id,
            track =
                PhoneMapGpxTrack(
                    id = id,
                    points =
                        listOf(
                            TrailPoint(GeoPoint(latitude, 6.0), elevationMeters = 100.0),
                            TrailPoint(GeoPoint(latitude, 6.01), elevationMeters = 150.0),
                        ),
                ),
            enabled = true,
        )
}
