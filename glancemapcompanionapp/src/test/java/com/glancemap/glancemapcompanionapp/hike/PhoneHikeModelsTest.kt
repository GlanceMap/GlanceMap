package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceProgressDraft
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.glancemapcompanionapp.map.guidance.buildPhoneGuidanceSession
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.guidance.buildTrailGuidanceEtaProjection
import com.glancemap.trailcore.guidance.reverseTrailPoints
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.*
import org.junit.Test

class PhoneHikeModelsTest {
    @Test
    fun `recorded times do not change legacy saved activity identity`() {
        val points =
            listOf(
                TrailPoint(GeoPoint(46.0, 11.0), timestampMillis = 1000),
                TrailPoint(GeoPoint(46.1, 11.1), timestampMillis = 2000),
            )
        assertEquals(
            "fc0fea50f9dc9e8119f0e79f8511c266c7bba6871457f9cf67e82afee7628378",
            phoneHikeRouteId("gpx/test", points, 0.0),
        )
    }

    @Test
    fun openingGpxInNewTabAddsAndSelectsDistinctRouteTabs() {
        val today = PhoneHikeWorkspaceData().useForToday("today")
        val first = today.openTab("route-a", "Ridge route")
        val second = first.openTab("route-b", "Valley route")
        val repeated = second.openTab("route-b", "Valley route")

        assertEquals(listOf("today", "route-a", "route-b"), repeated.openRouteIds)
        assertEquals("route-b", repeated.selectedId)
        assertEquals("Valley route", repeated.tabTitle("route-b"))
        assertEquals("today", repeated.selectToday().selectedId)
        assertEquals("route-a", repeated.selectPreviewTab("route-a").selectedId)
        assertEquals("today", repeated.openTab("today", "Today").selectedId)
    }

    @Test
    fun closingSelectedTabSelectsRightNeighbourThenLeftThenToday() {
        val data =
            PhoneHikeWorkspaceData()
                .useForToday("today")
                .openTab("route-a", "A")
                .openTab("route-b", "B")
                .selectPreviewTab("route-a")

        val closedA = data.closeTab("route-a")
        assertEquals(listOf("today", "route-b"), closedA.openRouteIds)
        assertEquals("route-b", closedA.selectedId)

        val closedB = closedA.closeTab("route-b")
        assertEquals("today", closedB.selectedId)
        assertFalse(closedB.previewSelected)
        assertEquals(closedB, closedB.closeTab("unknown"))
    }

    @Test
    fun closingTodayArchivesItsPlanAndSelectsTheNextTab() {
        val plan = PhoneHikePlan("today", startTime = "07:30")
        val data =
            PhoneHikeWorkspaceData()
                .updatePlan(plan)
                .useForToday("today")
                .openTab("route-a", "A")
                .selectToday()

        val closed = data.closeTab("today")

        assertNull(closed.todayId)
        assertTrue(closed.todayChosen)
        assertEquals("07:30", closed.plan("today").startTime)
        assertEquals("route-a", closed.selectedId)
        assertNull(closed.closeTab("route-a").selectedId)
        val reopened =
            data
                .closeTab("today")
                .openTab("today", "Back")
                .makeToday("today")
        assertEquals(listOf("today", "route-a"), reopened.openRouteIds)
    }

    @Test
    fun makingATabTodayKeepsThePreviousTodayOpenInItsPlace() {
        val changed = PhoneHikePlan("a", startTime = "09:00", checkpoints = listOf(checkpoint(0, .5)))
        val data =
            PhoneHikeWorkspaceData(routeTitles = mapOf("a" to "Ridge"))
                .useForToday("a")
                .updateSelectedPlan(changed)
                .openTab("b", "Valley")
                .openTab("c", "Lake")
                .selectPreviewTab("b")

        val promoted = data.makeToday("b")

        assertEquals(listOf("b", "a", "c"), promoted.openRouteIds)
        assertEquals("b", promoted.selectedId)
        assertEquals("Ridge", promoted.tabTitle("a"))
        assertEquals(changed, promoted.plan("a"))
        assertEquals(changed, promoted.selectPreviewTab("a").selectedPlan)
        assertTrue(promoted.todayChosen)
    }

