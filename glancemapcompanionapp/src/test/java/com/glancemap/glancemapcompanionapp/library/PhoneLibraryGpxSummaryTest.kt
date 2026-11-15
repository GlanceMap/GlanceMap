package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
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
        val summary = phoneLibraryGpxSummary(parsed, PhoneMapGpxSettings(), PhoneGeneralSettings())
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
                val cache = mutableMapOf<PhoneLibraryItem, PhoneLibraryGpxSummary?>()
                val summaries =
                    calculatePhoneLibrarySummaries(
                        items,
                        cache,
                        PhoneMapGpxSettings(),
                        PhoneGeneralSettings(),
                        onSummary = { key, _ ->
                            if (key == items[0].key) assertFalse(cache.containsKey(items[1]))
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
        val summary = phoneLibraryGpxSummary(parsed, PhoneMapGpxSettings(), PhoneGeneralSettings())
        assertEquals(20.0, requireNotNull(summary.ascentMeters), 0.01)
        assertNull(summary.durationSeconds)
    }
}
