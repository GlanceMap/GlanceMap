package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import kotlin.io.path.createTempDirectory

class MissionDayScheduleTest {
    @Test
    fun arrivalAddsTheWalkingTimeAndThePlannedBreaks() {
        assertEquals("15:30", "08:00".missionArrivalTime(durationSeconds = 6.5 * 3_600.0, breakMinutes = 60))
        assertEquals("14:30", "08:00".missionArrivalTime(durationSeconds = 6.5 * 3_600.0))
        assertNull("soon".missionArrivalTime(3_600.0))
    }

    @Test
    fun hikingDaysWithoutTheirOwnStartUseTheAdventuresUsualStart() {
        val days =
            listOf(
                MissionPlanDay("hike", 1),
                MissionPlanDay("early", 2, plannedStartTime = "06:15"),
                MissionPlanDay("rest", 3, isRestDay = true),
            )

        val timed = days.withDefaultStartTime(MissionAdventure("trip", "Trip", defaultStartTime = "08:00"))

        assertEquals(listOf("08:00", "06:15", null), timed.map { it.plannedStartTime })
        assertEquals(days, days.withDefaultStartTime(MissionAdventure("trip", "Trip")))
    }

    @Test
    fun usualStartAndBreaksSurviveSavingWithoutBecomingADaysOwnStart() =
        runBlocking {
            val directory = createTempDirectory("mission-schedule-test").toFile()
            try {
                val repository = MissionPlanRepository(directory, "Legacy")
                val update = MissionAdventureUpdate("Trip", "2026-10-18", "2026-10-19", 1, null, "07:30")
                val created = repository.saveAdventure(null, update)
                val adventureId = created.adventures.single().id
                val day = created.days.first()
                repository.editDay(day.id) { it.toUpdate().copy(breakMinutes = 45) }
                repository.editDay(day.id) { it.toUpdate().copy(breakfast = MissionMeal.PACK) }

                val saved = repository.setAdventureStartTime(adventureId, "09:00")

                assertEquals("09:00", saved.adventures.single().defaultStartTime)
                assertEquals(45, saved.days.first { it.id == day.id }.breakMinutes)
                assertNull(saved.days.first { it.id == day.id }.plannedStartTime)
                assertEquals(saved, repository.load())
            } finally {
                directory.deleteRecursively()
            }
        }

    @Test
    fun invalidScheduleValuesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { MissionPlanDay("day", 1, breakMinutes = -5) }
        assertThrows(IllegalArgumentException::class.java) {
            MissionAdventure("trip", "Trip", defaultStartTime = "25:00")
        }
    }

    @Test
    fun aMapPointIsPlacedOnTheDaysGpxWithinTheAllowedArrivals() {
        // A straight 40 km GPX heading east; the day may end between 10.5 km and 29.5 km.
        val profile =
            buildTrailRouteProfile(
                (0..400).map { index ->
                    TrailPoint(GeoPoint(45.0, 6.0 + index * 100.0 / METERS_PER_DEGREE), elevationMeters = 1_000.0)
                },
            )
        val range = MissionArrivalRange(10_000.0, 20_000.0, 10_500.0, 29_500.0)

        val nearRoute = requireNotNull(profile.arrivalNear(pointAt(17_350.0, offsetNorthMeters = 40.0), range))
        assertEquals(17_350.0, nearRoute.arrivalMeters, 60.0)
        assertEquals(40.0, nearRoute.offRouteMeters, 10.0)

        // A point beyond what the day can reach is held at the last allowed arrival.
        val tooFar = requireNotNull(profile.arrivalNear(pointAt(36_000.0, offsetNorthMeters = 0.0), range))
        assertEquals(29_500.0, tooFar.arrivalMeters, 0.5)

        assertNull(profile.arrivalNear(pointAt(17_000.0, 0.0), range.copy(minMeters = 50_000.0, maxMeters = 60_000.0)))
    }

    private fun pointAt(
        meters: Double,
        offsetNorthMeters: Double,
    ) = GeoPoint(45.0 + offsetNorthMeters / METERS_PER_LATITUDE_DEGREE, 6.0 + meters / METERS_PER_DEGREE)

    private companion object {
        const val METERS_PER_DEGREE = 78_847.0
        const val METERS_PER_LATITUDE_DEGREE = 111_195.0
    }
}
