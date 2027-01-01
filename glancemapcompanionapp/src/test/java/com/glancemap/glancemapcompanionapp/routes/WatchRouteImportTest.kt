package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRouteImportTest {
    @Test
    fun theSameContentFindsTheSameRouteWhateverTheChecksumCase() {
        val route = route("one", watchRouteExportId("ABC123"))
        assertEquals(route, listOf(route).findWatchRoute("abc123"))
        assertNull(listOf(route).findWatchRoute("def456"))
    }

    @Test
    fun onlyWatchSyncExportIdsCarryTheWatchChecksum() {
        assertEquals("abc", route("synced", watchRouteExportId("abc")).watchSha256)
        assertNull(route("manual", "tour.gpx:10:1").watchSha256)
        assertNull(route("imported", null).watchSha256)
    }

    @Test
    fun theImportResultLogsAPlainLabelThatSurvivesRenaming() {
        val route = route("one", watchRouteExportId("abc"))
        assertEquals("added", WatchRouteImport.Added(route).diagnosticLabel)
        assertEquals("already_in_library", WatchRouteImport.AlreadyInLibrary(route).diagnosticLabel)
    }

    @Test
    fun onlyAFileWithRecordingDataIsAWatchRecording() {
        fun parsed(metadata: String) =
            CompanionGpxRouteParser.parse(
                (
                    """<gpx version="1.1" xmlns:gmap="https://glancemap.app/gpx/extensions/1">$metadata""" +
                        """<trk><trkseg><trkpt lat="45.90" lon="6.87"/><trkpt lat="45.91" lon="6.88"/>""" +
                        "</trkseg></trk></gpx>"
                ).byteInputStream(),
            )

        val recording =
            "<metadata><extensions><gmap:activityType>recording</gmap:activityType></extensions></metadata>"
        assertTrue(parsed(recording).isWatchRecording)
        assertFalse(parsed("").isWatchRecording)
    }

    private fun route(
        id: String,
        exportId: String?,
    ) = RouteLibraryRoute(
        id = id,
        displayName = id,
        storedFileName = "$id.gpx",
        importedAtMillis = 1L,
        summary = RouteLibrarySummary(1000.0, 10.0, 10.0, 600.0, 0, 1000.0, 10.0),
        sourceExportId = exportId,
    )
}
