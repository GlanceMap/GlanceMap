package com.glancemap.glancemapwearos.data.repository

import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiPlaceCounts
import com.glancemap.trailcore.poi.PoiSubfolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PoiCategoryMetadataTest {
    private val oam = OamPoiFixture.metadata
    private val other = OtherPoiFixture.metadata
    private val water = PoiSubfolder.DRINKING_WATER.id
    private val springs = PoiSubfolder.SPRINGS.id
    private val huts = PoiSubfolder.ALPINE_HUTS.id

    @Test
    fun `an OpenAndroMaps file lists the shared folders once and in their order`() {
        assertEquals(
            listOf(
                PoiFolder.WATER.id,
                water,
                springs,
                PoiFolder.HUTS.id,
                huts,
                PoiFolder.FOOD.id,
                PoiSubfolder.GROCERIES.id,
                PoiSubfolder.OTHER_SHOPS.id,
            ),
            oam.categories.map { it.id },
        )
        assertTrue(oam.usesSharedFolders)
        assertEquals(listOf(0, 1, 1, 0, 1, 0, 1, 1), oam.categories.map { it.depth })
        assertTrue(oam.categories.all { it.hasChildren == (it.parentId == null) })
    }

    @Test
    fun `a place in two folders counts once in each and once in the total`() {
        val everything = oam.categories.map { it.id }.toSet()

        assertEquals(13, oam.places.placesIn(setOf(water)))
        assertEquals(6, oam.places.placesIn(setOf(springs)))
        assertEquals(17, oam.places.placesIn(setOf(PoiFolder.WATER.id, water, springs)))
        assertEquals(26, oam.places.placesIn(everything))
    }

    @Test
    fun `a folder asks the file for every category it stands for and never for the notes`() {
        val everything = oam.categories.map { it.id }.toSet()

        assertEquals(setOf(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_WATER), oam.fileCategoryIds(setOf(water)))
        assertEquals(emptySet<Int>(), oam.fileCategoryIds(setOf(PoiFolder.WATER.id)))
        assertFalse(OamPoiFixture.NOTES in oam.fileCategoryIds(everything))
    }

    @Test
    fun `an unknown kind goes by its folder in the file and is reported`() {
        assertEquals(setOf(OamPoiFixture.NEW_KIND), oam.fileCategoryIds(setOf(PoiSubfolder.OTHER_SHOPS.id)))
        assertEquals(1, oam.unknownNames.size)
        assertTrue(oam.unknownNames.single().startsWith("Cheese Cellars"))
    }

    @Test
    fun `ticks saved for the old folders move to the ones that replace them`() {
        // The watch kept the first of the same-named categories, and the id of its own old group.
        val saved = setOf(OamPoiFixture.CYCLING_WATER, OamPoiFixture.HIKING_HUTS, SyntheticTopGroup.WATER.syntheticId)

        assertEquals(setOf(water, huts), oam.listedCategoryIds(saved))
        assertEquals(setOf(water, huts), oam.listedCategoryIds(setOf(water, huts)))
        assertEquals(emptySet<Int>(), oam.listedCategoryIds(setOf(SyntheticTopGroup.WATER.syntheticId)))
    }

    @Test
    fun `other files keep their own categories inside the app's groups`() {
        val names = other.categories.associate { it.name to it.parentId }

        assertFalse(other.usesSharedFolders)
        assertEquals(setOf("Water", "Spring", "Fountain", "Services", "Food", "Bakery"), names.keys)
        assertEquals(SyntheticTopGroup.WATER.syntheticId, names["Spring"])
        assertEquals(OtherPoiFixture.FOOD, names["Bakery"])
        assertTrue(other.unknownNames.isEmpty())
    }

    @Test
    fun `other files count different places and a group brings in nothing of its own`() {
        val group = SyntheticTopGroup.WATER.syntheticId

        assertEquals(8, other.places.placesIn(setOf(group, OtherPoiFixture.SPRING, OtherPoiFixture.FOUNTAIN)))
        assertEquals(5, other.places.placesIn(setOf(group, OtherPoiFixture.SPRING)))
        assertEquals(setOf(OtherPoiFixture.SPRING), other.fileCategoryIds(setOf(group, OtherPoiFixture.SPRING)))
    }

    @Test
    fun `same-named categories of other files are still one row over all of them`() {
        val merged =
            poiCategoryMetadata(
                listOf(RawPoiCategory(4, "Peak", null), RawPoiCategory(9, "Peaks", null)),
                PoiPlaceCounts.of(listOf(setOf(4) to 2, setOf(9) to 3, setOf(4, 9) to 1)),
            )
        val peaks = merged.categories.single { it.name == "Peaks" }

        assertEquals(6, merged.places.placesIn(setOf(peaks.id)))
        assertEquals(setOf(4, 9), merged.fileCategoryIds(setOf(peaks.id)))
        assertEquals(setOf(peaks.id), merged.listedCategoryIds(setOf(9)))
    }
}
