package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPacingConfig
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteWeatherLocationTest {
    @Test
    fun `a GPX distance resolves to the nearest route point with its elevation and label`() {
        val location = routeDetails().weatherLocationAt(2_300.0, "Planned day start")

        requireNotNull(location)
        assertEquals(0.02, location.longitude, 0.0)
        assertEquals(300.0, requireNotNull(location.elevationMeters), 0.0)
        assertEquals("Planned day start", location.label)
    }

    private fun routeDetails(): RouteLibraryRouteDetails =
        RouteLibraryRouteDetails(
            route =
                RouteLibraryRoute(
                    id = "route-id",
                    displayName = "Dolomites Loop",
                    storedFileName = "dolomites.gpx",
                    importedAtMillis = 1L,
                    summary =
                        RouteLibrarySummary(
                            distanceMeters = 0.0,
                            elevationGainMeters = 0.0,
                            elevationLossMeters = 0.0,
                            estimatedDurationSeconds = 0.0,
                            waypointCount = 0,
                            firstThirtyMinutesDistanceMeters = 0.0,
                            firstThirtyMinutesAscentMeters = 0.0,
                        ),
                ),
            profile =
                buildTrailRouteProfile(
                    points =
                        listOf(
                            point(longitude = 0.00, elevationMeters = 100.0),
                            point(longitude = 0.01, elevationMeters = 100.0),
                            point(longitude = 0.02, elevationMeters = 300.0),
                            point(longitude = 0.03, elevationMeters = 300.0),
                            point(longitude = 0.04, elevationMeters = 200.0),
                        ),
                    pacing =
                        TrailPacingConfig(
                            flatSpeedMetersPerSecond = 1.0,
                            uphillVerticalMetersPerHour = 3_600.0,
                        ),
                ),
            waypoints =
                listOf(
                    RouteLibraryWaypoint("Start", null, 1_000.0),
                    RouteLibraryWaypoint("Water source", "Fill bottles", 1_200.0),
                    RouteLibraryWaypoint("Viewpoint", null, 2_000.0),
                    RouteLibraryWaypoint("Alpine hut", null, 2_900.0),
                ),
        )

    private fun point(
        longitude: Double,
        elevationMeters: Double,
    ): TrailPoint =
        TrailPoint(
            location = GeoPoint(latitude = 0.0, longitude = longitude),
            elevationMeters = elevationMeters,
        )
}
