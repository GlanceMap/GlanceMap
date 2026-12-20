package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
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
import java.nio.file.Files

/** Hike | Bike in the GPX details re-times the estimate, as the activity screen does. */
class PhoneLibraryGpxActivityEstimateTest {
    private val gpxSettings = PhoneMapGpxSettings()
    private val hikeSettings = PhoneGeneralSettings(activityProfile = PhoneActivityProfile.HIKE)
    private val settings = PhoneLibrarySummarySettings(gpxSettings, hikeSettings)

    @Test
    fun switchingAFolderGpxToBikeShortensItsEstimate() =
        runBlocking {
            val points = (0..10).map { TrailPoint(GeoPoint(47.0 + it * 0.002, 11.0)) }
            val gpx = PhoneMapGpxItem("tour", "Tour", PhoneMapGpxTrack("tour", points), false)
            val item = PhoneLibraryItem.FolderGpx(gpx)
            val hiking = PhoneLibraryOrganization().classify(item, PhoneLibraryActivity.HIKE)
            val biking = hiking.classify(item, PhoneLibraryActivity.BIKE)

            val hikeKey = requireNotNull(item.summaryKey(item.estimateActivity(hiking, hikeSettings)))
            val bikeKey = requireNotNull(item.summaryKey(item.estimateActivity(biking, hikeSettings)))
            assertNotEquals(hikeKey, bikeKey)

            val cache = mutableMapOf<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>()
            val hike = calculatePhoneLibrarySummaries(listOf(hikeKey to item), cache, settings)
            val bike = calculatePhoneLibrarySummaries(listOf(bikeKey to item), cache, settings)
            val hikeSeconds = requireNotNull(hike.getValue(item.key)?.durationSeconds)
            val bikeSeconds = requireNotNull(bike.getValue(item.key)?.durationSeconds)
            assertTrue("bike $bikeSeconds should be faster than hike $hikeSeconds", bikeSeconds < hikeSeconds)
        }

    @Test
    fun aSavedRouteIsOnlyReReadWhenItsActivityIsNotTheSavedEstimates() =
        runBlocking {
            val file = Files.createTempFile("route", ".gpx").toFile()
            try {
                file.writeText(
                    "<gpx><rte><rtept lat=\"47\" lon=\"11\"/><rtept lat=\"47.02\" lon=\"11\"/></rte></gpx>",
                )
                val route =
                    RouteLibraryRoute(
                        "route",
                        "Forest loop",
                        file.name,
                        1L,
                        RouteLibrarySummary(2200.0, 0.0, 0.0, 1800.0, 0, 2200.0, 0.0),
                    )
                val item = PhoneLibraryItem.Gpx(route)
                val hiking = PhoneLibraryOrganization().classify(item, PhoneLibraryActivity.HIKE)
                assertNull(item.summaryKey(item.estimateActivity(hiking, hikeSettings)))

                val biking = hiking.classify(item, PhoneLibraryActivity.BIKE)
                val key = requireNotNull(item.summaryKey(item.estimateActivity(biking, hikeSettings)))
                assertEquals(PhoneActivityProfile.BIKE, key.activity)
                val summaries =
                    calculatePhoneLibrarySummaries(
                        listOf(key to item),
                        mutableMapOf(),
                        settings,
                        routeFile = { file },
                    )
                val bikeSeconds = requireNotNull(summaries.getValue(item.key)?.durationSeconds)
                val shown = item.copy(activityEstimateSeconds = bikeSeconds).libraryRouteStats()
                assertEquals(bikeSeconds, requireNotNull(shown?.durationSeconds), 0.001)
                assertTrue(bikeSeconds < route.summary.estimatedDurationSeconds)
            } finally {
                file.delete()
            }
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
        assertNull(item.summaryKey(item.estimateActivity(biking, hikeSettings)))
    }
}
