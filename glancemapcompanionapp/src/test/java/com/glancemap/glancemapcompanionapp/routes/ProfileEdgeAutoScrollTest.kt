package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileEdgeAutoScrollTest {
    @Test
    fun theMiddleOfTheProfileDoesNotPush() {
        assertEquals(0f, profileEdgeScrollSpeed(0.5f), 0f)
        assertEquals(0f, profileEdgeScrollSpeed(0.12f), 0f)
        assertEquals(0f, profileEdgeScrollSpeed(0.88f), 0f)
    }

    @Test
    fun theEdgesPushHarderTheCloserTheFinger() {
        assertEquals(-1f, profileEdgeScrollSpeed(0f), 0.001f)
        assertEquals(-0.5f, profileEdgeScrollSpeed(0.06f), 0.001f)
        assertEquals(0.5f, profileEdgeScrollSpeed(0.94f), 0.001f)
        assertEquals(1f, profileEdgeScrollSpeed(1f), 0.001f)
        assertEquals(1f, profileEdgeScrollSpeed(1.3f), 0.001f)
    }

    @Test
    fun stepsScrollOnlyWhilePushing() {
        val scrolled = mutableListOf<Double>()
        val scroll = ProfileEdgeAutoScroll().also { it.onScroll = { windows -> scrolled += windows } }

        scroll.step(1.0)
        assertTrue(scrolled.isEmpty())

        scroll.track(1f)
        scroll.step(0.5)
        assertEquals(1, scrolled.size)
        assertTrue(scrolled.single() > 0.0)

        scroll.stop()
        scroll.step(1.0)
        assertEquals(1, scrolled.size)
    }
}
