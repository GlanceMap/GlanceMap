package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.poi.PoiSubfolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapPoiCarriedChoicesTest {
    private val visibility = PhoneMapPoiSourceVisibilityPreferences(InMemorySharedPreferences())
    private val source = OamPoiFixture.source
    private val file = OamPoiFixture.FILE
    private val water = PoiSubfolder.DRINKING_WATER.id
    private val springs = PoiSubfolder.SPRINGS.id
    private val huts = PoiSubfolder.ALPINE_HUTS.id

    private fun hide(vararg categoryIds: Int) = visibility.setCategoriesEnabled(file, categoryIds.toSet(), false)

    private fun carryOver() = visibility.carryOverToSharedFolders(listOf(source))

    @Test
    fun aSharedFolderStartsOnWhenAnyFolderItReplacesWas() {
        // Only Hiking's springs were on; cycling's water and springs, hiking's water and the shops were off.
        hide(1, OamPoiFixture.CYCLING_WATER, OamPoiFixture.CYCLING_SPRINGS, OamPoiFixture.HIKING_WATER)
        hide(10, OamPoiFixture.SHOPS_BAKERIES)

        carryOver()

        assertEquals(mapOf(file to setOf(water, PoiSubfolder.GROCERIES.id)), visibility.disabledCategoryIds())
    }

    @Test
    fun choicesAreCarriedOverOnceAndLaterOnesStay() {
        hide(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER)
        carryOver()
        visibility.setCategoriesEnabled(file, setOf(water), true)
        visibility.setCategoriesEnabled(file, setOf(springs), false)

        carryOver()

        assertEquals(mapOf(file to setOf(springs)), visibility.disabledCategoryIds())
    }

    @Test
    fun anInterruptedCarryOverGivesTheSameResultNextTime() {
        hide(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER)
        visibility.setCategoriesEnabled(file, setOf(water), false)

        carryOver()

        assertEquals(mapOf(file to setOf(water)), visibility.disabledCategoryIds())
    }

    @Test
    fun theHiddenFileSwitchAndSinglePlacesStayAsTheyWere() {
        visibility.setEnabled(file, false)
        visibility.setPoisEnabled(file, setOf(7L), false)
        visibility.setPoisShown(file, setOf(8L), true)
        hide(OamPoiFixture.SHOPS_BAKERIES)

        carryOver()

        assertEquals(setOf(file), visibility.disabledFileNames())
        assertEquals(mapOf(file to setOf(7L)), visibility.hiddenPoiIds())
        assertEquals(mapOf(file to setOf(8L)), visibility.shownPoiIds())
    }

    @Test
    fun showFromFarAwayIsCarriedOverOnlyWhereTheUserChose() {
        val far = visibility.farCategories
        far.setFar(file, setOf(OamPoiFixture.HIKING_WATER), true)
        // One of the two old hut folders was switched off; the other still showed from far away.
        far.setFar(file, setOf(OamPoiFixture.HIKING_HUTS), false)

        carryOver()
        assertEquals(PhoneMapPoiFarChoices(on = mapOf(file to setOf(water, huts))), far.choices())

        far.setFar(file, setOf(OamPoiFixture.HIKING_HUTS, OamPoiFixture.CAMPING_HUTS), false)
        far.forget(file, setOf(huts))
        carryOver()
        assertEquals(setOf(huts), far.choices().off[file])
        assertEquals(setOf(water), far.choices().farCategoryIds(source))
    }

    @Test
    fun otherFilesKeepTheirChoices() {
        val own = PhoneMapPoiSource("alps.poi", true, categories = listOf(PoiSqliteCategory(2, "Water", null, 4)))
        visibility.setCategoriesEnabled("alps.poi", setOf(2), false)
        visibility.farCategories.setFar("alps.poi", setOf(2), true)

        visibility.carryOverToSharedFolders(listOf(own, source))

        assertEquals(mapOf("alps.poi" to setOf(2)), visibility.disabledCategoryIds())
        assertEquals(mapOf("alps.poi" to setOf(2)), visibility.farCategories.choices().on)
    }

    @Test
    fun carriedChoicesFollowARenameAndGoWithADelete() {
        hide(OamPoiFixture.SHOPS_BAKERIES)
        carryOver()

        visibility.rename(file, "pyrenees.poi")
        assertEquals(mapOf("pyrenees.poi" to setOf(PoiSubfolder.GROCERIES.id)), visibility.disabledCategoryIds())
        visibility.remove("pyrenees.poi")
        assertEquals(emptyMap<String, Set<Int>>(), visibility.disabledCategoryIds())
    }

    @Test
    fun aFileImportedAgainKeepsItsSharedFoldersButNotIdsThatMayHaveChanged() {
        visibility.setEnabled(file, false)
        visibility.setCategoriesEnabled(file, setOf(water, 40), false)
        visibility.farCategories.setFar(file, setOf(springs, 41), true)
        visibility.farCategories.setFar(file, setOf(huts), false)
        visibility.setPoisEnabled(file, setOf(7L), false)
        visibility.setPoisShown(file, setOf(8L), true)

        visibility.fileImportedAgain(file)

        assertEquals(emptySet<String>(), visibility.disabledFileNames())
        assertEquals(mapOf(file to setOf(water)), visibility.disabledCategoryIds())
        assertEquals(
            PhoneMapPoiFarChoices(on = mapOf(file to setOf(springs)), off = mapOf(file to setOf(huts))),
            visibility.farCategories.choices(),
        )
        assertNull(visibility.hiddenPoiIds()[file])
        assertNull(visibility.shownPoiIds()[file])
    }

    @Test
    fun aNewerDownloadForgetsOnlyThePlacesSwitchedOneByOne() {
        visibility.setEnabled(file, false)
        visibility.setCategoriesEnabled(file, setOf(water), false)
        visibility.setPoisEnabled(file, setOf(7L), false)
        visibility.setPoisShown(file, setOf(8L), true)
        visibility.setPoisEnabled("other.poi", setOf(9L), false)

        visibility.forgetPoisSwitchedOneByOne(file)

        assertEquals(setOf(file), visibility.disabledFileNames())
        assertEquals(mapOf(file to setOf(water)), visibility.disabledCategoryIds())
        assertEquals(mapOf("other.poi" to setOf(9L)), visibility.hiddenPoiIds())
        assertEquals(emptyMap<String, Set<Long>>(), visibility.shownPoiIds())
    }
}
