package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.trailcore.recording.RecordingSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneRecordingIntervalSliderTest {
    @Test
    fun screenOnSliderRunsFromOneSecondToOffAndKeepsEverySavedValue() {
        val options = phoneRecordingScreenOnIntervalOptions

        assertEquals(1, options.first())
        assertEquals(RecordingSettings.RECORDING_SAMPLE_INTERVAL_DISABLED_SECONDS, options.last())
        options.forEach { seconds ->
            assertEquals(seconds, RecordingSettings.normalizeScreenOnGpsInterval(seconds, defaultSeconds = 999))
        }
    }

    @Test
    fun screenOffSliderStartsWithSameAsScreenOnAndKeepsEverySavedValue() {
        val options = phoneRecordingScreenOffIntervalOptions

        assertEquals(RecordingSettings.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS, options.first())
        assertEquals(phoneRecordingScreenOnIntervalOptions, options.drop(1))
        options.forEach { seconds ->
            assertEquals(
                seconds,
                RecordingSettings.normalizeRecordingScreenOffGpsInterval(seconds, defaultSeconds = 999),
            )
        }
    }

    @Test
    fun sliderIndexFindsTheValueOrFallsBackToTheStart() {
        val options = phoneRecordingScreenOnIntervalOptions

        assertEquals(2, phoneRecordingIntervalIndex(options, 3))
        assertEquals(options.lastIndex, phoneRecordingIntervalIndex(options, -1))
        assertEquals(0, phoneRecordingIntervalIndex(options, 75))
    }
}
