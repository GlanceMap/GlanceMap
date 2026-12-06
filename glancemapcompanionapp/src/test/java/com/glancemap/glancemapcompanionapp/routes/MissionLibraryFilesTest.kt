package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryEntryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryPresetFolder
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionLibraryFilesTest {
    private val link =
        MissionLibraryLink(
            routeFolderId = "routes",
            routeFolderName = "Tour",
            poiFolderId = "pois",
            poiFolderName = "Tour",
            savedDays =
                mapOf(
                    "d1" to MissionLibraryDayFile("day-1", "k1"),
                    "d2" to MissionLibraryDayFile("day-2", "k2"),
                ),
            poiFileName = "Tour.poi",
            savedSourceRouteIds = setOf("full"),
        )
    private val organization =
        PhoneLibraryOrganization()
            .createFolder("routes", "Tour", null, PhoneLibraryFilter.GPX)
            .createFolder("pois", "Tour", null, PhoneLibraryFilter.POIS)
            .withMissionEntries(listOf(missionRouteKey("day-1"), missionRouteKey("day-2")), "routes")
            .withMissionEntries(listOf(missionPoiKey("Tour.poi")), "pois")

    @Test
    fun missionFilesSitInTheirFolderAsAChosenPlaceSoTheyNeverSortIntoAPreset() {
        val entry = organization.entries.getValue(missionRouteKey("day-1"))

        assertEquals(PhoneLibraryEntryOrganization(folderId = "routes", folderChosen = true), entry)
        // A day file made in the app would otherwise sort into My creation.
        val dayFile =
            PhoneLibraryItem.Gpx(
                RouteLibraryRoute(
                    "day-1",
                    "Day 1",
                    "day-1.gpx",
                    1L,
                    RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0),
                    createdInApp = true,
                ),
            )
        assertEquals(PhoneLibraryPresetFolder.MY_CREATION.id, PhoneLibraryOrganization().entry(dayFile).folderId)
        assertEquals("routes", organization.entry(dayFile).folderId)
    }

    @Test
    fun deletingAMissionKeepsItsFoldersUnlessAsked() {
        assertEquals(MissionLibraryRemoval(), missionLibraryRemoval(link, MissionLibraryDeletion(), organization))
    }

    @Test
    fun checkedFoldersGoWithTheirLinkedFilesButMovedOutFilesStay() {
        val movedOut = organization.withMissionEntries(listOf(missionRouteKey("day-2")), "pois")

        val removal = missionLibraryRemoval(link, MissionLibraryDeletion(routeFolder = true), movedOut)

        assertEquals(setOf("day-1"), removal.routeIds)
        assertNull(removal.poiFileName)
        assertEquals(setOf("routes"), removal.folderIds)
        val both = missionLibraryRemoval(link, MissionLibraryDeletion(routeFolder = true, poiFolder = true), movedOut)
        assertEquals("Tour.poi", both.poiFileName)
        assertEquals(setOf("routes", "pois"), both.folderIds)
    }

    @Test
    fun aFolderTheUserAlreadyDeletedIsNotOfferedNorDeleted() {
        val withoutRoutes = organization.copy(folders = organization.folders.filterNot { it.id == "routes" })

        assertEquals(MissionLibraryFolders(null, 0, "Tour", poiFolderId = "pois"), link.folders(withoutRoutes))
        assertEquals(MissionLibraryFolders("Tour", 2, "Tour", "routes", "pois"), link.folders(organization))
        val removal = missionLibraryRemoval(link, MissionLibraryDeletion(routeFolder = true), withoutRoutes)
        assertTrue(removal.routeIds.isEmpty() && removal.folderIds.isEmpty())
    }

    @Test
    fun aSourceSharedByTwoMissionsStaysHiddenUntilTheLastLinkIsGone() {
        val other = MissionLibraryLink(savedSourceRouteIds = setOf("full", "other"))

        assertTrue(missionSourcesToShow(setOf("full"), listOf(other)).isEmpty())
        assertEquals(setOf("full"), missionSourcesToShow(setOf("full"), emptyList()))
    }

    @Test
    fun linksSurviveSavingAndAnAbsentLinkMeansUnlinked() {
        val restored = decodeMissionLibraryLinks(encodeMissionLibraryLinks(mapOf("mission" to link)))

        assertEquals(mapOf("mission" to link), restored)
        assertEquals(emptyMap<String, MissionLibraryLink>(), decodeMissionLibraryLinks(null))
        assertNull(decodeMissionLibraryLinks("not json"))
        val bare = decodeMissionLibraryLinks("""{"links":{"mission":{}}}""")?.getValue("mission")
        assertTrue(bare != null && bare.days.isEmpty() && bare.sourceRouteIds.isEmpty() && bare.routeFolderId == null)
    }

    @Test
    fun nightsAreNamedAfterTheirStopOrNumbered() {
        val names = MissionLibraryNames({ "Day $it" }, { n, s -> "Day $n – $s" }, { "Night $it" }, "Nights")
        val refuge =
            MissionPlanDay(
                "d1",
                2,
                "full",
                overnight = "Refuge du Lac",
                overnightType = MissionOvernight.REFUGE,
            )

        val named = missionNightPoint(refuge, GeoPoint(45.0, 6.0), names)
        val numbered = missionNightPoint(refuge.copy(overnight = null), GeoPoint(45.0, 6.0), names)

        assertEquals(mapOf("name" to "Refuge du Lac", "tourism" to "alpine_hut"), named.tags)
        assertEquals("Nights", named.categoryName)
        assertEquals("Night 2", numbered.tags["name"])
        assertTrue(listOf(named).missionPoiContentKey() != listOf(numbered).missionPoiContentKey())
    }
}
