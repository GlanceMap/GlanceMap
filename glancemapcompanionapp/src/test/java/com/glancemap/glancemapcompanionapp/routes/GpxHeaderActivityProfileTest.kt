package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class GpxHeaderActivityProfileTest {
    @Test
    fun readsTheRecordedProfileFromTheMetadataHeader() {
        val gpx =
            gpxFile(
                "<metadata><extensions><gmap:activityType>recording</gmap:activityType>" +
                    "<gmap:activityProfile>BIKE</gmap:activityProfile></extensions></metadata>",
            )
        assertEquals("BIKE", gpxHeaderActivityProfile(gpx))
    }

    @Test
    fun plannedRoutesAndMissingFilesHaveNoProfile() {
        assertNull(gpxHeaderActivityProfile(gpxFile("<metadata><name>Planned</name></metadata>")))
        assertNull(gpxHeaderActivityProfile(File("missing-route.gpx")))
    }

    @Test
    fun readsActiveTimeAndFallsBackToTotalTime() {
        val active =
            "<metadata><extensions><gmap:totalDurationSeconds>1500</gmap:totalDurationSeconds>" +
                "<gmap:durationSeconds>1260.5</gmap:durationSeconds></extensions></metadata>"
        assertEquals(1260.5, gpxHeaderRecordedDurationSeconds(active)!!, 0.0)
        val totalOnly = "<metadata><extensions><gmap:totalDurationSeconds>900</gmap:totalDurationSeconds></extensions>"
        assertEquals(900.0, gpxHeaderRecordedDurationSeconds(totalOnly)!!, 0.0)
        assertNull(gpxHeaderRecordedDurationSeconds("<metadata><name>Planned</name></metadata>"))
        assertNull(gpxHeaderRecordedDurationSeconds("<gmap:durationSeconds>0</gmap:durationSeconds>"))
    }

    private fun gpxFile(metadata: String): File =
        File.createTempFile("route", ".gpx").apply {
            deleteOnExit()
            writeText(
                "<?xml version=\"1.0\"?><gpx xmlns:gmap=\"https://glancemap.app/gpx/extensions/1\">" +
                    "$metadata<trk><trkseg></trkseg></trk></gpx>",
            )
        }
}
