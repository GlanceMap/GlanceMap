package com.glancemap.glancemapwearos.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class PoiRepositoryCategoriesTest {
    @Test
    fun aCategoryNestedInsideItsOwnNameStillGivesAList() {
        val raw =
            listOf(
                RawPoiCategory(id = 1, name = "Shop", parent = null),
                RawPoiCategory(id = 2, name = "Bakery", parent = 1),
                RawPoiCategory(id = 3, name = "Shops", parent = 2),
                RawPoiCategory(id = 4, name = "shop", parent = 2),
            )
        val counts = mapOf(1 to 5, 2 to 3, 3 to 1, 4 to 2)

        val (collapsed, aliases) = collapseDuplicateRetainedCategories(raw)
        val weights = buildCategorySortWeights(collapsed, counts, aliases)
        val tree = buildCategoryTree(collapsed, weights)

        assertEquals(setOf(1, 4), aliases[1])
        assertEquals(setOf("Shop", "Bakery", "Shops"), tree.map { it.name }.toSet())
    }
}
