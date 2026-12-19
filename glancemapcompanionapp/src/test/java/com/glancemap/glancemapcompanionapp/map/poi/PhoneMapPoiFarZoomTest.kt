package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.viewportPoiSql
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapPoiFarZoomTest {
    @Test
    fun zoomBandsSwitchAtSevenAndTen() {
        assertEquals(PhoneMapPoiZoomBand.NONE, phoneMapPoiZoomBand(6.9))
        assertEquals(PhoneMapPoiZoomBand.FAR, phoneMapPoiZoomBand(7.0))
        assertEquals(PhoneMapPoiZoomBand.FAR, phoneMapPoiZoomBand(9.9))
        assertEquals(PhoneMapPoiZoomBand.NEAR, phoneMapPoiZoomBand(10.0))
    }

    @Test
    fun farZoomCapsTheResultsAndCloserZoomKeepsTheRequestedLimit() {
        assertEquals(0, PhoneMapPoiZoomBand.NONE.resultLimit(180))
        assertEquals(60, PhoneMapPoiZoomBand.FAR.resultLimit(180))
        assertEquals(40, PhoneMapPoiZoomBand.FAR.resultLimit(40))
        assertEquals(180, PhoneMapPoiZoomBand.NEAR.resultLimit(180))
    }

    @Test
    fun hutRefugeShelterAndSummitCategoriesShowFromFarAwayByDefault() {
        listOf(
            "Alpine Huts",
            "Peaks",
            "cabane non gardée",
            "refuge gardé",
            "Sommet",
            "wilderness_hut",
            "alpine_hut",
            "Shelter",
            "Abri",
            "Rifugio",
            "Berghütte",
            "Gipfel",
            "Bivouac",
            "Schronisko",
        ).forEach { assertTrue(it, isDefaultFarPoiCategoryName(it)) }
        listOf(
            "Water",
            "point d'eau",
            "gîte d'étape",
            "bâtiment en montagne",
            "Camping",
            "Viewpoints",
            "Parking",
            "Shutters",
            "Other",
        ).forEach { assertFalse(it, isDefaultFarPoiCategoryName(it)) }
    }

    @Test
    fun theUsersChoiceWinsOverTheDefaultAndSubCategoriesFollowAFarParent() {
        val categories =
            listOf(
                PoiSqliteCategory(1, "Alpine Huts", null, 4),
                PoiSqliteCategory(2, "Water", null, 9),
                PoiSqliteCategory(3, "Peaks", null, 2),
                PoiSqliteCategory(4, "Guarded", 1, 1),
            )

        assertEquals(setOf(1, 3, 4), phoneMapPoiFarCategoryIds(categories, emptySet(), emptySet()))
        assertEquals(setOf(2, 4), phoneMapPoiFarCategoryIds(categories, setOf(2), setOf(1, 3)))
    }

    @Test
    fun aParentLoopInAFileDoesNotRecurseForever() {
        val categories = listOf(PoiSqliteCategory(1, "A", 2, 0), PoiSqliteCategory(2, "B", 1, 0))

        assertEquals(emptySet<Int>(), phoneMapPoiFarCategoryIds(categories, emptySet(), emptySet()))
    }

    @Test
    fun farZoomReadsOnlyFarCategoriesAndOneByOneChoicesStillApply() {
        val filter =
            PhoneMapPoiViewportFilter(
                disabledCategoryIds = mapOf("alps.poi" to setOf(3)),
                oneByOne =
                    PhoneMapPoiOneByOne(
                        hidden = mapOf("alps.poi" to setOf(10L)),
                        shown = mapOf("jura.poi" to setOf(20L)),
                    ),
                farCategoryIds = mapOf("alps.poi" to setOf(1, 3)),
            )

        assertNull(filter.sourceFilter("alps.poi", PhoneMapPoiZoomBand.NONE))
        assertEquals(
            PhoneMapPoiSourceFilter(setOf(3), setOf(10L), emptySet()),
            filter.sourceFilter("alps.poi", PhoneMapPoiZoomBand.NEAR),
        )
        // A hidden category stays hidden even when shown from far away; a POI hidden one by one stays hidden.
        assertEquals(
            PhoneMapPoiSourceFilter(setOf(3), setOf(10L), emptySet(), requiredCategoryIds = setOf(1)),
            filter.sourceFilter("alps.poi", PhoneMapPoiZoomBand.FAR),
        )
        // A file with no far category still shows the POIs switched on one by one, and nothing else.
        assertEquals(
            PhoneMapPoiSourceFilter(emptySet(), emptySet(), setOf(20L), requiredCategoryIds = emptySet()),
            filter.sourceFilter("jura.poi", PhoneMapPoiZoomBand.FAR),
        )
        assertNull(filter.sourceFilter("coast.poi", PhoneMapPoiZoomBand.FAR))
        assertEquals(
            PhoneMapPoiSourceFilter(emptySet(), emptySet(), emptySet()),
            filter.sourceFilter("coast.poi", PhoneMapPoiZoomBand.NEAR),
        )
    }

    @Test
    fun farCategoriesAreMatchedInSqlBesideTheHiddenOnes() {
        val sql = viewportPoiSql(excludedCategoryCount = 1, requiredCategoryCount = 2)

        assertTrue(sql.contains("NOT EXISTS (SELECT 1 FROM poi_category_map hidden"))
        assertTrue(
            sql.contains(
                "AND EXISTS (SELECT 1 FROM poi_category_map far WHERE far.id = pi.id AND far.category IN (?, ?))",
            ),
        )
        assertFalse(viewportPoiSql(0).contains("far.category"))
    }

    @Test
    fun theFarSwitchIsSavedAndFollowsRenamesDeletesAndReset() {
        val visibility = PhoneMapPoiSourceVisibilityPreferences(InMemorySharedPreferences())
        val far = visibility.farCategories

        far.setFar("alps.poi", setOf(2), true)
        far.setFar("alps.poi", setOf(1), false)
        far.setFar("jura.poi", setOf(5), true)
        assertEquals(
            PhoneMapPoiFarChoices(
                on = mapOf("alps.poi" to setOf(2), "jura.poi" to setOf(5)),
                off = mapOf("alps.poi" to setOf(1)),
            ),
            far.choices(),
        )

        far.setFar("alps.poi", setOf(1), true)
        assertEquals(setOf(1, 2), far.choices().on["alps.poi"])
        assertNull(far.choices().off["alps.poi"])

        visibility.rename("alps.poi", "alpes.poi")
        assertEquals(setOf(1, 2), far.choices().on["alpes.poi"])
        assertNull(far.choices().on["alps.poi"])

        visibility.remove("jura.poi")
        assertEquals(setOf("alpes.poi"), far.choices().on.keys)

        visibility.resetVisibility(setOf("alpes.poi"))
        assertEquals(PhoneMapPoiFarChoices(), far.choices())
    }
}
