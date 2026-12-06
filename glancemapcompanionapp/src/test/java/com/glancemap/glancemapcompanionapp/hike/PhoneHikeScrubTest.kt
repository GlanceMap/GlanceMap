package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeScrubTest {
    @Test
    fun theCursorStartsUnderTheFingerAndFollowsOnlyPartOfItsTravel() {
        assertEquals(200f, phoneHikeScrubX(anchorX = 200f, fingerX = 200f), 0f)
        assertEquals(240f, phoneHikeScrubX(anchorX = 200f, fingerX = 300f), 0.001f)
        assertEquals(160f, phoneHikeScrubX(anchorX = 200f, fingerX = 100f), 0.001f)
    }

    @Test
    fun aSmallFingerSlipMovesTheCursorLessThanBefore() {
        val slip = 30f
        val moved = phoneHikeScrubX(anchorX = 100f, fingerX = 100f + slip) - 100f
        assertTrue(PHONE_HIKE_SCRUB_RATIO < 1f)
        assertTrue(moved < slip)
        assertEquals(slip * PHONE_HIKE_SCRUB_RATIO, moved, 0.001f)
    }
}
