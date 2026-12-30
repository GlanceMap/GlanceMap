package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.PhoneBRouterNoRouteException
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneSnapOnlineRoutingTest {
    private val dispatcher = StandardTestDispatcher()
    private val requests = mutableListOf<List<GeoPoint>>()
    private var online = false
    private var failure: Exception? = null

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** A point this many metres north of the start. */
    private fun north(meters: Double) = GeoPoint(46.0 + meters / METERS_PER_DEGREE, 6.0)

    /** The path along [stops], one point every 10 m. */
    private fun path(stops: List<GeoPoint>): List<TrailPoint> =
        stops.zipWithNext().flatMapIndexed { leg, (from, to) ->
            (if (leg == 0) 0..STEPS else 1..STEPS).map { step ->
                val share = step / STEPS.toDouble()
                TrailPoint(GeoPoint(from.latitude + (to.latitude - from.latitude) * share, from.longitude), 100.0)
            }
        }

    @Test
    fun aLongRecordingNeedsOnlyAFewRequests() =
        runTest(dispatcher) {
            val vias = (0..100).map { north(it * LEG_METERS) }

            val legs = phoneSnapOnlineLegs(vias, List(100) { LEG_METERS }, onDone = {}) { asked(it) }

            assertEquals(listOf(41, 41, 21), requests.map { it.size })
            assertEquals(100, legs.size)
            legs.forEachIndexed { index, leg ->
                assertEquals(vias[index].latitude, checkNotNull(leg).first().location.latitude, SAME_PLACE)
                assertEquals(vias[index + 1].latitude, leg.last().location.latitude, SAME_PLACE)
            }
        }

    @Test
    fun oneLegWithoutARouteDoesNotLoseTheOthers() =
        runTest(dispatcher) {
            val vias = (0..40).map { north(it * LEG_METERS) }

            val legs =
                phoneSnapOnlineLegs(vias, List(40) { LEG_METERS }, onDone = {}) { stops ->
                    if (vias[5] in stops && vias[6] in stops) {
                        requests += stops
                        throw PhoneBRouterNoRouteException("no track found")
                    }
                    asked(stops)
                }

            assertNull(legs[5])
            assertEquals(39, legs.count { it != null })
            assertTrue("requests ${requests.size}", requests.size <= 13)
        }

    @Test
    fun aWayOutAndBackIsCutOnTheWayOut() {
        val vias = listOf(0.0, 200.0, 400.0, 200.0, 0.0).map(::north)

        val legs = phoneSnapCutAtVias(path(vias), vias, List(4) { LEG_METERS })

        assertEquals(List(4) { STEPS + 1 }, legs.map { it?.size })
    }

    @Test
    fun missingRoutingDataAsksOnceAndThenGoesOnline() =
        runTest(dispatcher) {
            val model = model()
            model.start(request)
            advanceUntilIdle()
            assertTrue(model.state.value is PhoneSnapTrailsUiState.MissingRoutingData)
            assertEquals(0, requests.size)

            model.goOnline()
            advanceUntilIdle()

            assertTrue(online)
            assertEquals(1, requests.size)
            assertEquals(100, (model.state.value as PhoneSnapTrailsUiState.Preview).result.snappedPercent)

            // Already agreed: the next recording does not ask again.
            model.start(request)
            advanceUntilIdle()
            assertTrue(model.state.value is PhoneSnapTrailsUiState.Preview)
        }

    @Test
    fun noInternetIsSaidInsteadOfKeepingTheRecording() =
        runTest(dispatcher) {
            online = true
            failure = IOException("timeout")
            val model = model()
            model.start(request)
            advanceUntilIdle()

            assertEquals(PhoneSnapTrailsUiState.Failed(R.string.library_map_data_check_failed), model.state.value)
        }

    private fun asked(stops: List<GeoPoint>): List<TrailPoint> {
        requests += stops
        failure?.let { throw it }
        return path(stops)
    }

    private val request =
        PhoneSnapTrailsRequest(
            PhoneSnapTrailsSource("Lake"),
            PhoneLibraryActivity.HIKE,
            folderId = null,
            gpxSettings = PhoneMapGpxSettings(),
        )

    private fun model() =
        PhoneSnapTrailsViewModel(
            PhoneSnapTrailsDependencies(
                files =
                    PhoneSnapTrailsFiles(
                        loadRecording = { path((0..10).map { north(it * LEG_METERS) }) },
                        routingFilesMissing = { true },
                        save = {},
                    ),
                routing =
                    PhoneSnapTrailsRouting(
                        route = { error("There are no routing files.") },
                        options = { PhoneRouteOptions() },
                        online =
                            PhoneSnapTrailsOnline(
                                isEnabled = { online },
                                enable = { online = true },
                                route = { asked(listOf(it.origin) + it.viaPoints + it.destination) },
                            ),
                    ),
                text = { "%1\$s (snapped)" },
                log = {},
                clock = { 0L },
                compute = dispatcher,
            ),
        )

    private companion object {
        const val METERS_PER_DEGREE = 111_195.0
        const val LEG_METERS = 200.0
        const val STEPS = 20
        const val SAME_PLACE = 1e-6
    }
}
