package com.glancemap.glancemapcompanionapp.library

import androidx.compose.ui.state.ToggleableState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.storedId
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.withoutSyntheticRoot
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLibraryPoiBrowserTest {
    private val categories =
        listOf(
            PoiSqliteCategory(10, "Huts", null, 186),
            PoiSqliteCategory(11, "Water", null, 112),
            PoiSqliteCategory(12, "Mountain", null, 0),
            PoiSqliteCategory(13, "Peaks", 12, 80),
            PoiSqliteCategory(14, "Passes", 12, 34),
        )
    private val source = PhoneMapPoiSource("alps.poi", true, poiCount = 412, categories = categories)

    @Test
    fun filesSortIntoTheWatchSections() {
        assertEquals(PhoneLibraryPoiSection.MY_CREATION, source.copy(fileName = "my-places.poi").section())
        assertEquals(PhoneLibraryPoiSection.GPX_WAYPOINTS, source.copy(fileName = "tmb__waypoints.poi").section())
        assertEquals(PhoneLibraryPoiSection.FILES, source.section())
    }

    @Test
    fun aSyntheticRootIsDroppedSoItsChildrenBecomeTheTopLevel() {
        val withRoot =
            listOf(PoiSqliteCategory(1, "root", null, 0)) +
                categories.map { if (it.parentId == null) it.copy(parentId = 1) else it }
        assertEquals(categories, withoutSyntheticRoot(withRoot))
        assertEquals(categories, withoutSyntheticRoot(categories))
    }

    @Test
    fun countsAndStatesFollowHiddenCategoriesAndTheFileToggle() {
        assertEquals(PhoneLibraryFolderVisibilityCount(412, 412), source.visibilityCount(null))
        val someHidden = source.copy(disabledCategoryIds = setOf(13))
        assertEquals(PhoneLibraryFolderVisibilityCount(34, 114), someHidden.visibilityCount(12))
        assertEquals(ToggleableState.Indeterminate, someHidden.visibilityState(12))
        assertEquals(ToggleableState.On, someHidden.visibilityState(11))
        assertEquals(ToggleableState.Off, someHidden.visibilityState(13))
        val fileHidden = source.copy(isEnabled = false)
        assertEquals(PhoneLibraryFolderVisibilityCount(0, 412), fileHidden.visibilityCount(null))
        assertEquals(ToggleableState.Off, fileHidden.visibilityState(10))
    }

    @Test
    fun poisHiddenOneByOneLeaveTheirCategoryOnButPartlyShown() {
        val oneHidden = source.copy(hiddenPois = mapOf(7L to setOf(13)))
        assertEquals(PhoneLibraryFolderVisibilityCount(79, 80), oneHidden.visibilityCount(13))
        assertEquals(PhoneLibraryFolderVisibilityCount(113, 114), oneHidden.visibilityCount(12))
        assertEquals(PhoneLibraryFolderVisibilityCount(411, 412), oneHidden.visibilityCount(null))
        assertEquals(ToggleableState.Indeterminate, oneHidden.visibilityState(13))
        assertEquals(ToggleableState.On, oneHidden.visibilityState(14))
        // The category's own switch stays on, so a tap on it hides the category instead of undoing.
        assertTrue(oneHidden.listedScopeShown(13))

        val peak = PhoneMapPoi("alps.poi#7", "alps.poi", GeoPoint(45.0, 6.0), PoiType.PEAK, "Dôme", null)
        val other = peak.copy(id = "alps.poi#8")
        assertFalse(oneHidden.isPoiShown(peak, 13))
        assertTrue(oneHidden.isPoiShown(other, 13))
        // A hidden category or file switches its POIs off.
        val categoryHidden = source.copy(disabledCategoryIds = setOf(13))
        assertFalse(categoryHidden.listedScopeShown(13))
        assertFalse(categoryHidden.isPoiShown(other, 13))
        assertFalse(source.copy(isEnabled = false).listedScopeShown(13))
        assertTrue(source.listedScopeShown(13))
    }

    @Test
    fun switchingOnACategoryOfAHiddenFileShowsOnlyThatCategory() {
        val fileHidden = source.copy(isEnabled = false)
        val reveal = fileHidden.scopeChange(13, visible = true)
        assertEquals(true, reveal.fileVisible)
        assertEquals(setOf(10, 11, 12, 14), reveal.othersHidden)
        assertEquals(setOf(13), reveal.categories)
        assertTrue(reveal.visible)
        // In a shown file a category switch only changes that category, and the file switch the whole file.
        val inShownFile = source.scopeChange(13, visible = true)
        assertNull(inShownFile.fileVisible)
        assertEquals(emptySet<Int>(), inShownFile.othersHidden)
        assertEquals(setOf(12, 13, 14), source.scopeChange(12, visible = false).categories)
        val fileOff = source.scopeChange(null, visible = false)
        assertEquals(false, fileOff.fileVisible)
        assertEquals(emptySet<Int>(), fileOff.categories)
        assertEquals(setOf(10, 11, 12, 13, 14), source.scopeChange(null, visible = true).categories)
    }

    @Test
    fun poisShownOneByOneInsideAHiddenCategoryCountAndShowAsPartlyShown() {
        val oneShown = source.copy(disabledCategoryIds = setOf(13), shownPois = mapOf(7L to setOf(13)))
        assertEquals(PhoneLibraryFolderVisibilityCount(1, 80), oneShown.visibilityCount(13))
        assertEquals(PhoneLibraryFolderVisibilityCount(35, 114), oneShown.visibilityCount(12))
        assertEquals(ToggleableState.Indeterminate, oneShown.visibilityState(13))
        // The category itself stays off, so its switch turns it on rather than off.
        assertFalse(oneShown.listedScopeShown(13))

        val peak = PhoneMapPoi("alps.poi#7", "alps.poi", GeoPoint(45.0, 6.0), PoiType.PEAK, "Dôme", null)
        assertTrue(oneShown.isPoiShown(peak, 13))
        assertFalse(oneShown.isPoiShown(peak.copy(id = "alps.poi#8"), 13))
        // A hidden file shows nothing, whatever was switched on inside it.
        assertFalse(oneShown.copy(isEnabled = false).isPoiShown(peak, 13))
        assertEquals(ToggleableState.Off, oneShown.copy(isEnabled = false).visibilityState(13))
    }

    @Test
    fun hidingEveryPoiOfACategoryTurnsItOff() {
        val single = source.copy(categories = categories + PoiSqliteCategory(15, "Springs", null, 1))
        assertEquals(ToggleableState.Off, single.copy(hiddenPois = mapOf(3L to setOf(15))).visibilityState(15))
        val uncategorised =
            PhoneMapPoiSource("gpx__waypoints.poi", true, poiCount = 3, hiddenPois = mapOf(1L to emptySet()))
        assertEquals(PhoneLibraryFolderVisibilityCount(2, 3), uncategorised.visibilityCount(null))
    }

    @Test
    fun myCreationIsListedBeforeAnyPlaceIsSaved() {
        val files = listOf(PhoneLibraryItem.Pois(PhoneMapPoiSource("alps.poi", true)))
        val sections = phoneLibraryPoiSections(files, PhoneLibraryBrowseState())
        assertEquals(
            listOf(PhoneLibraryPoiSection.MY_CREATION, PhoneLibraryPoiSection.FILES),
            sections.keys.toList(),
        )
        assertEquals(emptyList<PhoneLibraryItem>(), sections[PhoneLibraryPoiSection.MY_CREATION])
        val nothingYet = phoneLibraryPoiSections(emptyList(), PhoneLibraryBrowseState())
        assertEquals(listOf(PhoneLibraryPoiSection.MY_CREATION), nothingYet.keys.toList())
        // A search, a folder or the Waypoints chip only lists what matches.
        val narrowed =
            listOf(
                PhoneLibraryBrowseState(query = "alp"),
                PhoneLibraryBrowseState(folderId = "f"),
                PhoneLibraryBrowseState(poiSection = PhoneLibraryPoiSection.GPX_WAYPOINTS),
            )
        narrowed.forEach { browse ->
            assertTrue(PhoneLibraryPoiSection.MY_CREATION !in phoneLibraryPoiSections(files, browse))
        }
    }

    @Test
    fun theWaypointsChipListsOnlyGpxWaypointFiles() {
        val files =
            listOf("alps.poi", "tmb__waypoints.poi", "my-places.poi").map {
                PhoneLibraryItem.Pois(PhoneMapPoiSource(it, true))
            }
        val organization = PhoneLibraryOrganization()
        val all = browsePhoneLibraryItems(files, PhoneLibraryFilter.POIS, PhoneLibraryBrowseState(), organization)
        assertEquals(3, all.size)
        val waypoints =
            browsePhoneLibraryItems(
                files,
                PhoneLibraryFilter.POIS,
                PhoneLibraryBrowseState(poiSection = PhoneLibraryPoiSection.GPX_WAYPOINTS),
                organization,
            )
        assertEquals(listOf("tmb__waypoints.poi"), waypoints.map { (it as PhoneLibraryItem.Pois).source.fileName })
    }

    @Test
    fun categoryTreesAndBackNavigationFollowTheHierarchy() {
        assertEquals(setOf(12, 13, 14), source.categoryTree(12))
        val inPeaks = PhoneLibraryBrowseState(poiFile = "alps.poi", poiCategoryId = 13)
        assertEquals(12, inPeaks.poiParent(source).poiCategoryId)
        val inMountain = inPeaks.copy(poiCategoryId = 12)
        assertNull(inMountain.poiParent(source).poiCategoryId)
        assertEquals("alps.poi", inMountain.poiParent(source).poiFile)
        assertNull(inMountain.copy(poiCategoryId = null).poiParent(source).poiFile)
    }

    @Test
    fun leafCategoriesAndSingleCategoryFilesListTheirPois() {
        assertFalse(source.listsPois(null))
        assertFalse(source.listsPois(12))
        assertTrue(source.listsPois(13))
        val places = source.copy(categories = listOf(PoiSqliteCategory(2, "Saved places", null, 12)))
        assertTrue(places.listsPois(null))
    }

    @Test
    fun storedIdsComeFromTheMapId() {
        val poi = PhoneMapPoi("my-places.poi#42", "my-places.poi", GeoPoint(45.0, 6.0), PoiType.GENERIC, "Spring", null)
        assertEquals(42L, poi.storedId())
        assertNull(poi.copy(id = "broken").storedId())
    }
}
