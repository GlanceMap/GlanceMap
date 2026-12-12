package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.trailcore.recording.RecordingSessionLifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneRecordingPauseSourceTest {
    @Test
    fun eachPauseControlIsNamedInTheDiagnostics() {
        PhoneRecordingPauseSource.entries.forEach { source ->
            assertEquals(source, PhoneRecordingPauseSource.of(source.value))
        }
        assertEquals("stop_prompt", PhoneRecordingPauseSource.STOP_PROMPT.value)
    }

    @Test
    fun aPauseWithoutAKnownSourceIsLoggedAsUnknown() {
        assertEquals(PhoneRecordingPauseSource.UNKNOWN, PhoneRecordingPauseSource.of(null))
        assertEquals(PhoneRecordingPauseSource.UNKNOWN, PhoneRecordingPauseSource.of("watch"))
    }

    /**
     * The 2026-12-06 SM-G892A pause 15 s into a hike stopped GPS with `inactive_or_permission`. The phone keeps GPS
     * through any auto-pause, and through a manual pause while auto-pause is on, so a pause that stops GPS was a
     * manual one with auto-pause off, as on the watch.
     */
    @Test
    fun gpsStopsOnlyForAManualPauseWithAutoPauseOff() {
        val autoPaused = RecordingSessionLifecycle().apply { start(0L) }.pause(60_000L, automatic = true)
        val manuallyPaused = RecordingSessionLifecycle().apply { start(0L) }.pause(15_000L)

        assertTrue(autoPaused.isPausedForAutoResumeMonitoring(autoPauseEnabled = true))
        assertTrue(manuallyPaused.isPausedForAutoResumeMonitoring(autoPauseEnabled = true))
        assertFalse(manuallyPaused.isPausedForAutoResumeMonitoring(autoPauseEnabled = false))
    }
}
