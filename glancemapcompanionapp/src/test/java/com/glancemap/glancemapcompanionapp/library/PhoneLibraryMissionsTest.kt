package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.routes.MissionAdventure
import com.glancemap.glancemapcompanionapp.routes.MissionLibraryFolders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneLibraryMissionsTest {
    private val organization =
        PhoneLibraryOrganization()
            .createFolder("alps-routes", "Alps", null, PhoneLibraryFilter.GPX)
            .createFolder("alps-pois", "Alps", null, PhoneLibraryFilter.POIS)
            .createFolder("croatia-routes", "Croatia trip", null, PhoneLibraryFilter.GPX)
            .createFolder("croatia-pois", "Croatia", null, PhoneLibraryFilter.POIS)
            .createFolder("mine", "Mine", null, PhoneLibraryFilter.GPX)

    private val missions =
        PhoneLibraryMissions(
            adventures =
                listOf(
                    MissionAdventure("croatia", "Croatia"),
                    MissionAdventure("alps", "Alps"),
                    MissionAdventure("unlinked", "Unlinked"),
                ),
            folders =
                mapOf(
                    "croatia" to MissionLibraryFolders(routeFolderId = "croatia-routes", poiFolderId = "croatia-pois"),
                    "alps" to MissionLibraryFolders(routeFolderId = "alps-routes", poiFolderId = "alps-pois"),
                ),
        )

    @Test
    fun eachTabListsTheMissionsOwnFoldersInMissionOrder() {
        assertEquals(
            listOf("croatia-routes", "alps-routes"),
            missions.libraryFolders(organization, PhoneLibraryFilter.GPX).map(PhoneLibraryFolder::id),
        )
        assertEquals(
            listOf("croatia-pois", "alps-pois"),
            missions.libraryFolders(organization, PhoneLibraryFilter.POIS).map(PhoneLibraryFolder::id),
        )
    }

    @Test
    fun aMissionFolderFindsTheMissionThatMadeIt() {
        assertEquals("croatia", missions.adventureFor("croatia-routes")?.id)
        assertEquals("alps", missions.adventureFor("alps-pois")?.id)
        assertNull(missions.adventureFor("mine"))
    }

    @Test
    fun aFolderTheUserDeletedIsNotListed() {
        val withoutAlps = organization.deleteFolder("alps-routes")

        assertEquals(
            listOf("croatia-routes"),
            missions.libraryFolders(withoutAlps, PhoneLibraryFilter.GPX).map(PhoneLibraryFolder::id),
        )
    }

    @Test
    fun searchMatchesTheMissionOrTheFolderName() {
        assertEquals(
            listOf("croatia-routes"),
            missions.libraryFolders(organization, PhoneLibraryFilter.GPX, "trip").map(PhoneLibraryFolder::id),
        )
        assertEquals(
            listOf("croatia-routes"),
            missions.libraryFolders(organization, PhoneLibraryFilter.GPX, "croat").map(PhoneLibraryFolder::id),
        )
    }
}
