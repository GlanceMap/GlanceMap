package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHoldRepeatTest {
    /** The hold times at which a repeat fires, and the steps each moves, for the first [untilMillis]. */
    private fun repeats(untilMillis: Long): List<Pair<Long, Int>> {
        val fired = mutableListOf<Pair<Long, Int>>()
        var held = 0L
        while (true) {
            val tick = phoneHoldRepeatTick(held)
            if (held + tick.delayMillis > untilMillis) return fired
            held += tick.delayMillis
            fired += held to tick.steps
        }
    }

    @Test
    fun `a short press does not repeat`() {
        assertTrue(repeats(399).isEmpty())
    }

    @Test
    fun `first repeat after 400 ms, then every 100 ms`() {
        assertEquals(listOf(400L to 1, 500L to 1, 600L to 1), repeats(650))
    }

    @Test
    fun `repeats speed up after 2 s and take bigger steps after 4 s`() {
        val fired = repeats(4_200)
        // 400 to 2000 ms every 100 ms: 17 repeats.
        assertEquals(17, fired.count { it.first <= 2_000 })
        assertEquals(listOf(2_050L, 2_100L), fired.filter { it.first in 2_001..2_100 }.map { it.first })
        assertEquals(listOf(1), fired.filter { it.first < 4_000 }.map { it.second }.distinct())
        assertEquals(listOf(4_050L to 5, 4_100L to 5, 4_150L to 5, 4_200L to 5), fired.filter { it.first > 4_000 })
    }

    @Test
    fun `many steps at once stay inside the range`() {
        val spec = PhoneNumberSpec("kg", 0.5f, 30f..200f, 1)
        assertEquals(200f, phoneNumberStepped(199f, spec, 5), 0f)
        assertEquals(30f, phoneNumberStepped(31f, spec, -5), 0f)
        assertEquals(72.5f, phoneNumberStepped(70f, spec, 5), 0f)
    }
}
