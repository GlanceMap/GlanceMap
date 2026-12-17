package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteLibraryTodaySeedTest {
    @Test
    fun aSavedPublishedTrailDoesNotBecomeTodaysActivityOnItsOwn() {
        assertNull(library(route(publishedTrailId = "osm:7")).todaySeedRouteId(plannedRouteId = null))
        assertNull(library(route(publishedTrailId = "osm:7")).todaySeedRouteId(plannedRouteId = "other"))
    }

    @Test
    fun anImportedRouteOrAPlannedTrailStillDoes() {
        assertEquals("route", library(route()).todaySeedRouteId(plannedRouteId = null))
        assertEquals("route", library(route(publishedTrailId = "osm:7")).todaySeedRouteId(plannedRouteId = "route"))
        assertNull(RouteLibraryUiState(routes = listOf(route())).todaySeedRouteId(plannedRouteId = null))
    }

    private fun library(route: RouteLibraryRoute) = RouteLibraryUiState(listOf(route), selectedRouteId = route.id)

    private fun route(publishedTrailId: String? = null) =
        RouteLibraryRoute(
            id = "route",
            displayName = "Ridge",
            storedFileName = "route.gpx",
            importedAtMillis = 1L,
            summary = RouteLibrarySummary(1000.0, 10.0, 10.0, 900.0, 0, 1000.0, 10.0),
            publishedTrailId = publishedTrailId,
        )
}
