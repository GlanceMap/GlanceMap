package com.glancemap.glancemapcompanionapp.library

import com.glancemap.glancemapcompanionapp.routes.Trip
import com.glancemap.glancemapcompanionapp.routes.TripLibraryFolders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneLibraryTripsTest {
    private val organization =
        PhoneLibraryOrganization()
            .createFolder("alps-routes", "Alps", null, PhoneLibraryFilter.GPX)
            .createFolder("alps-pois", "Alps", null, PhoneLibraryFilter.POIS)
            .createFolder("croatia-routes", "Croatia trip", null, PhoneLibraryFilter.GPX)
            .createFolder("croatia-pois", "Croatia", null, PhoneLibraryFilter.POIS)
            .createFolder("mine", "Mine", null, PhoneLibraryFilter.GPX)

    private val trips =
        PhoneLibraryTrips(
            trips =
                listOf(
                    Trip("croatia", "Croatia"),
                    Trip("alps", "Alps"),
                    Trip("unlinked", "Unlinked"),
                ),
            folders =
                mapOf(
                    "croatia" to TripLibraryFolders(routeFolderId = "croatia-routes", poiFolderId = "croatia-pois"),
                    "alps" to TripLibraryFolders(routeFolderId = "alps-routes", poiFolderId = "alps-pois"),
                ),
        )

    @Test
    fun eachTabListsTheTripsOwnFoldersInTripOrder() {
        assertEquals(
            listOf("croatia-routes", "alps-routes"),
            trips.libraryFolders(organization, PhoneLibraryFilter.GPX).map(PhoneLibraryFolder::id),
        )
        assertEquals(
            listOf("croatia-pois", "alps-pois"),
            trips.libraryFolders(organization, PhoneLibraryFilter.POIS).map(PhoneLibraryFolder::id),
        )
    }

    @Test
    fun aTripFolderFindsTheTripThatMadeIt() {
        assertEquals("croatia", trips.tripFor("croatia-routes")?.id)
        assertEquals("alps", trips.tripFor("alps-pois")?.id)
        assertNull(trips.tripFor("mine"))
    }

    @Test
    fun aFolderTheUserDeletedIsNotListed() {
        val withoutAlps = organization.deleteFolder("alps-routes")

        assertEquals(
            listOf("croatia-routes"),
            trips.libraryFolders(withoutAlps, PhoneLibraryFilter.GPX).map(PhoneLibraryFolder::id),
        )
    }

    @Test
    fun searchMatchesTheTripOrTheFolderName() {
        assertEquals(
            listOf("croatia-routes"),
            trips.libraryFolders(organization, PhoneLibraryFilter.GPX, "trip").map(PhoneLibraryFolder::id),
        )
        assertEquals(
            listOf("croatia-routes"),
            trips.libraryFolders(organization, PhoneLibraryFilter.GPX, "croat").map(PhoneLibraryFolder::id),
        )
    }
}
