package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.renameFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripLibraryPlanTest {
    private val names =
        TripLibraryNames(
            day = { "Day $it" },
            namedDay = { number, name -> "Day $number – $name" },
            night = { "Night $it" },
            nightsCategory = "Nights",
        )

    @Test
    fun hikingDaysGetNamedFilesAndRestDaysKeepTheirNumber() {
        val days =
            listOf(
                day("a", 1, end = 10_000.0),
                day("rest", 2).copy(routeId = null, isRestDay = true),
                day("b", 3, start = 10_000.0, name = "Col du Lac"),
                day("blank", 4).copy(routeId = null),
            )

        val wanted = tripLibraryWantedDays(days, names)

        assertEquals(listOf("Day 1", "Day 3 – Col du Lac"), wanted.map(TripLibraryWantedDay::name))
        assertEquals(listOf("a", "b"), wanted.map { it.day.id })
    }

    @Test
    fun theFirstSyncCreatesEveryDayFile() {
        val wanted = tripLibraryWantedDays(listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0)), names)

        val changes = tripLibraryDayChanges(wanted, emptyMap(), emptyMap())

        assertEquals(listOf("a", "b"), changes.create.map { it.day.id })
        assertTrue(changes.rewrite.isEmpty() && changes.rename.isEmpty() && changes.delete.isEmpty())
    }

    @Test
    fun aNightDragRewritesOnlyTheTwoAffectedDaysInPlace() {
        val before = listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0, end = 9.0), day("c", 3, start = 9.0))
        val written = written(tripLibraryWantedDays(before, names))
        val after = listOf(day("a", 1, end = 6.0), day("b", 2, start = 6.0, end = 9.0), day("c", 3, start = 9.0))

        val changes = tripLibraryDayChanges(tripLibraryWantedDays(after, names), written, shown(written))

        assertEquals(listOf("route-a", "route-b"), changes.rewrite.map { it.second })
        assertTrue(changes.create.isEmpty() && changes.delete.isEmpty() && changes.rename.isEmpty())
    }

    @Test
    fun removingADayDeletesExactlyItsFileAndRenumbersTheRest() {
        val before = listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0, end = 9.0), day("c", 3, start = 9.0))
        val written = written(tripLibraryWantedDays(before, names))
        val after = listOf(day("a", 1, end = 5.0), day("c", 2, start = 9.0))

        val changes = tripLibraryDayChanges(tripLibraryWantedDays(after, names), written, shown(written))

        assertEquals(setOf("route-b"), changes.delete)
        // Day c's number is part of its GPX track name, so its file is rewritten and renamed "Day 2".
        assertEquals(listOf("route-c" to "Day 2"), changes.rewrite.map { it.second to it.first.name })
    }

    @Test
    fun aDayFileRenamedInTheLibraryGetsItsNameBackAndADeletedOneComesBack() {
        val days = listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0))
        val written = written(tripLibraryWantedDays(days, names))
        val library = mapOf("route-a" to "My own name")

        val changes = tripLibraryDayChanges(tripLibraryWantedDays(days, names), written, library)

        assertEquals(mapOf("route-a" to "Day 1"), changes.rename)
        assertEquals(listOf("b"), changes.create.map { it.day.id })
        assertTrue(changes.delete.isEmpty())
    }

    @Test
    fun folderNamesAvoidCollisionsAndRecogniseTheirOwnSuffix() {
        assertEquals("Tour", uniqueTripFolderName("Tour", listOf("Other")))
        assertEquals("Tour (2)", uniqueTripFolderName("Tour", listOf("tour")))
        assertEquals("Tour (3)", uniqueTripFolderName(" Tour ", listOf("Tour", "Tour (2)")))
        assertEquals(80, uniqueTripFolderName("x".repeat(90), listOf("x".repeat(80))).length)
        assertTrue("Tour (2)".isTripFolderNameFor("Tour"))
        assertTrue("tour".isTripFolderNameFor("Tour"))
        assertFalse("Tour 2025".isTripFolderNameFor("Tour"))
    }

    @Test
    fun aTripFolderIsCreatedOnceAndFollowsATripRenameUntilTheUserRenamesIt() {
        val start = PhoneLibraryOrganization().createFolder("mine", "Tour", null)
        val none = TripFolderLink(null, null, removed = false)

        val (created, link) = start.withTripFolder(none, "Tour", PhoneLibraryFilter.GPX) { "trip" }
        assertEquals("Tour (2)", created.folder("trip")?.name)
        assertEquals(TripFolderLink("trip", "Tour (2)", removed = false), link)
        val again = created.withTripFolder(link, "Tour", PhoneLibraryFilter.GPX) { error("not created twice") }
        assertEquals(created to link, again)

        val (renamed, renamedLink) = created.withTripFolder(link, "Alps", PhoneLibraryFilter.GPX) { "unused" }
        assertEquals("Alps", renamed.folder("trip")?.name)
        assertEquals("Alps", renamedLink.name)

        val userNamed = renamed.renameFolder("trip", "Summer")
        val (kept, keptLink) = userNamed.withTripFolder(renamedLink, "Pyrenees", PhoneLibraryFilter.GPX) { "x" }
        assertEquals("Summer", kept.folder("trip")?.name)
        assertEquals(renamedLink, keptLink)
    }

    @Test
    fun aTripFolderTheUserDeletedIsNotCreatedAgain() {
        val link = TripFolderLink("gone", "Tour", removed = false)

        val (organization, removed) =
            PhoneLibraryOrganization().withTripFolder(link, "Tour", PhoneLibraryFilter.POIS) { "new" }

        assertTrue(removed.removed)
        assertNull(removed.id)
        assertNull(organization.folder("new"))
        assertEquals(
            organization to removed,
            organization.withTripFolder(removed, "Tour", PhoneLibraryFilter.POIS) { "new" },
        )
    }

    private fun written(wanted: List<TripLibraryWantedDay>): Map<String, TripLibraryDayFile> {
        val files = wanted.map { it.day.id to TripLibraryDayFile("route-${it.day.id}", it.contentKey) }
        return files.toMap()
    }

    /** The names the Library shows, as the first sync gave them to days a, b and c. */
    private fun shown(written: Map<String, TripLibraryDayFile>): Map<String, String> {
        val order = listOf("a", "b", "c")
        return written.entries.associate { (dayId, file) -> file.routeId to "Day ${order.indexOf(dayId) + 1}" }
    }

    @Test
    fun aTripPoiFileNeverTakesTheNameOfAnExistingPoiFile() {
        val existing = listOf("Alps.poi", "Lakes (2).poi")

        assertEquals("Alps (2).poi", tripPoiFileName("Alps", existing, "Nights"))
        assertEquals("Alps (2).poi", tripPoiFileName("Alps.poi", existing, "Nights"))
        assertEquals("ALPS (2).poi", tripPoiFileName("ALPS.POI", existing, "Nights"))
        assertEquals("Alps (2).poi", tripPoiFileName("  Alps  ", existing, "Nights"))
        assertEquals("Lakes.poi", tripPoiFileName("Lakes", existing, "Nights"))
        assertEquals("Ecrins - north.poi", tripPoiFileName("Ecrins / north", existing, "Nights"))
    }

    @Test
    fun aTripNamedOnlyAfterTheExtensionUsesTheFallback() {
        assertEquals("Nights.poi", tripPoiFileName(".poi", emptyList(), "Nights"))
        assertEquals("Nights (2).poi", tripPoiFileName("  ", listOf("nights.poi"), "Nights"))
    }

    @Test
    fun aReservedDayFileIsRewrittenWhenWrittenAndCreatedAgainWhenNot() {
        val wanted = tripLibraryWantedDays(listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0)), names)
        val written =
            mapOf(
                "a" to TripLibraryDayFile("route-a", UNFILED_DAY_CONTENT_KEY),
                "b" to TripLibraryDayFile("route-b", UNFILED_DAY_CONTENT_KEY),
            )

        // Only route-a reached the Library before the earlier sync stopped.
        val changes = tripLibraryDayChanges(wanted, written, mapOf("route-a" to "Day 1"))

        assertTrue(written.getValue("a").isUnfiled)
        assertEquals(listOf("a" to "route-a"), changes.rewrite.map { (want, id) -> want.day.id to id })
        assertEquals(listOf("b"), changes.create.map { it.day.id })
        assertTrue(changes.delete.isEmpty())
    }

    private fun day(
        id: String,
        number: Int,
        start: Double = 0.0,
        end: Double? = null,
        name: String? = null,
    ) = TripPlanDay(
        id = id,
        dayNumber = number,
        routeId = "full",
        name = name,
        startDistanceMeters = start,
        endDistanceMeters = end,
        tripId = "trip",
    )
}
