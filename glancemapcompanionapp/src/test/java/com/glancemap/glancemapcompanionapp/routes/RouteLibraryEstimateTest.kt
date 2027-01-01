package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.toTrailPacingConfig
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class RouteLibraryEstimateTest {
    private val points =
        listOf(300.0, 420.0, 380.0, 510.0, 200.0).mapIndexed { index, elevation ->
            TrailPoint(GeoPoint(43.0 + index * 0.03, 1.6), elevationMeters = elevation)
        }

    @Test
    fun savedTotalsGiveTheSameTimeAsReadingTheGpxAgain() {
        val advanced = PhoneMapGpxSettings(advancedEtaEnabled = true, staminaAdjustmentEnabled = true)
        PhoneActivityProfile.entries.forEach { activity ->
            listOf(PhoneMapGpxSettings(), advanced).forEach { settings ->
                val pacing = settings.toTrailPacingConfig(points, activity)
                val profile = buildTrailRouteProfile(points, pacing)
                val summary =
                    RouteLibrarySummary(
                        profile.totalDistanceMeters,
                        profile.totalAscentMeters,
                        profile.totalDescentMeters,
                        1.0,
                        0,
                        0.0,
                        0.0,
                    )
                assertEquals(profile.estimatedDurationSeconds, summary.estimateSeconds(settings, activity), 0.01)
            }
        }
    }

    @Test
    fun theListReplacesOldSavedTimesButLeavesRecordingsAlone() {
        val summary = RouteLibrarySummary(3_500.0, 0.0, 0.0, 9.0, 0, 0.0, 0.0)
        val planned = RouteLibraryRoute("planned", "Planned", "planned.gpx", 1L, summary)
        val recorded = planned.copy(id = "recorded", isRecording = true)

        val timed = listOf(planned, recorded).timedWith(PhoneMapGpxSettings()) { PhoneActivityProfile.HIKE }

        assertEquals(3_600.0, timed[0].summary.estimatedDurationSeconds, 0.5)
        assertEquals(recorded, timed[1])
    }

    @Test
    fun eachRouteOfTheListIsTimedWithItsOwnActivity() {
        val summary = RouteLibrarySummary(3_500.0, 0.0, 0.0, 9.0, 0, 0.0, 0.0)
        val walk = RouteLibraryRoute("walk", "Walk", "walk.gpx", 1L, summary)
        val ride = walk.copy(id = "ride")
        val activityOf = { route: RouteLibraryRoute ->
            if (route.id == "ride") PhoneActivityProfile.BIKE else PhoneActivityProfile.HIKE
        }

        val timed = listOf(walk, ride).timedWith(PhoneMapGpxSettings(), activityOf)

        // 3.5 km/h on foot and 15 km/h by bike.
        assertEquals(3_600.0, timed[0].summary.estimatedDurationSeconds, 0.5)
        assertEquals(840.0, timed[1].summary.estimatedDurationSeconds, 0.5)
    }
}
