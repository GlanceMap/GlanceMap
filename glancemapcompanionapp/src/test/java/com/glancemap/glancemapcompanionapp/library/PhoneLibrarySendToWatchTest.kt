package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxFolderSourceId
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneLibrarySendToWatchTest {
    @Test
    fun savedRoutesFolderFilesAndReceivedFilesCanBeSentToTheWatch() {
        val saved = PhoneLibraryItem.Gpx(route())
        val documentUri = "content://com.android.externalstorage.documents/document/primary%3AGPX%2FLa-Roche.gpx"
        val folder = folderGpx(phoneGpxFolderSourceId(documentUri))
        val received = PhoneLibraryItem.ReceivedGpx(File("/data/files/watch-gpx-exports/hike.gpx"), 100L, 1L)

        assertTrue(saved.canSendToWatch())
        assertNull(saved.watchGpxFile())
        assertTrue(folder.canSendToWatch())
        assertEquals(PhoneHikeGpxFile.Folder(documentUri), folder.watchGpxFile())
        assertTrue(received.canSendToWatch())
        assertEquals(PhoneHikeGpxFile.Received("/data/files/watch-gpx-exports/hike.gpx"), received.watchGpxFile())
    }

    @Test
    fun aGpxWithoutAFileToSendIsNotOffered() {
        assertFalse(folderGpx("recording-in-progress").canSendToWatch())
    }

    private fun folderGpx(id: String): PhoneLibraryItem.FolderGpx {
        val item = PhoneMapGpxItem(id, "La Roche", PhoneMapGpxTrack(id, emptyList()), true)
        return PhoneLibraryItem.FolderGpx(item)
    }

    private fun route() =
        RouteLibraryRoute(
            id = "route",
            displayName = "Alpine loop",
            storedFileName = "route.gpx",
            importedAtMillis = 1L,
            summary = RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0),
        )
}
