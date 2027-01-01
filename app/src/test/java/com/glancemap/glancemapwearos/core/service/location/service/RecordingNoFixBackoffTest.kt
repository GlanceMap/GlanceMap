package com.glancemap.glancemapwearos.core.service.location.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordingNoFixBackoffTest {
    @Test
    fun screenOffWatchGpsRecordingBacksOffAfterFiveMinutesWithoutFix() {
        // OnePlus OPWWE251 REC indoors at 1 s (2026-12-02): about 92 minutes without a fix.
        assertFalse(isRecordingNoFixBackoffActive(input(noFixMs = 299_999L)))
        assertTrue(isRecordingNoFixBackoffActive(input(noFixMs = 300_000L)))
    }

    @Test
    fun lookingAtTheWatchSearchesAtTheNormalRate() {
        assertFalse(isRecordingNoFixBackoffActive(input(screenInteractive = true)))
    }

    @Test
    fun phoneLocationGuidanceAndDisabledSettingNeverBackOff() {
        assertFalse(isRecordingNoFixBackoffActive(input(watchGpsSource = false)))
        assertFalse(isRecordingNoFixBackoffActive(input(recordingWithoutGuidance = false)))
        assertFalse(isRecordingNoFixBackoffActive(input(enabled = false)))
    }

    @Test
    fun unknownClockNeverBacksOff() {
        assertFalse(
            isRecordingNoFixBackoffActive(
                input().copy(noFixSinceElapsedMs = 0L, nowElapsedMs = 10 * 60_000L),
            ),
        )
    }

    @Test
    fun backOffOnlyEverSlowsTheRequest() {
        assertEquals(30_000L, recordingIntervalWithNoFixBackoffMs(intervalMs = 1_000L, backoffActive = true))
        assertEquals(60_000L, recordingIntervalWithNoFixBackoffMs(intervalMs = 60_000L, backoffActive = true))
        assertEquals(1_000L, recordingIntervalWithNoFixBackoffMs(intervalMs = 1_000L, backoffActive = false))
    }

    private fun input(
        noFixMs: Long = 6 * 60_000L,
        enabled: Boolean = true,
        recordingWithoutGuidance: Boolean = true,
        screenInteractive: Boolean = false,
        watchGpsSource: Boolean = true,
    ) = RecordingNoFixBackoffInput(
        enabled = enabled,
        recordingWithoutGuidance = recordingWithoutGuidance,
        screenInteractive = screenInteractive,
        watchGpsSource = watchGpsSource,
        nowElapsedMs = START_MS + noFixMs,
        noFixSinceElapsedMs = START_MS,
    )

    private companion object {
        const val START_MS = 1_000_000L
    }
}
