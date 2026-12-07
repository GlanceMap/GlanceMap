package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.TrailRouteProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class TripStageSplitTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `a whole GPX uses the saved split and skips the day off`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            val created = repository.saveTrip(null, trip)
            val id = requireNotNull(created.selectedTripId)
            val restId = created.days[1].id
            repository.editDay(restId) { it.toUpdate().copy(isRestDay = true) }

            val expected =
                mapOf(
                    TripStageSplit.WALKING_TIME to 2_000.0,
                    TripStageSplit.DISTANCE to 3_000.0,
                    TripStageSplit.ELEVATION_GAIN to 1_000.0,
                )
            for ((split, stop) in expected) {
                repository.saveTrip(id, trip.copy(stageSplit = split))
                val planned = repository.planSelectedTripRoute("route", details)
                assertEquals(listOf(stop, null, 6_000.0), planned.days.map { it.endDistanceMeters })
                assertEquals(listOf(0.0, 0.0, stop), planned.days.map { it.startDistanceMeters })
                assertEquals(split, repository.load().selectedTrip?.stageSplit)
            }
        }

    @Test
    fun `saving a split preserves stops until rebalance and keeps fixed nights`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            val fiveDays = trip.copy(endDate = "2026-11-05")
            val created = repository.saveTrip(null, fiveDays)
            val id = requireNotNull(created.selectedTripId)
            val ids = created.days.map { it.id }
            repository.planStages(id, "route", ids, listOf(1_000.0, 2_500.0, 4_000.0, 5_400.0), 6_000.0)
            repository.editDay(ids[0]) { it.toUpdate().copy(completed = true) }
            val before = repository.editDay(ids[2]) { it.toUpdate().copy(booking = TripBooking.BOOKED) }

            repository.saveTrip(id, fiveDays.copy(stageSplit = TripStageSplit.ELEVATION_GAIN))
            val reopened = TripPlanRepository(temporaryFolder.root, "Legacy")
            assertEquals(before.days, reopened.load().days)

            val rebalanced = reopened.rebalanceRemaining(id, mapOf("route" to profile))
            assertEquals(
                listOf(1_000.0, 2_000.0, 4_000.0, 5_000.0, 6_000.0),
                rebalanced.days.map { it.endDistanceMeters },
            )
            assertEquals(before.days[0], rebalanced.days[0])
            assertEquals(TripBooking.BOOKED, rebalanced.days[2].booking)
        }

    @Test
    fun `rebalancing with a split chosen in the trip overview applies it and saves it on the trip`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            val fiveDays = trip.copy(endDate = "2026-11-05")
            val created = repository.saveTrip(null, fiveDays)
            val id = requireNotNull(created.selectedTripId)
            val ids = created.days.map { it.id }
            repository.planStages(id, "route", ids, listOf(1_000.0, 2_500.0, 4_000.0, 5_400.0), 6_000.0)
            repository.editDay(ids[0]) { it.toUpdate().copy(completed = true) }
            val before = repository.editDay(ids[2]) { it.toUpdate().copy(booking = TripBooking.BOOKED) }

            val profiles = mapOf("route" to profile)
            val rebalanced = repository.rebalanceRemaining(id, profiles, TripStageSplit.ELEVATION_GAIN)

            assertEquals(
                listOf(1_000.0, 2_000.0, 4_000.0, 5_000.0, 6_000.0),
                rebalanced.days.map { it.endDistanceMeters },
            )
            assertEquals(before.days[0], rebalanced.days[0])
            assertEquals(TripStageSplit.ELEVATION_GAIN, rebalanced.selectedTrip?.stageSplit)
            val reopened = TripPlanRepository(temporaryFolder.root, "Legacy").load()
            assertEquals(TripStageSplit.ELEVATION_GAIN, reopened.selectedTrip?.stageSplit)

            val backToTime = repository.rebalanceRemaining(id, profiles, TripStageSplit.WALKING_TIME)
            assertEquals(TripStageSplit.WALKING_TIME, backToTime.selectedTrip?.stageSplit)
            assertEquals(fiveDays.name, backToTime.selectedTrip?.name)
        }

    @Test
    fun `the initial elevation split uses distance if the GPX has no ascent`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            repository.saveTrip(
                null,
                trip.copy(endDate = "2026-11-02", stageSplit = TripStageSplit.ELEVATION_GAIN),
            )
            val noAscent = profile.copy(cumulativeAscentMeters = List(profile.points.size) { 0.0 })

            val planned = repository.planSelectedTripRoute("route", details.copy(profile = noAscent))

            assertEquals(listOf(3_000.0, 6_000.0), planned.days.map { it.endDistanceMeters })
        }

    @Test
    fun `rebalance keeps a hiking stop fixed when a following day off is booked there`() =
        runBlocking {
            val repository = TripPlanRepository(temporaryFolder.root, "Legacy")
            val created = repository.saveTrip(null, trip.copy(stageSplit = TripStageSplit.DISTANCE))
            val id = requireNotNull(created.selectedTripId)
            val first = created.days[0].id
            val rest = created.days[1].id
            val last = created.days[2].id
            repository.editDay(rest) { it.toUpdate().copy(isRestDay = true, booking = TripBooking.BOOKED) }
            val before = repository.planStages(id, "route", listOf(first, last), listOf(2_000.0), 6_000.0)

            val rebalanced = repository.rebalanceRemaining(id, mapOf("route" to profile))

            assertEquals(before.days, rebalanced.days)
        }

    @Test
    fun `elevation rebalance keeps a valid stop if snapping would empty the first stage`() {
        val shortClimb =
            TrailRouteProfile(
                points = profile.points.take(3),
                cumulativeDistanceMeters = listOf(0.0, 40.0, 3_000.0),
                cumulativeAscentMeters = listOf(0.0, 20.0, 20.0),
                cumulativeDescentMeters = listOf(0.0, 0.0, 0.0),
                cumulativeEstimatedDurationSeconds = listOf(0.0, 40.0, 3_000.0),
            )

        assertEquals(listOf(20.0), shortClimb.evenStageStops(0.0, 3_000.0, 2, TripStageSplit.ELEVATION_GAIN))
    }

    private val trip = TripUpdate("Trip", "2026-11-01", "2026-11-03", 1, null)

    private val profile =
        TrailRouteProfile(
            points = (0..6).map { TrailPoint(GeoPoint(46.0, 11.0 + it * 0.013)) },
            cumulativeDistanceMeters = (0..6).map { it * 1_000.0 },
            cumulativeAscentMeters = listOf(0.0, 400.0, 600.0, 800.0, 800.0, 800.0, 800.0),
            cumulativeDescentMeters = List(7) { 0.0 },
            cumulativeEstimatedDurationSeconds = listOf(0.0, 1_000.0, 2_200.0, 3_600.0, 4_200.0, 4_800.0, 5_400.0),
        )

    private val details =
        RouteLibraryRouteDetails(
            route =
                RouteLibraryRoute(
                    "route",
                    "Route",
                    "route.gpx",
                    0L,
                    RouteLibrarySummary(6_000.0, 800.0, 0.0, 5_400.0, 0, 0.0, 0.0),
                ),
            profile = profile,
            waypoints = emptyList(),
        )
}
