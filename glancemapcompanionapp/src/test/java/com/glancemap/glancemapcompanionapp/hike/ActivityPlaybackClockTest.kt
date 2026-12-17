package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityPlaybackClockTest {
    private var now = 0L
    private val clock = ActivityPlaybackClock { now }

    private fun pass(seconds: Double) {
        now += (seconds * 1e9).toLong()
    }

    private fun progress() = clock.progressAt(now)

    @Test
    fun `the chosen length is the time the whole route takes`() {
        ACTIVITY_PLAYBACK_LENGTHS_SECONDS.forEach { seconds ->
            clock.setLength(seconds)
            clock.seek(0.0)
            clock.play()
            clock.start()
            pass(seconds / 2.0)
            assertEquals(0.5, progress(), 1e-6)
            pass(seconds.toDouble())
            clock.tick()
            assertEquals(1.0, clock.shownProgress, 0.0)
            assertFalse(clock.isPlaying)
        }
    }

    @Test
    fun `changing the length keeps the place and changes only the speed`() {
        clock.setLength(30)
        clock.play()
        clock.start()
        pass(15.0)
        clock.setLength(120)
        assertEquals(0.5, progress(), 1e-6)
        pass(30.0)
        assertEquals(0.75, progress(), 1e-6)
    }

    @Test
    fun `time held in the background or while loading is not flown`() {
        clock.setLength(60)
        clock.play()
        pass(20.0)
        assertEquals(0.0, progress(), 0.0)
        clock.start()
        pass(15.0)
        clock.hold()
        pass(100.0)
        assertEquals(0.25, progress(), 1e-6)
        assertTrue(clock.isPlaying)
        clock.start()
        pass(15.0)
        assertEquals(0.5, progress(), 1e-6)
    }

    @Test
    fun `playing again after the end starts over, and a seek keeps playing`() {
        clock.seek(1.0)
        clock.play()
        assertEquals(0.0, progress(), 0.0)
        clock.start()
        clock.seek(0.4)
        assertTrue(clock.isRunning)
        pass(6.0)
        assertEquals(0.5, progress(), 1e-6)
    }

    @Test
    fun `passing time alone does not change the state maps watch`() {
        clock.play()
        clock.start()
        val state = clock.state
        pass(5.0)
        clock.tick()
        assertTrue(state === clock.state)
    }
}
