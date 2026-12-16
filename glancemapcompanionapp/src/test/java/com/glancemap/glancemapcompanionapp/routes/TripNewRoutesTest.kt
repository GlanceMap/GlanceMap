package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDate

class TripNewRoutesTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `extra days go to the GPX with the most walking per day`() {
        val walking = listOf(310.0, 460.0, 270.0)

        assertEquals(listOf(1, 2, 1), tripFitDays(listOf(1, 1, 1), walking, 4))
        assertEquals(listOf(2, 2, 2), tripFitDays(listOf(1, 1, 1), walking, 6))
    }

    @Test
    fun `fewer days come from the lightest GPX and never go below one each`() {
        val walking = listOf(310.0, 460.0, 270.0)

        assertEquals(listOf(1, 2, 1), tripFitDays(listOf(2, 2, 1), walking, 4))
        assertEquals(listOf(1, 1, 1), tripFitDays(listOf(2, 2, 1), walking, 2))
    }

    @Test
    fun `days chosen for one GPX stay when the trip keeps its length`() {
        assertEquals(listOf(3, 1), tripFitDays(listOf(3, 1), listOf(100.0, 900.0), 4))
    }

    @Test
    fun `numbers in names sort as numbers`() {
        val names = listOf("Stage 10 - Zams", "Stage 2 - Kemptner", "stage 1 - Oberstdorf", "Approach")

        assertEquals(
            listOf("Approach", "stage 1 - Oberstdorf", "Stage 2 - Kemptner", "Stage 10 - Zams"),
            names.sortedWith(TRIP_NATURAL_ORDER),
        )
    }

    @Test
    fun `the popup creates several GPX in name order with a day each to start`() {
        val gpx = TripEditorGpx()
        gpx.use(listOf(route("b", "Stage 10"), route("a", "Stage 2")))

        assertNull(gpx.single)
        assertEquals(2, gpx.suggestedDays(existingDays = 0))
        assertEquals(
            listOf(TripNewRoute(TripRouteSource.Library("a"), 2), TripNewRoute(TripRouteSource.Library("b"), 1)),
            gpx.newRoutes(3),
        )
        assertEquals(4, gpx.setDays(index = 1, days = 2, total = 3))
        assertEquals(listOf(2, 2), gpx.days(4))
    }

    @Test
    fun `moving a GPX keeps its days and renumbers the trip order`() {
        val gpx = TripEditorGpx()
        gpx.use(listOf(route("a", "Stage 1"), route("b", "Stage 2"), route("c", "Stage 3")))
        gpx.setDays(index = 1, days = 2, total = 3)

        gpx.move(from = 2, to = 0, total = 4)

        assertEquals(listOf("c", "a", "b"), gpx.routes.map { it.id })
        assertEquals(listOf(1, 1, 2), gpx.days(4))
        assertEquals(
            listOf(
                TripNewRoute(TripRouteSource.Library("c"), 1),
                TripNewRoute(TripRouteSource.Library("a"), 1),
                TripNewRoute(TripRouteSource.Library("b"), 2),
            ),
            gpx.newRoutes(4),
        )
    }

    @Test
    fun `a move outside the list or onto itself changes nothing`() {
        val gpx = TripEditorGpx()
        gpx.use(listOf(route("a", "Stage 1"), route("b", "Stage 2")))

        gpx.move(from = 0, to = 5, total = 2)
        gpx.move(from = 1, to = 1, total = 2)

        assertEquals(listOf("a", "b"), gpx.routes.map { it.id })
    }

    @Test
    fun `one GPX keeps covering the whole trip`() {
        val gpx = TripEditorGpx()
        gpx.use(listOf(route("a", "Tour")))

        assertNotNull(gpx.single)
        assertEquals(listOf(TripNewRoute(TripRouteSource.Library("a"), 5)), gpx.newRoutes(5))
    }

    @Test
    fun `several GPX each take their own consecutive hiking days`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            repository.saveTrip(null, TripUpdate("Trip", "2026-11-01", "2026-11-04", 1, null))

            val days =
                repository
                    .planNewTripRoutes(
                        listOf(
                            TripPlannedRoute("a", 1, details("a")),
                            TripPlannedRoute("b", 2, details("b")),
                            TripPlannedRoute("c", 1, details("c")),
                        ),
                    ).days
                    .sortedBy { it.dayNumber }

            assertEquals(listOf("a", "b", "b", "c"), days.map { it.routeId })
            assertEquals(listOf(0.0, 0.0, 2_000.0, 0.0), days.map { it.startDistanceMeters })
            assertEquals(listOf(null, 2_000.0, 6_000.0, null), days.map { it.endDistanceMeters })
            assertNull(days[0].stageGroupId)
            assertEquals(days[1].stageGroupId, days[2].stageGroupId)
            assertNotNull(days[1].stageGroupId)
            assertNull(days[3].stageGroupId)
        }

    @Test
    fun `an end date picked before each GPX has a day moves to the first that gives one each`() {
        val several = TripEditorGpx().apply { use(listOf(route("a", "Stage 1"), route("b", "Stage 2"))) }
        val one = TripEditorGpx().apply { use(listOf(route("a", "Tour"))) }

        assertEquals("2026-11-02", several.endDate("2026-11-01", "2026-11-01"))
        assertEquals("2026-11-02", several.endDate("2026-11-01", "2026-10-30"))
        assertEquals("2026-11-05", several.endDate("2026-11-01", "2026-11-05"))
        assertEquals("2026-11-01", one.endDate("2026-11-01", "2026-11-01"))
    }

    @Test
    fun `two GPX for a one-day trip fail before the trip is saved`() {
        val planned = listOf(TripPlannedRoute("a", 1, details("a")), TripPlannedRoute("b", 1, details("b")))

        assertThrows(IllegalArgumentException::class.java) { checkNewTripRoutes(planned, update(days = 1)) }
        checkNewTripRoutes(planned, update(days = 2))
    }

    @Test
    fun `a GPX too short for its days fails before the trip is saved`() {
        // The profile has seven points, so it can be split into at most six days.
        val tooShort = listOf(TripPlannedRoute("a", 1, details("a")), TripPlannedRoute("b", 7, details("b")))
        val fits = listOf(TripPlannedRoute("a", 2, details("a")), TripPlannedRoute("b", 6, details("b")))

        assertThrows(IllegalArgumentException::class.java) { checkNewTripRoutes(tooShort, update(days = 8)) }
        assertThrows(IllegalArgumentException::class.java) {
            checkNewTripRoutes(listOf(TripPlannedRoute("a", 1, details("a"))), update(days = 7))
        }
        checkNewTripRoutes(fits, update(days = 8))
        checkNewTripRoutes(emptyList(), update(days = 1))
    }

    private fun update(days: Long): TripUpdate {
        val end = LocalDate.parse("2026-11-01").plusDays(days - 1).toString()
        return TripUpdate("Trip", "2026-11-01", end, 1, null)
    }

    private fun route(
        id: String,
        name: String,
    ) = RouteLibraryRoute(id, name, "$id.gpx", 0L, RouteLibrarySummary(6_000.0, 800.0, 0.0, 5_400.0, 0, 0.0, 0.0))

    private fun details(id: String): RouteLibraryRouteDetails {
        val saved = route(id, id)
        return RouteLibraryRouteDetails(route = saved, profile = profile, waypoints = emptyList())
    }

    private val profile =
        TrailRouteProfile(
            points = (0..6).map { TrailPoint(GeoPoint(46.0, 11.0 + it * 0.013)) },
            cumulativeDistanceMeters = (0..6).map { it * 1_000.0 },
            cumulativeAscentMeters = listOf(0.0, 400.0, 600.0, 800.0, 800.0, 800.0, 800.0),
            cumulativeDescentMeters = List(7) { 0.0 },
            cumulativeEstimatedDurationSeconds = listOf(0.0, 1_000.0, 2_200.0, 3_600.0, 4_200.0, 4_800.0, 5_400.0),
        )
}
