package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Test

class TripStepperTest {
    @Test
    fun `held steps stay inside the range`() {
        assertEquals(4, tripStepped(3, 1, 1..20))
        assertEquals(20, tripStepped(18, 5, 1..20))
        assertEquals(1, tripStepped(3, -5, 1..20))
    }
}
