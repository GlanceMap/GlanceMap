package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PhoneLibraryGpxSummaryTest {
    @Test
    fun routeSummaryUsesGeometryAndMarksMissingElevation() {
        val parsed =
            CompanionGpxRouteParser.parse(
                (
                    "<gpx><trk><trkseg><trkpt lat=\"47\" lon=\"11\"/>" +
                        "<trkpt lat=\"47.01\" lon=\"11\"/></trkseg></trk></gpx>"
                ).byteInputStream(),
            )
        val summary = phoneLibraryGpxSummary(parsed, PhoneMapGpxSettings(), PhoneActivityProfile.HIKE)
        assertTrue(summary.distanceMeters > 1000.0)
        assertNull(summary.ascentMeters)
        assertNull(summary.descentMeters)
        assertTrue(requireNotNull(summary.durationSeconds) > 0.0)
        assertTrue(summary.estimated)
    }

    @Test
    fun receivedFilesAreParsedAndMalformedFilesKeepTheirFallback() =
        runBlocking {
            val good = Files.createTempFile("route", ".gpx").toFile()
            val bad = Files.createTempFile("broken", ".gpx").toFile()
            try {
                good.writeText(
                    "<gpx><rte><rtept lat=\"47\" lon=\"11\"/>" +
                        "<rtept lat=\"47.01\" lon=\"11\"/></rte></gpx>",
                )
                bad.writeText("not a GPX")
                val items =
                    listOf(
                        PhoneLibraryItem.ReceivedGpx(good, good.length(), good.lastModified()),
                        PhoneLibraryItem.ReceivedGpx(bad, bad.length(), bad.lastModified()),
                    )
                val published = mutableListOf<String>()
                val cache = mutableMapOf<PhoneLibrarySummaryKey, PhoneLibraryGpxSummary?>()
                val summaries =
                    calculatePhoneLibrarySummaries(
                        items.map { requireNotNull(it.summaryKey()) to it },
                        cache,
                        PhoneMapGpxSettings(),
                        onSummary = { key, _ ->
                            if (key == items[0].key) assertFalse(cache.containsKey(items[1].summaryKey()))
                            published.add(key)
                        },
                    )
                assertEquals(items.map { it.key }, published)
                assertTrue(requireNotNull(summaries[items[0].key]).distanceMeters > 1000.0)
                assertNull(summaries[items[1].key])
            } finally {
                good.delete()
                bad.delete()
            }
        }

    @Test
    fun theDetailsTellARecordingFromAPlannedRouteForEveryKindOfGpx() {
        val points = listOf(TrailPoint(GeoPoint(47.0, 11.0)), TrailPoint(GeoPoint(47.01, 11.0)))
        val folder = PhoneMapGpxItem("tour", "Tour", PhoneMapGpxTrack("tour", points), enabled = false)
        assertFalse(PhoneLibraryItem.FolderGpx(folder).showsAsRecording())
        assertTrue(PhoneLibraryItem.FolderGpx(folder.copy(isRecording = true)).showsAsRecording())

        val totals = RouteLibrarySummary(1_000.0, 0.0, 0.0, 600.0, 0, 1_000.0, 0.0)
        val saved = RouteLibraryRoute("tour", "Tour", "tour.gpx", 1L, totals)
        assertFalse(PhoneLibraryItem.Gpx(saved).showsAsRecording())
        assertTrue(PhoneLibraryItem.Gpx(saved.copy(isRecording = true)).showsAsRecording())

        // A received GPX says so itself, once its figures are read.
        val received = PhoneLibraryItem.ReceivedGpx(File("watch.gpx"), 1L, 1L)
        val figures = PhoneLibraryGpxSummary(1_000.0, null, null, 600.0, estimated = true)
        assertFalse(received.showsAsRecording())
        assertFalse(received.withSummary(figures).showsAsRecording())
        assertTrue(received.withSummary(figures.copy(estimated = false)).showsAsRecording())
    }

    @Test
    fun aBikeRecordingReceivedFromTheWatchStartsAsBikeUnderRecordedAndStaysAtTheRoot() {
        val ride = receivedItem("ride", "<gmap:activityType>recording</gmap:activityType>$BIKE_PROFILE")
        val hike = receivedItem("hike", "<gmap:activityType>recording</gmap:activityType>")
        val planned = receivedItem("planned", "")
        val items = listOf(ride, hike, planned)
        val organization = PhoneLibraryOrganization().withPresetFolders()

        fun listed(browse: PhoneLibraryBrowseState): List<PhoneLibraryItem> {
            val category = PhoneLibraryFilter.GPX
            return browsePhoneLibraryItems(items, category, browse, organization)
        }

        assertEquals(listOf(ride, hike), listed(PhoneLibraryBrowseState(kind = PhoneLibraryGpxKind.RECORDING)))
        assertEquals(listOf(ride), listed(PhoneLibraryBrowseState(activity = PhoneLibraryActivity.BIKE)))
        assertEquals(items, listed(PhoneLibraryBrowseState()))
        assertEquals(PhoneLibraryActivity.HIKE, organization.entry(hike).activity)

        // The user's correction wins over what the watch recorded.
        val corrected = organization.classify(ride, PhoneLibraryActivity.HIKE)
        assertEquals(PhoneLibraryActivity.HIKE, corrected.entry(ride).activity)
    }

    private fun receivedItem(
        name: String,
        extensions: String,
    ): PhoneLibraryItem {
        val gpx =
            "<gpx xmlns:gmap=\"https://glancemap.app/gpx/extensions/1\">" +
                "<metadata><extensions>$extensions</extensions></metadata>" +
                "<trk><trkseg><trkpt lat=\"47\" lon=\"11\"/><trkpt lat=\"47.01\" lon=\"11\"/></trkseg></trk></gpx>"
        val parsed = CompanionGpxRouteParser.parse(gpx.byteInputStream())
        val summary = phoneLibraryGpxSummary(parsed, PhoneMapGpxSettings(), PhoneActivityProfile.HIKE)
        return PhoneLibraryItem.ReceivedGpx(File("$name.gpx"), 1L, 1L).withSummary(summary)
    }

    @Test
    fun folderSummaryKeyIgnoresMapVisibilityButFollowsTheTrack() {
        val points = listOf(TrailPoint(GeoPoint(47.0, 11.0)), TrailPoint(GeoPoint(47.01, 11.0)))
        val gpx = PhoneMapGpxItem("tour", "Tour", PhoneMapGpxTrack("tour", points), enabled = false)
        val key = PhoneLibraryItem.FolderGpx(gpx).summaryKey()

        assertEquals(key, PhoneLibraryItem.FolderGpx(gpx.copy(enabled = true)).summaryKey())
        val extended = PhoneMapGpxTrack("tour", points + TrailPoint(GeoPoint(47.02, 11.0)))
        assertNotEquals(key, PhoneLibraryItem.FolderGpx(gpx.copy(track = extended)).summaryKey())
    }

    @Test
    fun recordingWithoutDurationDoesNotShowAnEstimate() {
        val parsed =
            CompanionGpxRouteParser.parse(
                (
                    "<gpx xmlns:gmap=\"https://glancemap.app/gpx/extensions/1\">" +
                        "<metadata><extensions><gmap:activityType>recording</gmap:activityType>" +
                        "</extensions></metadata>" +
                        "<trk><trkseg><trkpt lat=\"47\" lon=\"11\"><ele>10</ele></trkpt>" +
                        "<trkpt lat=\"47.01\" lon=\"11\"><ele>30</ele></trkpt>" +
                        "</trkseg></trk></gpx>"
                ).byteInputStream(),
            )
        val summary = phoneLibraryGpxSummary(parsed, PhoneMapGpxSettings(), PhoneActivityProfile.HIKE)
        assertEquals(20.0, requireNotNull(summary.ascentMeters), 0.01)
        assertNull(summary.durationSeconds)
    }

    private companion object {
        const val BIKE_PROFILE = "<gmap:activityProfile>BIKE</gmap:activityProfile>"
    }
}
