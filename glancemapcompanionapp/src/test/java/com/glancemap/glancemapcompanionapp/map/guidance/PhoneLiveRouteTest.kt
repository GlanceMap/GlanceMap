package com.glancemap.glancemapcompanionapp.map.guidance

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterMissingRoutingDataException
import com.glancemap.trailcore.routing.BRouterRouteOutput
import com.glancemap.trailcore.routing.BRouterRoutePreset
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PhoneLiveRouteTest {
    @Test
    fun `card shows on the bare map and beside the split Layers panel only`() {
        assertTrue(MapToolPanelState().showsLiveRoute())
        assertTrue(MapToolPanelState(MapTool.LAYER, MapToolPanelMode.SPLIT).showsLiveRoute())
        assertFalse(MapToolPanelState(MapTool.LAYER, MapToolPanelMode.EXPANDED).showsLiveRoute())
        assertFalse(MapToolPanelState(MapTool.HIKE, MapToolPanelMode.SPLIT).showsLiveRoute())
    }

    @Test
    fun `available offline route takes priority over enabled online fallback`() =
        runTest {
            val offline = output(request(48.01))
            val result =
                routePhoneLivePreviewOfflineFirst(
                    offline = { offline },
                    online = { error("Online routing must not run when the local route is available") },
                )

            assertSame(offline, result)
        }

    @Test
    fun `missing packs allow an opted in fallback after an additional settle period`() =
        runTest {
            val online = output(request(48.01))
            var result: BRouterRouteOutput? = null
            launch {
                result =
                    routePhoneLivePreviewOfflineFirst(
                        offline = { throw BRouterMissingRoutingDataException("Missing test tile") },
                        online = { online },
                    )
            }

            advanceTimeBy(1_850)
            assertNull(result)
            runCurrent()
            assertSame(online, result)
        }

    @Test
    fun `missing packs without consent and other routing errors stay local`() =
        runTest {
            val missing = BRouterMissingRoutingDataException("Missing test tile")
            val noRoute = IllegalArgumentException("No route found")
            val disabled = runCatching { routePhoneLivePreviewOfflineFirst(offline = { throw missing }) }
            val failed =
                runCatching {
                    routePhoneLivePreviewOfflineFirst(
                        offline = { throw noRoute },
                        online = { error("Online routing must not run after an ordinary local routing failure") },
                    )
                }

            assertSame(missing, disabled.exceptionOrNull())
            assertSame(noRoute, failed.exceptionOrNull())
        }

    @Test
    fun `obsolete destinations are cancelled before the online request starts`() =
        runTest {
            var onlineCalled = false
            val job =
                launch {
                    routePhoneLivePreviewOfflineFirst(
                        offline = { throw BRouterMissingRoutingDataException("Missing test tile") },
                        online = {
                            onlineCalled = true
                            output(request(48.01))
                        },
                    )
                }

            advanceTimeBy(1_000)
            job.cancel()
            advanceTimeBy(1_000)
            assertEquals(false, onlineCalled)
        }

    @Test
    fun `route starts after the pointer settles and a new target cancels in-flight work`() =
        runTest {
            val first = request(48.01)
            val second = request(48.02)
            val third = request(48.03)
            val requests = MutableStateFlow<BRouterRouteRequest?>(first)
            val started = mutableListOf<BRouterRouteRequest>()
            val cancelled = CompletableDeferred<Unit>()
            var calculation: PhoneLiveRouteCalculation? = null
            backgroundScope.launch {
                collectPhoneLiveRoutePreviews(
                    requests,
                    route = { request ->
                        started += request
                        if (request == second) {
                            try {
                                awaitCancellation()
                            } finally {
                                cancelled.complete(Unit)
                            }
                        }
                        preview(request)
                    },
                    onCalculation = { calculation = it },
                )
            }

            advanceTimeBy(75)
            requests.value = second
            advanceTimeBy(149)
            assertTrue(started.isEmpty())
            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(second), started)

            requests.value = third
            runCurrent()
            assertTrue(cancelled.isCompleted)
            assertNull(calculation)
            advanceTimeBy(150)
            runCurrent()
            assertEquals(listOf(second, third), started)
            assertEquals(third, calculation?.request)

            requests.value = null
            runCurrent()
            assertNull(calculation)
        }

    @Test
    fun `GPS jitter preserves the current route but significant movement invalidates it`() {
        val request = request(48.01)
        val calculation = PhoneLiveRouteCalculation(request, preview(request))
        val jitter = request.copy(origin = GeoPoint(48.00002, 7.0))
        val moved = request.copy(origin = GeoPoint(48.0004, 7.0))

        assertEquals(calculation, calculation.currentFor(jitter))
        assertNull(calculation.currentFor(moved))
        assertNull(calculation.currentFor(request.copy(destination = GeoPoint(48.02, 7.0))))
        assertNull(calculation.currentFor(null))
    }

    @Test
    fun `locked route keeps the exact preview and pauses routing until unlocked`() {
        val original = preview(request(48.01))
        val newTarget = request(48.02)
        val locked = PhoneLiveRouteLock().toggle(original)

        assertNull(locked.activeRequest(newTarget))
        assertSame(original, locked.displayedPreview(null))
        assertSame(original, locked.displayedPreview(preview(newTarget)))

        val unlocked = locked.toggle(original)
        assertEquals(newTarget, unlocked.activeRequest(newTarget))
        assertNull(unlocked.displayedPreview(null))
    }

    @Test
    fun `preview retains the generated GPX and measures the gap to the snapped end`() {
        val request = request(48.05)
        val output = output(request, end = GeoPoint(48.04, 7.0))
        val preview = buildPhoneLiveRoutePreview(output, request, PhoneMapGpxSettings(), PhoneActivityProfile.HIKE)

        assertTrue(preview.output === output)
        assertEquals(1_112.0, preview.targetGapMeters, 2.0)
        assertTrue(preview.summary.distanceMeters < 4_500)
    }

    @Test
    fun `a ride is routed and timed as one and says so when it is saved`() {
        val request = request(48.05).copy(preset = PhoneActivityProfile.BIKE.placeRoutePreset())
        val settings = PhoneMapGpxSettings()
        val ride = buildPhoneLiveRoutePreview(output(request), request, settings, PhoneActivityProfile.BIKE)
        val hike = buildPhoneLiveRoutePreview(output(request), request, settings, PhoneActivityProfile.HIKE)

        assertEquals(BRouterRoutePreset.BIKE_TOURING, request.preset)
        assertEquals(BRouterRoutePreset.BALANCED_HIKE, PhoneActivityProfile.HIKE.placeRoutePreset())
        assertEquals(PhoneActivityProfile.BIKE, ride.activity)
        assertTrue(ride.summary.estimatedDurationSeconds < hike.summary.estimatedDurationSeconds)
    }

    @Test
    fun `card keeps the last route while the next one is found and drops it after an error`() {
        val first = preview(request(48.01))
        val next = request(48.02)
        val nextPreview = preview(next)

        assertNull((null as PhoneLiveRoutePreview?).keptFor(null))
        assertSame(first, first.keptFor(null))
        assertSame(nextPreview, first.keptFor(PhoneLiveRouteCalculation(next, preview = nextPreview)))
        assertNull(first.keptFor(PhoneLiveRouteCalculation(next, error = R.string.map_route_tools_preview_failed)))
    }

    private fun request(destinationLatitude: Double) =
        BRouterRouteRequest(
            origin = GeoPoint(48.0, 7.0),
            destination = GeoPoint(destinationLatitude, 7.0),
        )

    private fun preview(request: BRouterRouteRequest) =
        buildPhoneLiveRoutePreview(
            output(request),
            request,
            PhoneMapGpxSettings(),
            PhoneActivityProfile.HIKE,
        )

    private fun output(
        request: BRouterRouteRequest,
        end: GeoPoint = request.destination,
    ) = BRouterRouteOutput(
        fileName = "preview.gpx",
        title = "Preview",
        gpxBytes = byteArrayOf(1, 2, 3),
        points = listOf(TrailPoint(request.origin, 10.0), TrailPoint(end, 30.0)),
    )
}
