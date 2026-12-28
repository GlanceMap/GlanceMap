package com.glancemap.trailcore.poi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OamPoiFoldersTest {
    private var nextId = 1

    private fun file(vararg folders: Pair<String, List<String>>): List<PoiFileCategory> {
        nextId = 1
        val root = 900
        return folders.flatMap { (folder, names) ->
            val folderId = nextId++
            listOf(PoiFileCategory(folderId, folder, root)) +
                names.map { PoiFileCategory(nextId++, it, folderId) }
        } + PoiFileCategory(root, "root", null)
    }

    private fun sort(categories: List<PoiFileCategory>): OamPoiFolders? {
        val withPlaces = categories.filter { it.parentId != null && it.parentId != 900 }
        return oamPoiFolders(categories, withPlaces.map { it.id }.toSet())
    }

    @Test
    fun theListHasNineFoldersAndFiftyTwoSubfoldersWithoutRepeats() {
        val approved = PoiSubfolder.entries - PoiSubfolder.OTHER_PLACES

        assertEquals(9, PoiFolder.entries.size)
        assertEquals(52, approved.size)
        assertEquals(PoiSubfolder.entries.size, PoiSubfolder.entries.distinctBy { it.title }.size)
        assertEquals(PoiFolder.entries.toList(), approved.map { it.folder }.distinct())
        assertEquals(PoiSubfolder.entries.sortedBy { it.folder }, PoiSubfolder.entries.toList())
    }

    @Test
    fun everyNameOfTheFilesBelongsToOneSubfolder() {
        val names = PoiSubfolder.entries.flatMap { it.fileNames.toList() }

        assertEquals(283, names.size)
        assertEquals(names.size, names.distinctBy { it.lowercase() }.size)
        val sorted = sort(file("010: Cycling / Radfahren" to names))!!
        assertEquals(names.size, sorted.subfolderOfCategory.size)
        assertEquals(emptyList<String>(), sorted.unknownNames)
        assertEquals((PoiSubfolder.entries - PoiSubfolder.OTHER_PLACES).toSet(), sorted.members.keys)
    }

    @Test
    fun savedIdsAreNegativeDistinctAndNeverChange() {
        val ids = PoiFolder.entries.map { it.id } + PoiSubfolder.entries.map { it.id }

        assertEquals(ids.size, ids.distinct().size)
        assertTrue(ids.all { it < 0 })
        assertEquals((1..9).map { it * -100 }, PoiFolder.entries.map { it.id })
        PoiFolder.entries.forEach { folder ->
            val expected = PoiSubfolder.entries.filter { it.folder == folder && it != PoiSubfolder.OTHER_PLACES }
            assertEquals(expected.indices.map { folder.id - it - 1 }, expected.map { it.id })
        }
        assertEquals(PoiSubfolder.SPRINGS, PoiSubfolder.ofId(-102))
        assertEquals(PoiFolder.OTHER, PoiFolder.ofId(-900))
        assertNull(PoiSubfolder.ofId(-100))
    }

    @Test
    fun aKindRepeatedInSeveralFoldersOfTheFileBecomesOneSubfolder() {
        val categories =
            file(
                "010: Cycling / Radfahren" to listOf("Drinking water / Trinkwasser", "Water Fill Up / Wasser"),
                "020: Hiking / Wandern" to listOf("Drinking water\u00A0/ Trinkwasser", "Springs / Quellen"),
                "040: Camping + Picnic / Camping" to listOf("drinking  water / Trinkwasser"),
            )

        val sorted = sort(categories)!!

        assertEquals(
            mapOf(PoiSubfolder.DRINKING_WATER to setOf(2, 3, 5, 8), PoiSubfolder.SPRINGS to setOf(6)),
            sorted.members,
        )
    }

    @Test
    fun namesWithCommasOrInTheMilitaryFolderGoToTheirOwnSubfolder() {
        val categories =
            file(
                "080: Emergency / Notfälle" to listOf("Lifeguard Place, Tower, Station, Base / Rettungsschwimmer"),
                "120: Transport Public / Verkehr" to listOf("Ferry Terminal / Fähre", "Tram Stop / Tram"),
                "250: Military / Militär" to listOf("Mil.Dangerous Areas / Gefahrenzone", "Bunkers / Bunker"),
            )

        val sorted = sort(categories)!!

        assertEquals(
            mapOf(
                PoiSubfolder.PUBLIC_TRANSPORT to setOf(4, 5),
                PoiSubfolder.OLD_SITES_AND_MINES to setOf(8),
                PoiSubfolder.EMERGENCY to setOf(2),
                PoiSubfolder.MILITARY_AREAS to setOf(7),
            ),
            sorted.members,
        )
        assertEquals(emptyList<String>(), sorted.unknownNames)
    }

    @Test
    fun aNewNameIsSortedByItsFolderInTheFileAndLogged() {
        val categories =
            file(
                "130: Shops / Geschäfte" to listOf("Books / Bücher", "Cheese Cellars / Käse"),
                "210: Sport / Sport" to listOf("Curling / Curling", "cheese cellars / Käse"),
                "250: Military / Militär" to listOf("Radar Sites / Radar"),
                "990: Something / Etwas" to listOf("Portals / Portale"),
            )

        val sorted = sort(categories)!!

        // The same new name under a second folder follows the first one, so it does not repeat.
        assertEquals(setOf(2, 3, 6), sorted.members[PoiSubfolder.OTHER_SHOPS])
        assertEquals(setOf(5), sorted.members[PoiSubfolder.SPORTS_GROUNDS])
        assertEquals(setOf(8), sorted.members[PoiSubfolder.MILITARY_AREAS])
        assertEquals(setOf(10), sorted.members[PoiSubfolder.OTHER_PLACES])
        assertEquals(
            listOf(
                "Cheese Cellars / Käse < 130: Shops / Geschäfte -> Other shops",
                "Curling / Curling < 210: Sport / Sport -> Sports grounds",
                "Radar Sites / Radar < 250: Military / Militär -> Military areas",
                "Portals / Portale < 990: Something / Etwas -> Other places",
            ),
            sorted.unknownNames,
        )
    }

    @Test
    fun placesFiledDirectlyInAFolderOrDeeperInTheFileAreStillSorted() {
        val categories =
            file("120: Transport Public / Verkehr" to listOf("Bus Stops / Haltestellen")) +
                PoiFileCategory(50, "Night Buses", 2) +
                PoiFileCategory(51, "Loop", 52) +
                PoiFileCategory(52, "Loop too", 51)

        val sorted = oamPoiFolders(categories, setOf(1, 2, 50, 51, 77))!!

        assertEquals(setOf(1, 2, 50), sorted.members[PoiSubfolder.PUBLIC_TRANSPORT])
        assertEquals(setOf(51, 77), sorted.members[PoiSubfolder.OTHER_PLACES])
    }

    @Test
    fun notesForMapEditorsAndMotorwayExitsAreLeftOut() {
        val categories =
            file(
                "200: Natural / Natur" to listOf("Peaks / Gipfel"),
                "240: Highway Facilities / Autobahn" to listOf("Motorway Junctions / Autobahn Kreuzungen"),
                "300: MappersInformation / MappersInformation" to listOf("noexit yes / noexit yes"),
            )

        val sorted = sort(categories)!!

        assertEquals(mapOf(PoiSubfolder.PEAKS to setOf(2)), sorted.members)
        assertEquals(setOf(4, 6), sorted.leftOut)
        assertTrue(isLeftOutOamPoiName("motorway junctions / Autobahn Kreuzungen"))
        assertEquals(emptyList<String>(), sorted.unknownNames)
    }

    @Test
    fun subfoldersWithoutPlacesAreNotListed() {
        val categories = file("200: Natural / Natur" to listOf("Peaks / Gipfel", "Cave / Höhle"))

        assertEquals(setOf(PoiSubfolder.PEAKS), oamPoiFolders(categories, setOf(2))!!.members.keys)
    }

    @Test
    fun filesFromOtherSourcesKeepTheirOwnFolders() {
        val refuges = listOf("refuge gardé", "point d'eau").mapIndexed { id, name -> PoiFileCategory(id, name, null) }
        val import =
            listOf(
                PoiFileCategory(1, "root", null),
                PoiFileCategory(2, "Drinking water", 1),
                PoiFileCategory(3, "Peaks", 1),
            )
        val numberedByHand =
            listOf(PoiFileCategory(1, "001: First day", null), PoiFileCategory(2, "Lunch", 1))

        listOf(emptyList(), refuges, import, numberedByHand).forEach { categories ->
            assertNull(oamPoiFolders(categories, categories.map { it.id }.toSet()))
        }
        assertNotNull(sort(file("200: Natural / Natur" to listOf("Peaks / Gipfel"))))
    }

    @Test
    fun aSubfolderStaysTickedWhenAnyOfItsOldFoldersWas() {
        val sorted =
            sort(
                file(
                    "010: Cycling / Radfahren" to listOf("Drinking water", "Springs"),
                    "020: Hiking / Wandern" to listOf("Drinking water", "Springs"),
                ),
            )!!

        assertEquals(setOf(PoiSubfolder.DRINKING_WATER.id), sorted.carriedOver { it in setOf(1, 5) })
        assertEquals(emptySet<Int>(), sorted.carriedOver { false })
    }
}
