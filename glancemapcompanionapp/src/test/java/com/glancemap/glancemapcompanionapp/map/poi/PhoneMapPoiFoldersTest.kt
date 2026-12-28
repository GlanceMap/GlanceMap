package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteFiling
import com.glancemap.trailcore.poi.PoiFileCategory
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiPlaceCounts
import com.glancemap.trailcore.poi.PoiSubfolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPoiFoldersTest {
    private val contents = OamPoiFixture.contents
    private val source = OamPoiFixture.source
    private val water = PoiSubfolder.DRINKING_WATER.id
    private val springs = PoiSubfolder.SPRINGS.id
    private val huts = PoiSubfolder.ALPINE_HUTS.id

    @Test
    fun anOpenAndroMapsFileListsTheSharedFoldersOnceInTheirOrder() {
        assertEquals(
            listOf(
                PoiFolder.WATER.id to null,
                water to PoiFolder.WATER.id,
                springs to PoiFolder.WATER.id,
                PoiFolder.HUTS.id to null,
                huts to PoiFolder.HUTS.id,
                PoiFolder.FOOD.id to null,
                PoiSubfolder.GROCERIES.id to PoiFolder.FOOD.id,
                PoiSubfolder.OTHER_SHOPS.id to PoiFolder.FOOD.id,
            ),
            contents.categories.map { it.id to it.parentId },
        )
        assertEquals(26, contents.poiCount)
        assertEquals(setOf(OamPoiFixture.NOTES), contents.leftOutCategoryIds)
        assertEquals(1, contents.unknownCategoryNames.size)
        assertTrue(source.usesSharedFolders)
    }

    @Test
    fun aFileFromAnotherSourceKeepsItsOwnCategories() {
        val filing =
            PoiSqliteFiling(
                listOf(
                    PoiFileCategory(1, "root", null),
                    PoiFileCategory(100, "refuge gardé", 1),
                    PoiFileCategory(101, "point d'eau", 1),
                ),
                PoiPlaceCounts.of(listOf(setOf(100) to 3, setOf(101) to 4, setOf(100, 101) to 1)),
            )

        val own = filing.toFileContents(poiCount = 8)

        assertEquals(
            listOf(PoiSqliteCategory(100, "refuge gardé", null, 4), PoiSqliteCategory(101, "point d'eau", null, 5)),
            own.categories,
        )
        assertEquals(8, own.poiCount)
        assertEquals(8, own.places.placesIn(setOf(100, 101)))
        assertEquals(emptySet<Int>(), own.leftOutCategoryIds)
        val ownSource = PhoneMapPoiSource("alps.poi", true, categories = own.categories, places = own.places)
        assertFalse(ownSource.usesSharedFolders)
        assertEquals(setOf(101), ownSource.copy(disabledCategoryIds = setOf(101)).hiddenFileCategoryIds)
    }

    @Test
    fun aSwitchedOffFolderHidesAllTheFileCategoriesItStandsFor() {
        assertEquals(setOf(OamPoiFixture.NOTES), source.hiddenFileCategoryIds)
        assertEquals(
            setOf(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER, OamPoiFixture.NOTES),
            source.withCategoriesVisible(setOf(water), false).hiddenFileCategoryIds,
        )
        assertEquals(setOf(water, huts), source.categories.listedIdsOf(setOf(2, 5, 7, 9)))
    }

    @Test
    fun aPlaceShowsWhileOneOfItsFoldersIsOn() {
        val waterOff = source.withCategoriesVisible(setOf(water), false)

        assertTrue(waterOff.showsAnyOf(setOf(water, springs)))
        assertFalse(waterOff.showsAnyOf(setOf(water)))
        assertTrue(waterOff.showsAnyOf(emptySet()))
    }

    @Test
    fun hidingAFolderDoesNotBringBackAPlaceHiddenOnItsOwn() {
        val oneHidden = source.copy(hiddenPois = mapOf(7L to setOf(water, springs), 8L to setOf(water)))

        val waterOff = oneHidden.withCategoriesVisible(setOf(water), false)
        assertEquals(setOf(7L), waterOff.hiddenPois.keys)
        val bothOff = waterOff.withCategoriesVisible(setOf(springs), false)
        assertEquals(emptySet<Long>(), bothOff.hiddenPois.keys)
        // Switching a folder on shows all of it, as before.
        assertEquals(emptySet<Long>(), oneHidden.withCategoriesVisible(setOf(springs, water), true).hiddenPois.keys)
    }

    @Test
    fun aPlaceShownOnItsOwnFollowsItsFolderAgainOnceThatIsSwitched() {
        val oneShown =
            source.copy(
                disabledCategoryIds = setOf(water, springs),
                shownPois = mapOf(7L to setOf(water), 8L to setOf(springs)),
            )

        assertEquals(setOf(8L), oneShown.withCategoriesVisible(setOf(water), true).shownPois.keys)
        assertEquals(setOf(8L), oneShown.withCategoriesVisible(setOf(water), false).shownPois.keys)
    }

    @Test
    fun everySharedFolderHasALabelAndAnIcon() {
        val ids = PoiFolder.entries.map { it.id } + PoiSubfolder.entries.map { it.id }

        assertEquals(ids.toSet(), phoneMapPoiFolderAppearances.keys)
        assertEquals(ids.size, phoneMapPoiFolderAppearances.values.distinctBy { it.label }.size)
        assertEquals(PhoneMapPoiIcon.HUT, phoneMapPoiCategoryIcon(source.categories.first { it.id == huts }))
        assertEquals(PhoneMapPoiIcon.WATER, phoneMapPoiCategoryIcon(PoiSqliteCategory(4, "point d'eau", null, 1)))
    }
}
