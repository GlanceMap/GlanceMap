package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.util.Locale

class PhoneHikeTripDayTabTest {
    @get:Rule val temporary = TemporaryFolder()

    private val day = TripPlanDay(id = "day-1", dayNumber = 1, plannedDate = "2026-12-08")
    private val today = LocalDate.of(2026, 12, 1)

    @Test
    fun anUnnamedDayIsNamedByItsDateAndANamedDayByItsName() {
        assertEquals("8 Dec", day.tabDay().detail(Locale.ENGLISH))
        assertEquals("Ridge", day.copy(name = " Ridge ").tabDay().detail(Locale.ENGLISH))
        assertNull(day.copy(plannedDate = null, name = " ").tabDay().detail(Locale.ENGLISH))
        assertNull(day.copy(plannedDate = "soon").tabDay().detail(Locale.ENGLISH))
    }

    @Test
    fun aTabGoesBackToItsGpxTitleWhenItIsNoLongerATripDay() {
        val named = PhoneHikeWorkspaceData().withTabDay("route", day.tabDay())

        assertEquals(PhoneHikeTabDay(1, "2026-12-08"), named.tabDays["route"])
        assertEquals(PhoneHikeWorkspaceData(), named.withTabDay("route", null))
    }

    @Test
    fun onlyAnUnnamedTripDayLeavesItsDateToTheTab() {
        assertEquals(LocalDate.of(2026, 12, 8), phoneHikeDepartureReference(day, today))
        assertEquals(today, phoneHikeDepartureReference(day.copy(name = "Ridge"), today))
        assertEquals(today, phoneHikeDepartureReference(day.copy(plannedDate = null), today))
        assertEquals(today, phoneHikeDepartureReference(null, today))
    }

    @Test
    fun tabDaysAreRestoredAndAreEmptyInOlderWorkspaceFiles() {
        val folder = temporary.newFolder()
        val store = PhoneHikeStore(folder)
        val route = hikeRoute()
        val data = PhoneHikeWorkspaceData().openTab(route.id, route.title).withTabDay(route.id, day.tabDay())
        store.save(data)
        assertEquals(data, store.load())

        File(folder, "workspace.json").writeText("""{"plans":[],"routeTitles":{}}""")
        assertTrue(store.load().tabDays.isEmpty())
    }
}
