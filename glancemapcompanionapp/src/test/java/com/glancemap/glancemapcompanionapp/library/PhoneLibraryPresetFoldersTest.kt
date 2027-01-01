package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.looksCreatedInApp
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneLibraryPresetFoldersTest {
    private val hikeFolder = PhoneLibraryPresetFolder.ACTIVITY_HIKE.id
    private val bikeFolder = PhoneLibraryPresetFolder.ACTIVITY_BIKE.id
    private val creationFolder = PhoneLibraryPresetFolder.MY_CREATION.id

    @Test
    fun myCreationLeadsThePresetFolders() {
        assertEquals(
            listOf(creationFolder, hikeFolder, bikeFolder),
            PhoneLibraryOrganization().withPresetFolders().folders.map(PhoneLibraryFolder::id),
        )
    }

    @Test
    fun routesSortIntoPresetFoldersAndImportsStayAtTheRoot() {
        val organization = PhoneLibraryOrganization()

        assertEquals(hikeFolder, organization.entry(route("walk", recorded = true, profile = "HIKE")).folderId)
        assertEquals(hikeFolder, organization.entry(route("old", recorded = true)).folderId)
        assertEquals(bikeFolder, organization.entry(route("ride", recorded = true, profile = "BIKE")).folderId)
        assertEquals(creationFolder, organization.entry(route("drawn", createdInApp = true)).folderId)
        assertNull(organization.entry(route("imported")).folderId)
        assertNull(organization.entry(PhoneLibraryItem.ReceivedGpx(File("watch.gpx"), 1L, 1L)).folderId)
    }

    @Test
    fun aRecordingFollowsItsActivityUntilTheUserMovesIt() {
        val ride = route("ride", recorded = true, profile = "BIKE")
        val reclassified = PhoneLibraryOrganization().classify(ride, PhoneLibraryActivity.HIKE)
        assertEquals(hikeFolder, reclassified.entry(ride).folderId)
    }

    @Test
    fun theUsersChoiceWinsOverAutoSortingEvenAtTheRoot() {
        val walk = route("walk", recorded = true)
        val imported = route("imported")
        val organization = PhoneLibraryOrganization().createFolder("trip", "Trip", null)

        val toRoot = organization.move(walk, null)
        assertNull(toRoot.entry(walk).folderId)
        assertEquals(listOf(walk), browse(listOf(walk), PhoneLibraryBrowseState(), toRoot))

        assertEquals("trip", organization.move(walk, "trip").entry(walk).folderId)
        assertEquals(bikeFolder, organization.move(imported, bikeFolder).entry(imported).folderId)

        // The choice survives saving: a reloaded Library does not sort the route back.
        val gson = Gson()
        val restored =
            validatePhoneLibraryOrganization(
                gson.fromJson(gson.toJson(toRoot), PhoneLibraryOrganization::class.java),
            )
        assertNull(restored.entry(walk).folderId)
    }

    @Test
    fun presetFoldersAlwaysExistAndCannotBeRenamedOrDeleted() {
        val organization = PhoneLibraryOrganization()
        PhoneLibraryPresetFolder.entries.forEach { preset ->
            assertEquals(PhoneLibraryFilter.GPX, organization.folder(preset.id)?.category)
            assertThrows(IllegalArgumentException::class.java) { organization.renameFolder(preset.id, "Mine") }
            assertThrows(IllegalArgumentException::class.java) { organization.deleteFolder(preset.id) }
        }
        val json = """{"folders":[{"id":"trip","name":"Trip"}]}"""
        val saved = Gson().fromJson(json, PhoneLibraryOrganization::class.java)
        val loaded = validatePhoneLibraryOrganization(saved)
        assertTrue(PhoneLibraryPresetFolder.entries.all { loaded.folder(it.id) != null })
        assertTrue(loaded.folder("trip") != null)
    }

    @Test
    fun aUserFolderNamedLikeAPresetNeverBreaksTheLibrary() {
        val json =
            """{"folders":[{"id":"mine","name":"My creation","category":"GPX"}],
               "entries":{"gpx/x":{"folderId":"${PhoneLibraryPresetFolder.MY_CREATION.id}","folderChosen":true}}}"""
        val loaded = validatePhoneLibraryOrganization(Gson().fromJson(json, PhoneLibraryOrganization::class.java))
        assertEquals("My creation", loaded.folder("mine")?.name)
        val localized = loaded.withPresetFolders { "Ma création" }
        assertEquals("Ma création", localized.folder(PhoneLibraryPresetFolder.MY_CREATION.id)?.name)
        assertEquals(loaded.folders.size, localized.folders.size)
    }

    @Test
    fun filtersListMatchingRoutesFromEveryFolder() {
        val walk = route("walk", recorded = true)
        val ride = route("ride", recorded = true, profile = "BIKE")
        val drawn = route("drawn", createdInApp = true)
        val imported = route("imported")
        val items = listOf(walk, ride, drawn, imported)
        val organization = PhoneLibraryOrganization()

        // Browsing: the root holds only what was not sorted; each preset folder holds its own routes.
        assertEquals(listOf(imported), browse(items, PhoneLibraryBrowseState(), organization))
        assertEquals(listOf(ride), browse(items, PhoneLibraryBrowseState(folderId = bikeFolder), organization))

        // A filter chip shows every match directly, from the root or from inside another folder.
        val recorded = PhoneLibraryBrowseState(kind = PhoneLibraryGpxKind.RECORDING)
        assertEquals(listOf(walk, ride), browse(items, recorded, organization))
        assertEquals(listOf(walk, ride), browse(items, recorded.copy(folderId = creationFolder), organization))
        val bikes = PhoneLibraryBrowseState(activity = PhoneLibraryActivity.BIKE)
        assertEquals(listOf(ride), browse(items, bikes.copy(folderId = hikeFolder), organization))
        assertEquals(
            listOf(drawn, imported),
            browse(items, PhoneLibraryBrowseState(kind = PhoneLibraryGpxKind.ROUTE), organization),
        )
        assertTrue(PhoneLibraryBrowseState(onMapOnly = true).filtersRoutes(PhoneLibraryFilter.GPX))
        assertFalse(PhoneLibraryBrowseState(query = "walk").filtersRoutes(PhoneLibraryFilter.GPX))
        assertFalse(PhoneLibraryBrowseState(kind = PhoneLibraryGpxKind.ROUTE).filtersRoutes(PhoneLibraryFilter.POIS))
    }

    @Test
    fun existingRoutesMadeInTheAppAreRecognisedFromTheirGpx() {
        val glanceMap = """<?xml version="1.0"?><gpx version="1.1" creator="GlanceMap" xmlns="x">"""
        val bRouter = """<gpx xmlns="x" creator='BRouter-1.7.8' version="1.1">"""
        val other = """<gpx version="1.1" creator="Komoot">"""

        assertTrue(route("a").route.looksCreatedInApp(glanceMap))
        assertTrue(route("b").route.looksCreatedInApp(bRouter))
        assertFalse(route("c").route.looksCreatedInApp(other))
        assertFalse(route("d", recorded = true).route.looksCreatedInApp(glanceMap))
        assertFalse(route("e").route.copy(sourceExportId = "watch").looksCreatedInApp(glanceMap))
        assertFalse(route("f").route.copy(publishedTrailId = "trail").looksCreatedInApp(bRouter))
    }

    private fun browse(
        items: List<PhoneLibraryItem>,
        browse: PhoneLibraryBrowseState,
        organization: PhoneLibraryOrganization,
    ) = browsePhoneLibraryItems(items, PhoneLibraryFilter.GPX, browse, organization)

    private fun route(
        id: String,
        recorded: Boolean = false,
        profile: String? = null,
        createdInApp: Boolean? = null,
    ) = PhoneLibraryItem.Gpx(
        RouteLibraryRoute(
            id,
            id,
            "$id.gpx",
            1L,
            RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0),
            isRecording = recorded,
            activityProfile = profile,
            createdInApp = createdInApp,
        ),
    )
}
