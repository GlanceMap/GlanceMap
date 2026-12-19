package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapCreditsShiftTest {
    @Test
    fun noCreditsOrOneLineMovesNothing() {
        assertEquals(0.dp, phoneMapCreditsShift(0.dp))
        // One 9 sp line with its 11 sp line height.
        assertEquals(0.dp, phoneMapCreditsShift(11.dp))
    }

    @Test
    fun wrappedCreditsMoveTheTopControlsBelowThem() {
        // Three lines: a base map, sea marks and heat hotspots on a 360 dp wide phone.
        assertEquals(21.dp, phoneMapCreditsShift(33.dp))
    }
}