    @Test
    fun tabsAreLimitedByDroppingTheOldestUnselectedTab() {
        val data =
            (1..PHONE_HIKE_MAX_TABS + 2).fold(PhoneHikeWorkspaceData().useForToday("today")) { workspace, index ->
                workspace.openTab("route-$index", "Route $index")
            }

        assertEquals(PHONE_HIKE_MAX_TABS, data.openRouteIds.size)
        assertEquals("today", data.openRouteIds.first())
        assertEquals("route-${PHONE_HIKE_MAX_TABS + 2}", data.selectedId)
        assertFalse("route-1" in data.openRouteIds)
    }

    @Test
    fun closeAllKeepsPlansAndStopsLibrarySeeding() {
        val data = PhoneHikeWorkspaceData().useForToday("today").openTab("route-a", "A")

        val closed = data.closeAllTabs()

        assertTrue(closed.openRouteIds.isEmpty())
        assertNull(closed.selectedId)
        assertTrue(closed.todayChosen)
        assertNotNull(closed.plans.firstOrNull { it.routeId == "today" })
    }

    @Test
    fun legacyRoutePreviewSlotBecomesASelectedTab() {
        val legacy =
            PhoneHikeWorkspaceData(
                todayId = "today",
                previewId = "preview",
                previewSelected = true,
                previewTabs = listOf(PhoneHikePreviewTab("route-a", "A"), PhoneHikePreviewTab("today", "Dup")),
                routeTitles = mapOf("preview" to "Old preview"),
            ).migratedTabs()

        assertNull(legacy.previewId)
        assertEquals(listOf("today", "preview", "route-a"), legacy.openRouteIds)
        assertEquals("preview", legacy.selectedId)
        assertEquals("Old preview", legacy.tabTitle("preview"))
    }

    @Test
    fun contentRevisionChangesWithoutChangingTrackPath() {
        val points = hikeRoute().points
        val id = phoneHikeRouteId("same-path", points, 0.0)
        assertNotEquals(
            id,
            phoneHikeRouteId("same-path", points + points.last().copy(location = GeoPoint(46.01, 11.01)), 0.0),
        )
        assertNotEquals(id, phoneHikeRouteId("same-path", points, 100.0))
        assertEquals(id, phoneHikeRouteId("same-path", reverseTrailPoints(reverseTrailPoints(points)), 0.0))
    }

    @Test
    fun inspectionUsesCanonicalSegmentReferencesInEitherDirection() {
        val route = hikeRoute()
        val forward = PhoneHikeRouteModel(route)
        val reverse = PhoneHikeRouteModel(route, reversed = true)
        val a = requireNotNull(forward.position(1, .25))
        val b = requireNotNull(reverse.position(1, .25))
        assertEquals(a.coordinate, b.coordinate)
        assertEquals(a.elevationMeters!!, b.elevationMeters!!, .00001)
        assertEquals(forward.totalDistanceMeters, a.distanceMeters + b.distanceMeters, .00001)
        assertEquals(route.points.last().location, forward.atDistance(Double.MAX_VALUE)?.coordinate)
        assertEquals(route.points.first().location, reverse.atDistance(Double.MAX_VALUE)?.coordinate)
        assertEquals(
            route.points.last().location,
            reverse.mapSegments
                .first()
                .points
                .first(),
        )
    }

