package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.hike.PhoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.hike.phoneHikeGpxFile
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.phoneLibraryGpxPickerItems
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class MissionGpxChoicesTest {
    @Test
    fun loadGpxListsEveryLibraryGpxNotOnlySavedRoutes() {
        // A phone recording lives in the GPX folder (the Library shows it under Activity Hike), not in the routes.
        val saved = route("saved", "Alan to Posedarje")
        val recording = folderItem("folder:content://tree/gpx/document/hike.gpx", "Morning hike", recording = true)
        val received = PhoneLibraryItem.ReceivedGpx(File("/watch/exports/watch.gpx"), 100L, 1L)
        val library = phoneLibraryGpxPickerItems(listOf(saved), listOf(recording), listOf(received))

        val choices = missionGpxChoices(library)

        assertEquals(listOf("gpx/saved", recording.libraryKey, received.key), choices.map { it.key })
        assertEquals(listOf("Alan to Posedarje", "Morning hike", "watch.gpx"), choices.map { it.title })
    }

    @Test
    fun everyListedLibraryFileResolvesToTheFileTheMissionSavesAsARoute() {
        val folder = PhoneLibraryItem.FolderGpx(folderItem("folder:content://tree/gpx/document/hike.gpx", "Hike"))
        val received = PhoneLibraryItem.ReceivedGpx(File("/watch/exports/watch.gpx"), 100L, 1L)

        assertEquals(PhoneHikeGpxFile.Folder("content://tree/gpx/document/hike.gpx"), phoneHikeGpxFile(folder.key))
        assertEquals(PhoneHikeGpxFile.Received("/watch/exports/watch.gpx"), phoneHikeGpxFile(received.key))
        assertEquals(
            MissionRouteSource.Library("saved"),
            PhoneLibraryItem.Gpx(route("saved", "Saved")).missionRouteSource(),
        )
    }

    @Test
    fun mapGpxWithoutAFileTheMissionCanSaveIsLeftOut() {
        val noFile = PhoneLibraryItem.FolderGpx(folderItem("draft", "Unsaved draft"))

        assertEquals(emptyList<PhoneLibraryItem>(), missionGpxChoices(listOf(noFile)))
    }

    private fun folderItem(
        id: String,
        title: String,
        recording: Boolean = false,
    ) = PhoneMapGpxItem(id, title, PhoneMapGpxTrack(id, emptyList()), enabled = true, isRecording = recording)

    private fun route(
        id: String,
        title: String,
    ) = RouteLibraryRoute(
        id = id,
        displayName = title,
        storedFileName = "$id.gpx",
        importedAtMillis = 1L,
        summary = RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0),
    )
}
