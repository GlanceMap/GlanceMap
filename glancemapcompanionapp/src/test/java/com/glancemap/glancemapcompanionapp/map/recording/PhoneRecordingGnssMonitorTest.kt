package com.glancemap.glancemapcompanionapp.map.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingGnssMonitorTest {
    @Test
    fun continuousStatusIsLoggedAtMostEveryFiveSeconds() {
        val throttle = PhoneGnssStatusLogThrottle()

        val logged = (0L..10_000L step 1_000L).filter { throttle.onStatus(it).log }

        assertEquals(listOf(0L, 5_000L, 10_000L), logged)
    }

    @Test
    fun firstStatusAfterSilenceIsAlwaysLoggedWithItsLength() {
        val throttle = PhoneGnssStatusLogThrottle()
        throttle.onStatus(0L)
        throttle.onStatus(1_500L)

        // 2026-11-20 watch at 20 s: status bursts every ~40 s, ~37 s silent in between.
        val resumed = throttle.onStatus(38_500L)
        val next = throttle.onStatus(40_000L)

        assertTrue(resumed.log)
        assertEquals(37_000L, resumed.silenceMs)
        assertFalse(next.log)
        assertNull(next.silenceMs)
    }

    @Test
    fun resetStartsANewStreamWithoutReportingSilence() {
        val throttle = PhoneGnssStatusLogThrottle()
        throttle.onStatus(0L)
        throttle.reset()

        val decision = throttle.onStatus(60_000L)

        assertTrue(decision.log)
        assertNull(decision.silenceMs)
    }

    @Test
    fun statusLineReportsUnknownSignalAndSilenceAsNa() {
        assertEquals(
            "event=gnss_status visible=31 used=0 used_cn0_avg=na silence_before_ms=na",
            phoneGnssStatusLine(
                PhoneGnssStatusSummary(visible = 31, used = 0, usedCn0AvgDbHz = null),
                silenceMs = null,
            ),
        )
        assertEquals(
            "event=gnss_status visible=40 used=18 used_cn0_avg=27.5 silence_before_ms=36600",
            phoneGnssStatusLine(
                PhoneGnssStatusSummary(visible = 40, used = 18, usedCn0AvgDbHz = 27.46f),
                silenceMs = 36_600L,
            ),
        )
    }
}
