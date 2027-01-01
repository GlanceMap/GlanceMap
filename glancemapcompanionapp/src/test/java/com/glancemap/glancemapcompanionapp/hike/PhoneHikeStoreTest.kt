package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneHikeStoreTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun restoresPinnedPlanPreviewCursorScheduleCheckpointsAndRouteRevision() {
        val folder = temporary.newFolder()
        val store = PhoneHikeStore(folder)
        val route = hikeRoute()
        store.saveRoute(route)
        val otherId = phoneHikeRouteId("another-gpx", route.points, route.routeOffsetMeters)
        val other = route.copy(id = otherId, trackId = "another-gpx")
        store.saveRoute(other)
        val plan =
            PhoneHikePlan(route.id, "2026-10-15", "08:00", "Europe/Paris", 1, .25, true, listOf(checkpoint(1, .5, 15)))
        val data =
            PhoneHikeWorkspaceData()
                .updatePlan(plan.copy(inspecting = false))
                .updatePlan(plan.copy(routeId = other.id))
                .activate(route.id)
                .openTab(other.id, "Another trail")
        store.save(data)
        val recreated = PhoneHikeStore(folder)
        assertEquals(data, recreated.load())
        assertEquals(route, recreated.loadRoute(route.id))
        assertEquals(route.id, recreated.load().activeId)
        assertFalse(recreated.load().plan(route.id).inspecting)
        assertTrue(requireNotNull(recreated.load().selectedPlan).inspecting)
        assertTrue(folder.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun restoresIndependentlyOpenedRouteTabs() {
        val folder = temporary.newFolder()
        val store = PhoneHikeStore(folder)
        val source = hikeRoute()
        val route =
            source.copy(
                id = phoneHikeRouteId("another-gpx", source.points, source.routeOffsetMeters),
                trackId = "another-gpx",
                title = "Another trail",
            )
        store.saveRoute(route)
        val data = PhoneHikeWorkspaceData().openTab(route.id, route.title)
        store.save(data)

        assertEquals(data, PhoneHikeStore(folder).load())
    }

    @Test
    fun oldWorkspaceWithoutPreviewTabsLoadsWithNoExtraTabs() {
        val folder = temporary.newFolder()
        File(folder, "workspace.json").writeText(
            "{\"todayId\":null,\"previewId\":null,\"previewSelected\":false," +
                "\"plans\":[],\"todayPlan\":null,\"routeTitles\":{}}",
        )

        assertTrue(PhoneHikeStore(folder).load().previewTabs.isEmpty())
    }

    @Test
    fun oldWorkspaceRoutePreviewOpensAsATab() {
        val folder = temporary.newFolder()
        val route = hikeRoute()
        PhoneHikeStore(folder).saveRoute(route)
        File(folder, "workspace.json").writeText(
            """{"todayId":null,"previewId":"${route.id}","previewSelected":true,"plans":[],"todayPlan":null,""" +
                """"routeTitles":{"${route.id}":"Test route"}}""",
        )

        val loaded = PhoneHikeStore(folder).load()

        assertNull(loaded.previewId)
        assertEquals(listOf(route.id), loaded.openRouteIds)
        assertEquals(route.id, loaded.selectedId)
        assertNull(loaded.activeId)
    }

    @Test
    fun corruptMetadataIsReportedAndKept() {
        val folder = temporary.newFolder()
        val file = File(folder, "workspace.json")
        file.writeText("{broken")
        assertTrue(runCatching { PhoneHikeStore(folder).load() }.isFailure)
        assertEquals("{broken", file.readText())
    }

    @Test
    fun failedSerializationKeepsThePreviousCompletePlan() {
        val folder = temporary.newFolder()
        val store = PhoneHikeStore(folder)
        val route = hikeRoute()
        val original = PhoneHikeWorkspaceData().activate(route.id)
        store.save(original)
        val invalid = original.updatePlan(PhoneHikePlan(route.id, cursorFraction = Double.NaN))
        assertTrue(runCatching { store.save(invalid) }.isFailure)
        assertEquals(original, store.load())
        assertTrue(folder.listFiles().orEmpty().none { it.name.endsWith(".tmp") })
    }

    @Test
    fun invalidSnapshotCannotMasqueradeAsTheSelectedRevision() {
        val folder = temporary.newFolder()
        val route = hikeRoute()
        val store = PhoneHikeStore(folder)
        store.saveRoute(route)
        val file = File(folder, "routes/${route.id}.json")
        file.writeText(file.readText().replace("11.01", "11.03"))
        assertTrue(runCatching { store.loadRoute(route.id) }.isFailure)
        assertTrue(runCatching { store.loadRoute("../other") }.isFailure)
    }
}
