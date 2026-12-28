package com.glancemap.glancemapwearos.data.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class PoiCategoryTreeTest {
    private val group = SyntheticTopGroup.WATER.syntheticId

    /** The app's group around springs and fountains, and a file's own food folder around bakeries. */
    private val tree =
        PoiCategoryTree(mapOf(group to null, SPRING to group, FOUNTAIN to group, FOOD to null, BAKERY to FOOD))

    @Test
    fun `ticking one folder ticks its group but not what else is in it`() {
        assertEquals(setOf(SPRING, group), tree.tickedAfter(emptySet(), SPRING, enabled = true))
    }

    @Test
    fun `a group loses its tick with the last folder inside`() {
        val both = setOf(group, SPRING, FOUNTAIN)

        assertEquals(setOf(group, FOUNTAIN), tree.tickedAfter(both, SPRING, enabled = false))
        assertEquals(emptySet<Int>(), tree.tickedAfter(setOf(group, FOUNTAIN), FOUNTAIN, enabled = false))
    }

    @Test
    fun `a group switches everything in it`() {
        assertEquals(setOf(group, SPRING, FOUNTAIN), tree.tickedAfter(emptySet(), group, enabled = true))
        assertEquals(setOf(FOOD), tree.tickedAfter(setOf(group, SPRING, FOUNTAIN, FOOD), group, enabled = false))
    }

    @Test
    fun `a file's own category with others inside keeps its own tick`() {
        // It holds places itself, which ticking a category inside must not bring on the map.
        assertEquals(setOf(BAKERY), tree.tickedAfter(emptySet(), BAKERY, enabled = true))
        assertEquals(setOf(FOOD), tree.tickedAfter(setOf(FOOD, BAKERY), BAKERY, enabled = false))
        assertEquals(setOf(FOOD, BAKERY), tree.tickedAfter(emptySet(), FOOD, enabled = true))
    }

    @Test
    fun `a group ticked on its own by an earlier version is cleared`() {
        assertEquals(setOf(FOOD), tree.withFolderTicks(setOf(group, FOOD)))
    }

    @Test
    fun `categories inside each other in a circle still end`() {
        val circle = PoiCategoryTree(mapOf(1 to 2, 2 to 1))

        assertEquals(setOf(1, 2), circle.tickedAfter(emptySet(), 1, enabled = true))
    }

    private companion object {
        const val SPRING = 3
        const val FOUNTAIN = 4
        const val FOOD = 1
        const val BAKERY = 2
    }
}