    @Test
    fun gapsHaveNoInventedGeometryDistanceOrTime() {
        val points =
            listOf(
                TrailPoint(GeoPoint(46.0, 11.0), 100.0),
                TrailPoint(GeoPoint(46.0, 11.001), 100.0),
                TrailPoint(GeoPoint(47.0, 12.0), 200.0, startsNewSegment = true),
                TrailPoint(GeoPoint(47.0, 12.001), 200.0),
            )
        val model = PhoneHikeRouteModel(hikeRoute(points))
        assertNull(model.position(1, .5))
        // The map shows the gap as a marked connector, like other GPX tracks; it is never walkable track.
        assertEquals(listOf(false, true, false), model.mapSegments.map { it.isGap })
        assertTrue(model.totalDistanceMeters < 200.0)
        assertNotNull(model.atDistance(model.distances[2]))
        assertTrue(model.graphPoints.drop(1).any { it.startsNewSegment })
        assertNull(PhoneHikeRouteModel(hikeRoute(points), reversed = true).position(1, .5))
    }

    @Test
    fun sharedEtaIsUnchangedAndStopsOnlyAffectArrivalTimes() {
        val route = hikeRoute()
        val model = PhoneHikeRouteModel(route)
        val session =
            buildPhoneGuidanceSession(
                PhoneGuidanceRouteDraft(route.trackId, route.title, route.points, 0.0, "HIKE", route.etaConfig),
                PhoneGuidanceProgressDraft(),
            )
        val shared =
            requireNotNull(
                buildTrailGuidanceEtaProjection(
                    session.trackPoints,
                    session.cumulativeDistancesMeters,
                    route.etaConfig,
                ),
            )
        assertEquals(shared.totalSeconds!!, model.totalSeconds, .00001)
        val destination = requireNotNull(model.atDistance(model.totalDistanceMeters))
        val plan = PhoneHikePlan(route.id, checkpoints = listOf(checkpoint(0, .5, stopMinutes = 15)))
        assertEquals(model.totalSeconds + 900.0, model.plannedSecondsAt(destination, plan), .00001)
        assertEquals(model.totalSeconds, destination.elapsedSeconds, .00001)
    }

    @Test
    fun missingElevationStaysUnavailable() {
        val model = PhoneHikeRouteModel(hikeRoute(hikeRoute().points.map { it.copy(elevationMeters = null) }))
        val point = requireNotNull(model.atDistance(model.totalDistanceMeters / 2.0))
        assertNull(point.elevationMeters)
        assertNull(point.ascentMeters)
        assertNull(point.descentMeters)
        assertTrue(model.graphPoints.all { it.elevationMeters == null })
    }

    @Test
    fun checkpointProjectionRespectsLoopContinuity() {
        val a = GeoPoint(46.0, 11.0)
        val b = GeoPoint(46.0, 11.001)
        val model =
            PhoneHikeRouteModel(
                hikeRoute(listOf(a, b, GeoPoint(46.001, 11.001), b, GeoPoint(46.0, 11.002)).map { TrailPoint(it) }),
            )
        val later = requireNotNull(model.position(3, .0))
        val hit = requireNotNull(model.nearest(b, later.distanceMeters))
        assertEquals(later.distanceMeters, hit.first.distanceMeters, .001)
    }
}

internal fun hikeRoute(
    points: List<TrailPoint> =
        listOf(
            TrailPoint(GeoPoint(46.0, 11.0), 100.0),
            TrailPoint(GeoPoint(46.0, 11.01), 250.0),
            TrailPoint(GeoPoint(46.0, 11.02), 150.0),
        ),
): PhoneHikeRoute =
    PhoneHikeRoute(
        phoneHikeRouteId("gpx/test", points, 0.0),
        "gpx/test",
        "Test route",
        points,
        0.0,
        TrailGuidanceEtaConfig(flatSpeedMps = 1.2),
    )

internal fun checkpoint(
    segment: Int,
    fraction: Double,
    stopMinutes: Int = 0,
): PhoneHikeCheckpoint =
    PhoneHikeCheckpoint(
        "checkpoint-$segment-$fraction",
        "place-$segment-$fraction",
        "Checkpoint",
        46.0,
        11.0,
        segment,
        fraction,
        stopMinutes,
    )
