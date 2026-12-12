package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.routes.TripPlanRepository
import com.glancemap.glancemapcompanionapp.routes.TripStageSplit
import com.glancemap.glancemapcompanionapp.routes.tripUpdateForRoute
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import kotlin.io.path.createTempDirectory

class PhoneHikePlanTripTest {
    @Test
    fun suggestedDaysAreAboutSevenHoursEachWithinTheDialogRange() {
        assertEquals(1, phoneHikeTripSuggestedDays(0.0))
        assertEquals(1, phoneHikeTripSuggestedDays(7 * 3_600.0))
        assertEquals(2, phoneHikeTripSuggestedDays(7 * 3_600.0 + 60))
        assertEquals(8, phoneHikeTripSuggestedDays(52 * 3_600.0))
        assertEquals(PHONE_HIKE_TRIP_MAX_DAYS, phoneHikeTripSuggestedDays(1_000 * 3_600.0))
    }

    @Test
    fun aNewTripHasOneDatedHikingDayPerChosenDayAndTheActivityStart() =
        runBlocking {
            val directory = createTempDirectory("plan-trip").toFile()
            try {
                val update =
                    tripUpdateForRoute(
                        "Tour",
                        LocalDate.parse("2026-11-29"),
                        3,
                        "08:00",
                        TripStageSplit.DISTANCE,
                    )
                val index = TripPlanRepository(directory, "Legacy").saveTrip(null, update)
                val trip = index.trips.single { it.id == index.selectedTripId }
                assertEquals("Tour", trip.name)
                assertEquals("08:00", trip.defaultStartTime)
                assertEquals(60, trip.defaultBreakMinutes)
                assertEquals(TripStageSplit.DISTANCE, trip.stageSplit)
                val days = index.days.filter { it.tripId == trip.id }
                assertEquals(listOf("2026-11-29", "2026-11-30", "2026-12-01"), days.map { it.plannedDate })
                assertEquals(listOf(false, false, false), days.map { it.isRestDay })
            } finally {
                directory.deleteRecursively()
            }
        }
}
