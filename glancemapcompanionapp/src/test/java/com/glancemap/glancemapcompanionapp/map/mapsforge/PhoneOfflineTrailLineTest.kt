package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOfflineTrailLineTest {
    @Test
    fun onlyLinesUnderAnEarlierOneNeedANewOrder() {
        assertTrue(emptyList<Int>().isInOrder())
        assertTrue(listOf(2, 3, 7).isInOrder())
        // As new lines are added: each one under those before it.
        assertFalse(listOf(4, 3, 2).isInOrder())
        assertFalse(listOf(2, 5, 4).isInOrder())
    }
}
