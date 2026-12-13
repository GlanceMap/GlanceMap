package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeStartJogTest {
    private val fourHours = 4 * 3_600.0

    @Test
    fun holdingStartsAtAQuarterHourAndSpeedsUpToAnHour() {
        val minutes = (0 until 10).map { (phoneHikeStartJogStepSeconds(it) / 60).toInt() }
        assertEquals(listOf(15, 15, 15, 15, 30, 30, 30, 30, 60, 60), minutes)
    }

    @Test
    fun theJogAddsToTheDragAndTicksEachHour() {
        val jog = PhoneHikeStartJog(MAX_SHIFT_SECONDS)
        jog.hold(1)
        val hours = (0 until 4).map { jog.tick(fourHours) }
        assertEquals(3_600.0, jog.offsetSeconds, 0.0)
        assertEquals(listOf(false, false, false, true), hours)
    }

    @Test
    fun slidingBackStopsTheJogAndKeepsWhatItAdded() {
        val jog = PhoneHikeStartJog(MAX_SHIFT_SECONDS)
        jog.hold(-1)
        jog.tick(-fourHours)
        jog.release()
        assertFalse(jog.running)
        assertFalse(jog.tick(-fourHours))
        assertEquals(-900.0, jog.offsetSeconds, 0.0)
        jog.hold(-1)
        assertTrue(jog.running)
        jog.tick(-fourHours)
        assertEquals(-1_800.0, jog.offsetSeconds, 0.0)
    }

    @Test
    fun theJogStopsAtTheStartLimit() {
        val jog = PhoneHikeStartJog(MAX_SHIFT_SECONDS)
        jog.hold(1)
        repeat(100) { jog.tick(fourHours) }
        assertEquals(MAX_SHIFT_SECONDS - fourHours, jog.offsetSeconds, 0.0)
        jog.reset()
        assertEquals(0.0, jog.offsetSeconds, 0.0)
    }
}
