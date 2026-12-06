package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryOrganization
import com.glancemap.glancemapcompanionapp.library.renameFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionLibraryPlanTest {
    private val names =
        MissionLibraryNames(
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

        val wanted = missionLibraryWantedDays(days, names)

        assertEquals(listOf("Day 1", "Day 3 – Col du Lac"), wanted.map(MissionLibraryWantedDay::name))
        assertEquals(listOf("a", "b"), wanted.map { it.day.id })
    }

    @Test
    fun theFirstSyncCreatesEveryDayFile() {
        val wanted = missionLibraryWantedDays(listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0)), names)

        val changes = missionLibraryDayChanges(wanted, emptyMap(), emptyMap())

        assertEquals(listOf("a", "b"), changes.create.map { it.day.id })
        assertTrue(changes.rewrite.isEmpty() && changes.rename.isEmpty() && changes.delete.isEmpty())
    }

    @Test
    fun aNightDragRewritesOnlyTheTwoAffectedDaysInPlace() {
        val before = listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0, end = 9.0), day("c", 3, start = 9.0))
        val written = written(missionLibraryWantedDays(before, names))
        val after = listOf(day("a", 1, end = 6.0), day("b", 2, start = 6.0, end = 9.0), day("c", 3, start = 9.0))

        val changes = missionLibraryDayChanges(missionLibraryWantedDays(after, names), written, shown(written))

        assertEquals(listOf("route-a", "route-b"), changes.rewrite.map { it.second })
        assertTrue(changes.create.isEmpty() && changes.delete.isEmpty() && changes.rename.isEmpty())
    }

    @Test
    fun removingADayDeletesExactlyItsFileAndRenumbersTheRest() {
        val before = listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0, end = 9.0), day("c", 3, start = 9.0))
        val written = written(missionLibraryWantedDays(before, names))
        val after = listOf(day("a", 1, end = 5.0), day("c", 2, start = 9.0))

        val changes = missionLibraryDayChanges(missionLibraryWantedDays(after, names), written, shown(written))

        assertEquals(setOf("route-b"), changes.delete)
        // Day c's number is part of its GPX track name, so its file is rewritten and renamed "Day 2".
        assertEquals(listOf("route-c" to "Day 2"), changes.rewrite.map { it.second to it.first.name })
    }

    @Test
    fun aDayFileRenamedInTheLibraryGetsItsNameBackAndADeletedOneComesBack() {
        val days = listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0))
        val written = written(missionLibraryWantedDays(days, names))
        val library = mapOf("route-a" to "My own name")

        val changes = missionLibraryDayChanges(missionLibraryWantedDays(days, names), written, library)

        assertEquals(mapOf("route-a" to "Day 1"), changes.rename)
        assertEquals(listOf("b"), changes.create.map { it.day.id })
        assertTrue(changes.delete.isEmpty())
    }

    @Test
    fun folderNamesAvoidCollisionsAndRecogniseTheirOwnSuffix() {
        assertEquals("Tour", uniqueMissionFolderName("Tour", listOf("Other")))
        assertEquals("Tour (2)", uniqueMissionFolderName("Tour", listOf("tour")))
        assertEquals("Tour (3)", uniqueMissionFolderName(" Tour ", listOf("Tour", "Tour (2)")))
        assertEquals(80, uniqueMissionFolderName("x".repeat(90), listOf("x".repeat(80))).length)
        assertTrue("Tour (2)".isMissionFolderNameFor("Tour"))
        assertTrue("tour".isMissionFolderNameFor("Tour"))
        assertFalse("Tour 2025".isMissionFolderNameFor("Tour"))
    }

    @Test
    fun aMissionFolderIsCreatedOnceAndFollowsAMissionRenameUntilTheUserRenamesIt() {
        val start = PhoneLibraryOrganization().createFolder("mine", "Tour", null)
        val none = MissionFolderLink(null, null, removed = false)

        val (created, link) = start.withMissionFolder(none, "Tour", PhoneLibraryFilter.GPX) { "mission" }
        assertEquals("Tour (2)", created.folder("mission")?.name)
        assertEquals(MissionFolderLink("mission", "Tour (2)", removed = false), link)
        val again = created.withMissionFolder(link, "Tour", PhoneLibraryFilter.GPX) { error("not created twice") }
        assertEquals(created to link, again)

        val (renamed, renamedLink) = created.withMissionFolder(link, "Alps", PhoneLibraryFilter.GPX) { "unused" }
        assertEquals("Alps", renamed.folder("mission")?.name)
        assertEquals("Alps", renamedLink.name)

        val userNamed = renamed.renameFolder("mission", "Summer")
        val (kept, keptLink) = userNamed.withMissionFolder(renamedLink, "Pyrenees", PhoneLibraryFilter.GPX) { "x" }
        assertEquals("Summer", kept.folder("mission")?.name)
        assertEquals(renamedLink, keptLink)
    }

    @Test
    fun aMissionFolderTheUserDeletedIsNotCreatedAgain() {
        val link = MissionFolderLink("gone", "Tour", removed = false)

        val (organization, removed) =
            PhoneLibraryOrganization().withMissionFolder(link, "Tour", PhoneLibraryFilter.POIS) { "new" }

        assertTrue(removed.removed)
        assertNull(removed.id)
        assertNull(organization.folder("new"))
        assertEquals(
            organization to removed,
            organization.withMissionFolder(removed, "Tour", PhoneLibraryFilter.POIS) { "new" },
        )
    }

    private fun written(wanted: List<MissionLibraryWantedDay>): Map<String, MissionLibraryDayFile> {
        val files = wanted.map { it.day.id to MissionLibraryDayFile("route-${it.day.id}", it.contentKey) }
        return files.toMap()
    }

    /** The names the Library shows, as the first sync gave them to days a, b and c. */
    private fun shown(written: Map<String, MissionLibraryDayFile>): Map<String, String> {
        val order = listOf("a", "b", "c")
        return written.entries.associate { (dayId, file) -> file.routeId to "Day ${order.indexOf(dayId) + 1}" }
    }

    @Test
    fun aMissionPoiFileNeverTakesTheNameOfAnExistingPoiFile() {
        val existing = listOf("Alps.poi", "Lakes (2).poi")

        assertEquals("Alps (2).poi", missionPoiFileName("Alps", existing, "Nights"))
        assertEquals("Alps (2).poi", missionPoiFileName("Alps.poi", existing, "Nights"))
        assertEquals("ALPS (2).poi", missionPoiFileName("ALPS.POI", existing, "Nights"))
        assertEquals("Alps (2).poi", missionPoiFileName("  Alps  ", existing, "Nights"))
        assertEquals("Lakes.poi", missionPoiFileName("Lakes", existing, "Nights"))
        assertEquals("Ecrins - north.poi", missionPoiFileName("Ecrins / north", existing, "Nights"))
    }

    @Test
    fun aMissionNamedOnlyAfterTheExtensionUsesTheFallback() {
        assertEquals("Nights.poi", missionPoiFileName(".poi", emptyList(), "Nights"))
        assertEquals("Nights (2).poi", missionPoiFileName("  ", listOf("nights.poi"), "Nights"))
    }

    @Test
    fun aReservedDayFileIsRewrittenWhenWrittenAndCreatedAgainWhenNot() {
        val wanted = missionLibraryWantedDays(listOf(day("a", 1, end = 5.0), day("b", 2, start = 5.0)), names)
        val written =
            mapOf(
                "a" to MissionLibraryDayFile("route-a", UNFILED_DAY_CONTENT_KEY),
                "b" to MissionLibraryDayFile("route-b", UNFILED_DAY_CONTENT_KEY),
            )

        // Only route-a reached the Library before the earlier sync stopped.
        val changes = missionLibraryDayChanges(wanted, written, mapOf("route-a" to "Day 1"))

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
    ) = MissionPlanDay(
        id = id,
        dayNumber = number,
        routeId = "full",
        name = name,
        startDistanceMeters = start,
        endDistanceMeters = end,
        adventureId = "mission",
    )
}
