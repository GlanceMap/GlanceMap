package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryEntryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryPresetFolder
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripLibraryFilesTest {
    private val link =
        TripLibraryLink(
            routeFolderId = "routes",
            routeFolderName = "Tour",
            poiFolderId = "pois",
            poiFolderName = "Tour",
            savedDays =
                mapOf(
                    "d1" to TripLibraryDayFile("day-1", "k1"),
                    "d2" to TripLibraryDayFile("day-2", "k2"),
                ),
            poiFileName = "Tour.poi",
            savedSourceRouteIds = setOf("full"),
        )
    private val organization =
        PhoneLibraryOrganization()
            .createFolder("routes", "Tour", null, PhoneLibraryFilter.GPX)
            .createFolder("pois", "Tour", null, PhoneLibraryFilter.POIS)
            .withTripEntries(listOf(tripRouteKey("day-1"), tripRouteKey("day-2")), "routes")
            .withTripEntries(listOf(tripPoiKey("Tour.poi")), "pois")

    @Test
    fun tripFilesSitInTheirFolderAsAChosenPlaceSoTheyNeverSortIntoAPreset() {
        val entry = organization.entries.getValue(tripRouteKey("day-1"))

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
    fun aNewDayFileStartsWithTheActivityOfTheRouteItIsCutFrom() {
        val summary = RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0)
        val full = RouteLibraryRoute("full", "Tour", "full.gpx", 1L, summary)
        val hike = full.copy(id = "hike")
        val chosen = organization.classify(PhoneLibraryItem.Gpx(full), PhoneLibraryActivity.BIKE)
        val sources = mapOf(tripRouteKey("day-3") to full, tripRouteKey("day-4") to hike, tripRouteKey("day-5") to null)

        val activities = chosen.activitiesOf(sources)
        assertEquals(mapOf(tripRouteKey("day-3") to PhoneLibraryActivity.BIKE), activities)
        val filed = chosen.withTripEntries(sources.keys.toList(), "routes", activities)
        assertEquals(PhoneLibraryActivity.BIKE, filed.entries.getValue(tripRouteKey("day-3")).activity)
        assertNull(filed.entries.getValue(tripRouteKey("day-4")).activity)

        // A choice made on the day file itself is never replaced.
        val own = filed.classify(PhoneLibraryItem.Gpx(full.copy(id = "day-3")), PhoneLibraryActivity.HIKE)
        val again = own.withTripEntries(listOf(tripRouteKey("day-3")), "routes", activities)
        assertEquals(PhoneLibraryActivity.HIKE, again.entries.getValue(tripRouteKey("day-3")).activity)
        // A trip's own copy of a day keeps that day's choice.
        val copied = filed.withActivityOf(tripRouteKey("day-3"), tripRouteKey("copy"))
        assertEquals(PhoneLibraryActivity.BIKE, copied.entries.getValue(tripRouteKey("copy")).activity)
    }

    @Test
    fun deletingATripKeepsItsFoldersUnlessAsked() {
        assertEquals(TripLibraryRemoval(), tripLibraryRemoval(link, TripLibraryDeletion(), organization))
    }

    @Test
    fun checkedFoldersGoWithTheirLinkedFilesButMovedOutFilesStay() {
        val movedOut = organization.withTripEntries(listOf(tripRouteKey("day-2")), "pois")

        val removal = tripLibraryRemoval(link, TripLibraryDeletion(routeFolder = true), movedOut)

        assertEquals(setOf("day-1"), removal.routeIds)
        assertNull(removal.poiFileName)
        assertEquals(setOf("routes"), removal.folderIds)
        val both = tripLibraryRemoval(link, TripLibraryDeletion(routeFolder = true, poiFolder = true), movedOut)
        assertEquals("Tour.poi", both.poiFileName)
        assertEquals(setOf("routes", "pois"), both.folderIds)
    }

    @Test
    fun aFolderTheUserAlreadyDeletedIsNotOfferedNorDeleted() {
        val withoutRoutes = organization.copy(folders = organization.folders.filterNot { it.id == "routes" })

        val days = setOf("day-1", "day-2")
        assertEquals(
            TripLibraryFolders(
                null,
                0,
                "Tour",
                poiFolderId = "pois",
                dayRouteIds = days,
                nightsPoiFileName = "Tour.poi",
            ),
            link.folders(withoutRoutes),
        )
        assertEquals(
            TripLibraryFolders("Tour", 2, "Tour", "routes", "pois", days, "Tour.poi"),
            link.folders(organization),
        )
        val removal = tripLibraryRemoval(link, TripLibraryDeletion(routeFolder = true), withoutRoutes)
        assertTrue(removal.routeIds.isEmpty() && removal.folderIds.isEmpty())
    }

    @Test
    fun aSourceSharedByTwoTripsStaysHiddenUntilTheLastLinkIsGone() {
        val other = TripLibraryLink(savedSourceRouteIds = setOf("full", "other"))

        assertTrue(tripSourcesToShow(setOf("full"), listOf(other)).isEmpty())
        assertEquals(setOf("full"), tripSourcesToShow(setOf("full"), emptyList()))
    }

    @Test
    fun linksSurviveSavingAndAnAbsentLinkMeansUnlinked() {
        val restored = decodeTripLibraryLinks(encodeTripLibraryLinks(mapOf("trip" to link)))

        assertEquals(mapOf("trip" to link), restored)
        assertEquals(emptyMap<String, TripLibraryLink>(), decodeTripLibraryLinks(null))
        assertNull(decodeTripLibraryLinks("not json"))
        val bare = decodeTripLibraryLinks("""{"links":{"trip":{}}}""")?.getValue("trip")
        assertTrue(bare != null && bare.days.isEmpty() && bare.sourceRouteIds.isEmpty() && bare.routeFolderId == null)
    }

    @Test
    fun nightsAreNamedAfterTheirStopOrNumbered() {
        val names = TripLibraryNames({ "Day $it" }, { n, s -> "Day $n – $s" }, { "Night $it" }, "Nights")
        val refuge =
            TripPlanDay(
                "d1",
                2,
                "full",
                overnight = "Refuge du Lac",
                overnightType = TripOvernight.REFUGE,
            )

        val named = tripNightPoint(refuge, GeoPoint(45.0, 6.0), names)
        val numbered = tripNightPoint(refuge.copy(overnight = null), GeoPoint(45.0, 6.0), names)

        assertEquals(mapOf("name" to "Refuge du Lac", "tourism" to "alpine_hut"), named.tags)
        assertEquals("Nights", named.categoryName)
        assertEquals("Night 2", numbered.tags["name"])
        assertTrue(listOf(named).tripPoiContentKey() != listOf(numbered).tripPoiContentKey())
    }

    @Test
    fun onlyTheFileATripWroteIsItsPoiFile() {
        val nights = mapOf("comment" to TRIP_POI_COMMENT, "writer" to TRIP_POI_WRITER)
        val unread = { error("The owner already decides") }

        assertTrue(isTripPoiFile("trip", "key", nights + (TRIP_POI_OWNER_KEY to "trip"), unread))
        // Claimed before the write, so the link has no content key yet.
        assertTrue(isTripPoiFile("trip", null, nights + (TRIP_POI_OWNER_KEY to "trip"), unread))
        assertFalse(isTripPoiFile("trip", "key", nights + (TRIP_POI_OWNER_KEY to "other"), unread))
        assertFalse(isTripPoiFile("trip", "key", mapOf("comment" to "Huts", "writer" to "other-app"), unread))
        assertFalse(isTripPoiFile("trip", null, mapOf("comment" to "My places", "writer" to TRIP_POI_WRITER), unread))
        assertFalse(isTripPoiFile("trip", null, emptyMap(), unread))
    }

    @Test
    fun filesWrittenBeforeTheOwnerWasStoredStayLinkedByTheirContent() {
        val nights = mapOf("comment" to TRIP_POI_COMMENT, "writer" to TRIP_POI_WRITER)

        assertTrue(isTripPoiFile("trip", "key", nights) { "key" })
        assertTrue(isTripPoiFile("trip", "two\nlines", nights) { "two lines" })
        assertFalse(isTripPoiFile("trip", "key", nights) { "another trip" })
        assertFalse(isTripPoiFile("trip", "key", nights) { null })
        assertTrue(isTripPoiFile("trip", null, nights) { "stopped before the link was saved" })
    }
}
