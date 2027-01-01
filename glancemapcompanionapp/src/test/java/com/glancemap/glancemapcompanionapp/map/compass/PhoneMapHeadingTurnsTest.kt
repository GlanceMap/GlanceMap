package com.glancemap.glancemapcompanionapp.map.compass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapHeadingTurnsTest {
    private val turns = PhoneMapHeadingTurns()

    @Test
    fun aStillPhoneDoesNotTurnTheMarker() {
        assertEquals(90f, turns.next(90f))
        assertNull(turns.next(90.25f))
        assertNull(turns.next(89.75f))
        assertNull(turns.next(90.5f))
        assertEquals(90.75f, turns.next(90.75f))
    }

    @Test
    fun aSlowDriftStillShows() {
        val drawn = (0..16).mapNotNull { step -> turns.next(10f + step * 0.25f) }
        assertEquals(listOf(10f, 10.75f, 11.5f, 12.25f, 13f, 13.75f), drawn)
    }

    @Test
    fun aSmallTurnAcrossNorthIsStillSmall() {
        assertEquals(359.75f, turns.next(359.75f))
        assertNull(turns.next(0f))
        assertEquals(0.5f, turns.next(0.5f))
    }

    @Test
    fun aHeadingThatComesBackIsAlwaysDrawn() {
        assertEquals(45f, turns.next(45f))
        assertNull(turns.next(null))
        assertEquals(45f, turns.next(45f))
        turns.reset()
        assertEquals(45.25f, turns.next(45.25f))
    }
}
