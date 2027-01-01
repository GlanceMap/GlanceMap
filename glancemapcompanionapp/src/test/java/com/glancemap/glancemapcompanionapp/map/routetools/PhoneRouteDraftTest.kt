package com.glancemap.glancemapcompanionapp.map.routetools

import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailGuidanceHint
import com.glancemap.trailcore.profile.TrailGuidanceHintSource
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterRoutePreset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PhoneRouteDraftTest {
    private val a = GeoPoint(46.0, 6.0)
    private val b = GeoPoint(46.01, 6.0)
    private val c = GeoPoint(46.02, 6.0)

    @Test
    fun addingAndUndoingAPointOnlyRoutesTheNewSection() =
        runTest {
            val routed = mutableListOf<Pair<GeoPoint, GeoPoint>>()
            val drafts = mutableListOf<PhoneRouteDraft?>()
            val router =
                router(backgroundScope, drafts) { leg ->
                    routed += leg.origin to leg.destination
                    straight(leg)
                }

            router.request(a, b)
            runCurrent()
            assertTrue(requireNotNull(drafts.last()).isReady)
            router.request(a, b, c)
            runCurrent()
            router.request(a, b)
            runCurrent()

            assertEquals(listOf(a to b, b to c), routed)
            assertTrue(requireNotNull(drafts.last()).isReady)
            assertEquals(listOf(a, b), router.routePoints()?.map { it.location })
        }

    @Test
    fun addingAPointDoesNotRestartTheSectionInProgress() =
        runTest {
            val pending = CompletableDeferred<Unit>()
            var firstLegStarts = 0
            val drafts = mutableListOf<PhoneRouteDraft?>()
            val router =
                router(backgroundScope, drafts) { leg ->
                    if (leg.origin == a) {
                        firstLegStarts += 1
                        pending.await()
                    }
                    straight(leg)
                }

            router.request(a, b)
            runCurrent()
            router.request(a, b, c)
            runCurrent()
            assertTrue(requireNotNull(drafts.last()).isUpdating)
            pending.complete(Unit)
            runCurrent()

            assertEquals(1, firstLegStarts)
            assertEquals(2, requireNotNull(drafts.last()).legs.size)
            assertTrue(requireNotNull(drafts.last()).isReady)
        }

    @Test
    fun aRemovedSectionIsCancelledAndItsLateResultIsIgnored() =
        runTest {
            var cancelled = false
            val drafts = mutableListOf<PhoneRouteDraft?>()
            val router =
                router(backgroundScope, drafts) { leg ->
                    if (leg.destination == c) {
                        try {
                            CompletableDeferred<Unit>().await()
                        } finally {
                            cancelled = true
                        }
                    }
                    straight(leg)
                }

            router.request(a, b, c)
            runCurrent()
            router.request(a, b)
            runCurrent()

            assertTrue(cancelled)
            assertTrue(requireNotNull(drafts.last()).isReady)
        }

    @Test
    fun aFailedSectionKeepsTheOthersAndCanBeRetried() =
        runTest {
            var fail = true
            val routed = mutableListOf<GeoPoint>()
            val drafts = mutableListOf<PhoneRouteDraft?>()
            val router =
                router(backgroundScope, drafts) { leg ->
                    routed += leg.destination
                    if (leg.destination == c && fail) throw IOException("No route found.")
                    straight(leg)
                }

            router.request(a, b, c)
            runCurrent()
            val failed = requireNotNull(drafts.last())
            assertEquals("No route found.", failed.error)
            assertFalse(failed.isReady)
            assertNotNull(failed.legs.first())
            assertNull(failed.legs.last())
            assertNull(router.routePoints())

            fail = false
            router.request(a, b, c)
            runCurrent()
            assertTrue(requireNotNull(drafts.last()).isReady)
            assertEquals(listOf(b, c, c), routed)
        }

    @Test
    fun changingTheStyleRoutesEverySectionAgain() =
        runTest {
            val presets = mutableListOf<BRouterRoutePreset>()
            val router =
                router(backgroundScope, mutableListOf()) { leg ->
                    presets += leg.options.preset
                    straight(leg)
                }

            router.request(a, b)
            runCurrent()
            val trails = PhoneRouteOptions(BRouterRoutePreset.PREFER_TRAILS)
            router.update(PhoneRouteDraftRequest(listOf(a, b), trails, online = false))
            runCurrent()

            assertEquals(listOf(BRouterRoutePreset.BALANCED_HIKE, BRouterRoutePreset.PREFER_TRAILS), presets)
        }

    @Test
    fun theTotalsOfAnExtensionIncludeTheExistingRoute() =
        runTest {
            val drafts = mutableListOf<PhoneRouteDraft?>()
            val router = router(backgroundScope, drafts, ::straight)
            router.update(
                PhoneRouteDraftRequest(
                    waypoints = listOf(b, c),
                    options = PhoneRouteOptions(),
                    online = false,
                    existingPoints = listOf(TrailPoint(a), TrailPoint(b)),
                ),
            )
            runCurrent()

            assertEquals(listOf(a, b, c), router.routePoints()?.map { it.location })
            assertEquals(3.0, requireNotNull(drafts.last()?.summary).distanceMeters, 0.0)
        }

    @Test
    fun anUnroutedSectionIsDrawnStraight() {
        val draft =
            PhoneRouteDraft(
                waypoints = listOf(a, b, c),
                legs = listOf(listOf(TrailPoint(a), TrailPoint(GeoPoint(46.005, 6.01)), TrailPoint(b)), null),
            )

        assertEquals(listOf(3, 2), draft.previewSegments().map { it.points.size })
        assertEquals(listOf(b, c), draft.previewSegments().last().points)
    }

    @Test
    fun joinedSectionsKeepTurnHintsAndOnlyArriveAtTheEnd() {
        val turn = TrailGuidanceHint("TL", "left", TrailGuidanceHintSource.BROUTER)
        val arrive = TrailGuidanceHint("END", null, TrailGuidanceHintSource.BROUTER)
        val middle = GeoPoint(46.005, 6.0)

        val joined =
            joinPhoneRouteSections(
                listOf(
                    listOf(
                        TrailPoint(a),
                        TrailPoint(middle, guidanceHint = turn),
                        TrailPoint(b, guidanceHint = arrive),
                    ),
                    listOf(TrailPoint(b), TrailPoint(c, guidanceHint = arrive)),
                ),
            )

        assertEquals(listOf(a, middle, b, c), joined.map { it.location })
        assertEquals(listOf(null, turn, null, arrive), joined.map { it.guidanceHint })
        val gpx = encodePhoneRouteGpx("Route", joined, includeGuidanceHints = true).decodeToString()
        assertEquals(2, Regex("<brouter:voicehint ").findAll(gpx).count())
        assertFalse(encodePhoneRouteGpx("Route", joined).decodeToString().contains("voicehint"))
    }

    private fun PhoneRouteDraftRouter.request(vararg points: GeoPoint) {
        update(PhoneRouteDraftRequest(points.toList(), PhoneRouteOptions(), online = false))
    }

    private fun straight(leg: PhoneRouteLeg) = listOf(TrailPoint(leg.origin), TrailPoint(leg.destination))

    private fun router(
        scope: CoroutineScope,
        drafts: MutableList<PhoneRouteDraft?>,
        route: suspend (PhoneRouteLeg) -> List<TrailPoint>,
    ) = PhoneRouteDraftRouter(
        scope = scope,
        route = route,
        summarize = { points -> PhoneRouteSelectionPreview(points.size.toDouble(), null, null, 0.0) },
        errorMessage = { it.message.orEmpty() },
        onChanged = { drafts += it },
    )
}
