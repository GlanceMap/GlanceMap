package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceRouteDraft
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeActiveActivityTest {
    private val tabs =
        PhoneHikeWorkspaceData()
            .openTab("a", "A")
            .openTab("b", "B")
            .openTab("c", "C")

    @Test
    fun activatingATabMovesItFirstAndKeepsTheOthersInOrder() {
        val active = tabs.selectTab("a").activate("c")

        assertEquals("c", active.activeId)
        assertEquals("c", active.selectedId)
        assertTrue(active.activeSelected)
        assertEquals(listOf("c", "a", "b"), active.openRouteIds)
        assertEquals("C", active.tabTitle("c"))
    }

    @Test
    fun onlyOneActivityIsActive() {
        val switched = tabs.activate("c").activate("b")

        assertEquals("b", switched.activeId)
        assertEquals(listOf("b", "a", "c"), switched.openRouteIds)
        assertFalse(switched.selectTab("c").activeSelected)
    }

    @Test
    fun activatingARouteThatIsNotOpenOpensItsTab() {
        val active = tabs.activate("d")

        assertEquals(listOf("d", "a", "b", "c"), active.openRouteIds)
        assertEquals("d", active.selectedId)
    }

    @Test
    fun closingTheActiveTabLeavesNoneActive() {
        val active = tabs.activate("b")

        val closed = active.closeTab("b")
        assertNull(closed.activeId)
        assertEquals(listOf("a", "c"), closed.openRouteIds)
        assertNull(active.closeAllTabs().activeId)
    }

    @Test
    fun theTabLimitNeverClosesTheActiveTab() {
        val data =
            (1..PHONE_HIKE_MAX_TABS + 2).fold(PhoneHikeWorkspaceData().openTab("active", "Active").activate("active")) {
                workspace,
                index,
                ->
                workspace.openTab("route-$index", "Route $index")
            }

        assertEquals(PHONE_HIKE_MAX_TABS, data.openRouteIds.size)
        assertEquals("active", data.openRouteIds.first())
        assertEquals("active", data.activeId)
    }

    @Test
    fun anActiveIdThatIsNotOpenIsForgottenOnLoad() {
        val loaded = PhoneHikeWorkspaceData(activeId = "gone", previewTabs = listOf(PhoneHikePreviewTab("a", "A")))

        assertNull(loaded.migratedTabs().activeId)
    }

    @Test
    fun anOldTodaysActivityFollowedByGuidanceBecomesActive() {
        val migrated = legacy().migratedTabs().migratedToday(guidedRouteId = "today")

        assertEquals("today", migrated.activeId)
        assertEquals(listOf("today", "a"), migrated.openRouteIds)
        assertEquals("today", migrated.selectedId)
        assertEquals("09:00", migrated.plan("today").startTime)
        assertNull(migrated.todayId)
        assertNull(migrated.todayPlan)
    }

    @Test
    fun anOldTodaysActivityNotGuidedBecomesAPlainFirstTab() {
        val migrated = legacy().migratedTabs().migratedToday(guidedRouteId = "a")

        assertNull(migrated.activeId)
        assertEquals(listOf("today", "a"), migrated.openRouteIds)
        assertEquals("Ridge", migrated.tabTitle("today"))
        assertEquals("09:00", migrated.plan("today").startTime)
        assertEquals(1, migrated.plan("today").checkpoints.size)
        assertEquals("a", legacy(selected = "a").migratedTabs().migratedToday(null).selectedId)
    }

    @Test
    fun anOldTodaysActivityBehindTheTripTabStaysTheRouteTabBehindIt() {
        val migrated = legacy().copy(tripId = "trip", tripSelected = true).migratedToday(null)

        assertNull(migrated.selectedId)
        assertEquals("today", migrated.closeTrip().selectedId)
    }

    @Test
    fun aWorkspaceWithoutTodaysActivityIsUnchangedByMigration() {
        assertEquals(tabs, tabs.migratedToday(guidedRouteId = "a"))
    }

    @Test
    fun theGuidedRouteIsReadFromAnActiveGuidanceDraftOnly() {
        val route = hikeRoute()
        val draft =
            PhoneGuidanceRouteDraft(route.trackId, route.title, route.points, 0.0, "HIKE", TrailGuidanceEtaConfig(1.2))

        assertNull(phoneHikeGuidedRouteId(draft))
        assertNull(phoneHikeGuidedRouteId(null))
        assertEquals(route.id, phoneHikeGuidedRouteId(draft.copy(sessionActive = true)))
    }

    @Test
    fun switchingAsksOnlyWhenGuidanceFollowsAnotherRoute() {
        val data = tabs.activate("a")

        assertTrue(phoneHikeActivationNeedsStop(data, "b", guidanceRunning = true, guidesRoute = false, false))
        assertFalse(phoneHikeActivationNeedsStop(data, "b", guidanceRunning = false, guidesRoute = false, false))
        assertFalse(phoneHikeActivationNeedsStop(data, "a", guidanceRunning = true, guidesRoute = true, false))
        // Already Active: sending again changes nothing, but starting must stop the other session.
        assertFalse(phoneHikeActivationNeedsStop(data, "a", guidanceRunning = true, guidesRoute = false, false))
        assertTrue(phoneHikeActivationNeedsStop(data, "a", guidanceRunning = true, guidesRoute = false, true))
    }

    private fun legacy(selected: String? = null) =
        PhoneHikeWorkspaceData(
            todayId = "today",
            todayPlan = PhoneHikePlan("today", startTime = "09:00", checkpoints = listOf(checkpoint(0, .5))),
            plans = listOf(PhoneHikePlan("today", startTime = "06:00")),
            previewTabs = listOf(PhoneHikePreviewTab("a", "A")),
            previewSelected = selected != null,
            selectedPreviewTabId = selected,
            routeTitles = mapOf("today" to "Ridge"),
        )
}
