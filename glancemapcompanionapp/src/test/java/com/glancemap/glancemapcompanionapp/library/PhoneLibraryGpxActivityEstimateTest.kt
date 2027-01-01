package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** Hike | Bike in the GPX details re-times the estimate, as the activity screen does. */
class PhoneLibraryGpxActivityEstimateTest {
    private val gpxSettings = PhoneMapGpxSettings()

    @Test
    fun switchingAFolderGpxToBikeShortensItsEstimate() =
        runBlocking {
            val points = (0..10).map { TrailPoint(GeoPoint(47.0 + it * 0.002, 11.0)) }
            val gpx = PhoneMapGpxItem("tour", "Tour", PhoneMapGpxTrack("tour", points), false)
            val item = PhoneLibraryItem.FolderGpx(gpx)
            val hiking = PhoneLibraryOrganization().classify(item, PhoneLibraryActivity.HIKE)
            val biking = hiking.classify(item, PhoneLibraryActivity.BIKE)

            val hikeKey = requireNotNull(item.summaryKey(item.estimateActivity(hiking)))
            val bikeKey = requireNotNull(item.summaryKey(item.estimateActivity(biking)))
            assertNotEquals(hikeKey, bikeKey)

            val cache = mutableMapOf<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>()
            val hike = calculatePhoneLibrarySummaries(listOf(hikeKey to item), cache, gpxSettings)
            val bike = calculatePhoneLibrarySummaries(listOf(bikeKey to item), cache, gpxSettings)
            val hikeSeconds = requireNotNull(hike.getValue(item.key)?.durationSeconds)
            val bikeSeconds = requireNotNull(bike.getValue(item.key)?.durationSeconds)
            assertTrue("bike $bikeSeconds should be faster than hike $hikeSeconds", bikeSeconds < hikeSeconds)
        }

    @Test
    fun aSavedRouteFollowsItsActivityAndTheSpeedsWithoutBeingReadAgain() {
        // Saved with a time from other speed settings, which must no longer show.
        val route =
            RouteLibraryRoute(
                "route",
                "To the lake",
                "route.gpx",
                1L,
                RouteLibrarySummary(14_290.0, 159.0, 311.0, 3_000.0, 0, 2_200.0, 0.0),
            )
        val item = PhoneLibraryItem.Gpx(route)
        val hiking = PhoneLibraryOrganization().classify(item, PhoneLibraryActivity.HIKE)
        val biking = hiking.classify(item, PhoneLibraryActivity.BIKE)
        assertNull(item.summaryKey(hiking))
        assertNull(item.summaryKey(biking))
        val minutes = { choice: PhoneLibraryOrganization, speeds: PhoneMapGpxSettings ->
            val stats = requireNotNull(item.withSavedRouteEstimate(choice, speeds).libraryRouteStats())
            (requireNotNull(stats.durationSeconds) / 60.0).roundToInt()
        }

        assertEquals(261, minutes(hiking, gpxSettings))
        assertEquals(73, minutes(biking, gpxSettings))

        val fastBike = gpxSettings.copy(bikeFlatSpeedMetersPerSecond = 25f / 3.6f)
        assertEquals(261, minutes(hiking, fastBike))
        assertEquals(50, minutes(biking, fastBike))
    }

    @Test
    fun aRouteWithoutAChoiceCountsAsAHikeAndARideKeepsItsOwn() {
        val summary = RouteLibrarySummary(14_290.0, 159.0, 311.0, 3_000.0, 0, 2_200.0, 0.0)
        val route = RouteLibraryRoute("route", "To the lake", "route.gpx", 1L, summary)
        val ride = route.copy(id = "ride", isRecording = true, activityProfile = "BIKE")
        val none = PhoneLibraryOrganization()

        assertEquals(PhoneActivityProfile.HIKE, PhoneLibraryItem.Gpx(route).routeActivity(none))
        assertEquals(PhoneActivityProfile.BIKE, PhoneLibraryItem.Gpx(ride).routeActivity(none))
        val hiking = none.classify(PhoneLibraryItem.Gpx(ride), PhoneLibraryActivity.HIKE)
        assertEquals(PhoneActivityProfile.HIKE, PhoneLibraryItem.Gpx(ride).routeActivity(hiking))
    }

    @Test
    fun aMapTrackFollowsTheChoiceOfTheLibraryRowBehindIt() {
        // A route received from the watch is filed under its export, not under its map id.
        val points = listOf(TrailPoint(GeoPoint(47.0, 11.0)), TrailPoint(GeoPoint(47.01, 11.0)))
        val track = PhoneMapGpxTrack("tour", points)
        val item = PhoneMapGpxItem("tour", "Tour", track, enabled = true, libraryKey = "export/watch:1")
        val chosen = mapOf("export/watch:1" to PhoneLibraryEntryOrganization(activity = PhoneLibraryActivity.BIKE))
        val biking = PhoneLibraryOrganization(entries = chosen)

        assertEquals(PhoneActivityProfile.BIKE, item.routeActivity(biking))
        assertEquals(PhoneActivityProfile.BIKE, PhoneLibraryItem.FolderGpx(item).routeActivity(biking))
        assertEquals(PhoneActivityProfile.HIKE, item.routeActivity(PhoneLibraryOrganization()))
    }

    @Test
    fun aRecordingKeepsItsRecordedTime() {
        val route =
            RouteLibraryRoute(
                "rec",
                "Ride",
                "rec.gpx",
                1L,
                RouteLibrarySummary(2200.0, 0.0, 0.0, 1800.0, 0, 2200.0, 0.0),
                isRecording = true,
            )
        val item = PhoneLibraryItem.Gpx(route)
        val biking = PhoneLibraryOrganization().classify(item, PhoneLibraryActivity.BIKE)
        assertNull(item.summaryKey(biking))
        assertEquals(item, item.withSavedRouteEstimate(biking, gpxSettings))
    }
}
