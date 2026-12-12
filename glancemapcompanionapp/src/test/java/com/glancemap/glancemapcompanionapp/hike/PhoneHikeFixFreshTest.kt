package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeFixFreshTest {
    @Test
    fun `a fix stays fresh between two normal map fixes`() {
        // The map's default 10 s interval: 9 s old was "stale" under the old 6 s window and made the card blink.
        assertTrue(isPhoneHikeFixFresh(1_000L, 10_000L, 10_000L))
        assertTrue(isPhoneHikeFixFresh(1_000L, 31_000L, 10_000L))
        assertFalse(isPhoneHikeFixFresh(1_000L, 31_001L, 10_000L))
    }

    @Test
    fun `fast navigation fixes still get the map marker's ten second floor`() {
        assertTrue(isPhoneHikeFixFresh(1_000L, 11_000L, 1_000L))
        assertFalse(isPhoneHikeFixFresh(1_000L, 11_001L, 1_000L))
    }

    @Test
    fun `no fix, an unknown fix time or a fix from the future is not fresh`() {
        assertFalse(isPhoneHikeFixFresh(null, 5_000L, 10_000L))
        assertFalse(isPhoneHikeFixFresh(0L, 5_000L, 10_000L))
        assertFalse(isPhoneHikeFixFresh(6_000L, 5_000L, 10_000L))
    }
}
