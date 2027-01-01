package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxFolderSourceId
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.watchRouteExportId
import com.glancemap.glancemapcompanionapp.transfer.WatchActivityWatch
import com.glancemap.shared.transfer.WatchActivityEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLibraryOnWatchTest {
    private val recordingSha = "a".repeat(64)
    private val sentSha = "b".repeat(64)

    @Test
    fun `routes sent to the watch and recordings it still holds are on the watch`() {
        val recording = PhoneLibraryItem.Gpx(route("recording", watchRouteExportId(recordingSha.uppercase())))
        val sent = folderGpx("sent.gpx")
        val deletedOnWatch = PhoneLibraryItem.Gpx(route("old", watchRouteExportId("c".repeat(64))))
        val neverSent = folderGpx("never.gpx")
        val hashed = mutableListOf<String>()
        val checksums =
            mapOf(sent.key to sentSha, deletedOnWatch.key to "d".repeat(64), neverSent.key to "e".repeat(64))

        val keys =
            runBlocking {
                libraryOnWatchKeys(listOf(recording, sent, deletedOnWatch, neverSent), setOf(recordingSha, sentSha)) {
                    hashed += it.key
                    checksums[it.key]
                }
            }

        assertEquals(setOf(recording.key, sent.key), keys)
        // A recording matched by the checksum it was imported with is not read again.
        assertTrue(recording.key !in hashed)
    }

    @Test
    fun `the watch's recordings and planned routes all count, whatever case they arrive in`() {
        val entry = WatchActivityEntry("r.gpx", null, 1L, null, null, 10L, recordingSha.uppercase())
        val state =
            WatchActivitySyncUiState(
                watches =
                    listOf(
                        WatchActivityWatch("w1", "Watch", listOf(entry)),
                        WatchActivityWatch("w2", "Other", emptyList(), setOf(sentSha)),
                    ),
            )

        assertEquals(setOf(recordingSha, sentSha), state.watchShas)
    }

    private fun folderGpx(name: String): PhoneLibraryItem.FolderGpx {
        val id = phoneGpxFolderSourceId("content://documents/$name")
        return PhoneLibraryItem.FolderGpx(PhoneMapGpxItem(id, name, PhoneMapGpxTrack(id, emptyList()), true))
    }

    private fun route(
        id: String,
        exportId: String?,
    ) = RouteLibraryRoute(
        id = id,
        displayName = id,
        storedFileName = "$id.gpx",
        importedAtMillis = 1L,
        summary = RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0),
        sourceExportId = exportId,
    )
}
