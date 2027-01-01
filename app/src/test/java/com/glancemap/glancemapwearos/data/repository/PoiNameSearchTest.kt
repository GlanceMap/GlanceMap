package com.glancemap.glancemapwearos.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PoiNameSearchTest {
    @Test
    fun plainQueriesAreMatchedAsTyped() {
        assertEquals("%refuge du lac%", poiNameLikePattern("refuge du lac"))
    }

    @Test
    fun accentedLettersMatchEitherCase() {
        assertEquals("%_tang%", poiNameLikePattern("étang"))
        assertEquals(poiNameLikePattern("étang"), poiNameLikePattern("Étang").lowercase())
    }

    @Test
    fun theQueryHasOneArgumentPerPattern() {
        // The pattern on the whole data comes first, then those of the two name tags.
        assertEquals(POI_NAME_MATCH_ARGUMENTS - 1, POI_NAME_MATCH_SQL.count { it == '?' })
        assertTrue("'name='" in POI_NAME_MATCH_SQL && "'name:en='" in POI_NAME_MATCH_SQL)
    }
}
