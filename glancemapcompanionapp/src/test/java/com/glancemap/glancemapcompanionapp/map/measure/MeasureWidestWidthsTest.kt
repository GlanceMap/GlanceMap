package com.glancemap.glancemapcompanionapp.map.measure

import org.junit.Assert.assertEquals
import org.junit.Test

class MeasureWidestWidthsTest {
    @Test
    fun aWidthGrowsWithItsValueAndNeverShrinks() {
        val widths = MeasureWidestWidths()

        assertEquals(listOf(40, 50, 30, 20), widths.widen(listOf(40, 50, 30, 20)))
        assertEquals(listOf(40, 60, 30, 20), widths.widen(listOf(10, 60, 10, 10)))
        assertEquals(listOf(40, 60, 30, 25), widths.widen(listOf(39, 59, 29, 25)))
    }
}
