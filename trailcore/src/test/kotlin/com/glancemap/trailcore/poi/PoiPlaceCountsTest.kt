package com.glancemap.trailcore.poi

import org.junit.Assert.assertEquals
import org.junit.Test

class PoiPlaceCountsTest {
    private val counts =
        PoiPlaceCounts.of(
            listOf(
                setOf(1) to 10,
                setOf(1, 2) to 3,
                setOf(2, 1) to 2,
                setOf(3) to 4,
                emptySet<Int>() to 9,
            ),
        )

    @Test
    fun aPlaceInTwoFoldersCountsOnce() {
        assertEquals(15, counts.placesIn(setOf(1)))
        assertEquals(5, counts.placesIn(setOf(2)))
        assertEquals(15, counts.placesIn(setOf(1, 2)))
        assertEquals(19, counts.placesIn(setOf(1, 2, 3)))
        assertEquals(0, counts.placesIn(emptySet()))
        assertEquals(setOf(1, 2, 3), counts.categoryIds)
    }

    @Test
    fun regroupedPlacesStillCountOnceAndDroppedOnesGoAway() {
        val target = mapOf(1 to -101, 2 to -101)

        assertEquals(PoiPlaceCounts(mapOf(setOf(-101) to 15)), counts.regrouped(target::get))
    }

    @Test
    fun aJoinedListOfCategoriesIsReadBack() {
        assertEquals(setOf(12, 7), PoiPlaceCounts.categoryIds("12,7,12"))
        assertEquals(emptySet<Int>(), PoiPlaceCounts.categoryIds(""))
    }
}
