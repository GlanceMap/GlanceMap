package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneRecordingPanelStatusTest {
    @Test
    fun headerChipCarriesRecordingAndPausedSoThePanelOnlyWordsTheRest() {
        assertNull(panelStatus(RecordingSessionPhase.RECORDING, PhoneRecordingMessage.RECORDING))
        assertNull(panelStatus(RecordingSessionPhase.PAUSED, PhoneRecordingMessage.PAUSED))
        assertEquals(
            R.string.phone_rec_status_auto_paused,
            panelStatus(RecordingSessionPhase.PAUSED, PhoneRecordingMessage.PAUSED, autoPaused = true),
        )
        assertEquals(
            R.string.phone_rec_status_idle,
            panelStatus(RecordingSessionPhase.IDLE, PhoneRecordingMessage.IDLE),
        )
        assertEquals(
            R.string.phone_rec_status_location_unavailable,
            panelStatus(RecordingSessionPhase.RECORDING, PhoneRecordingMessage.LOCATION_UNAVAILABLE),
        )
        assertEquals(
            R.string.phone_rec_status_draft_unreadable,
            panelStatus(RecordingSessionPhase.IDLE, PhoneRecordingMessage.DRAFT_UNREADABLE),
        )
        assertEquals(
            R.string.phone_rec_status_saving,
            panelStatus(RecordingSessionPhase.SAVING, PhoneRecordingMessage.SAVING),
        )
    }

    @Test
    fun mapChipNamesTheRecordingState() {
        assertEquals(
            R.string.phone_rec_status_recording,
            phoneRecordingChipStatus(session(RecordingSessionPhase.RECORDING)),
        )
        assertEquals(R.string.phone_rec_status_paused, phoneRecordingChipStatus(session(RecordingSessionPhase.PAUSED)))
        assertEquals(
            R.string.phone_rec_status_auto_paused,
            phoneRecordingChipStatus(session(RecordingSessionPhase.PAUSED, autoPaused = true)),
        )
    }

    @Test
    fun mapChipRisesAboveTheFullScreenExitButtonAndTheComparisonSlider() {
        // dp on a 360 dp map: 140 beside the centre button, 52 less with the exit button.
        assertEquals(0, chipLift(chipWidth = 121, room = 140))
        assertEquals(56, chipLift(chipWidth = 121, room = 88))
        assertEquals(56, chipLift(chipWidth = 101, room = 88))
        assertEquals(128, chipLift(chipWidth = 121, room = 88, blendBarHeight = 64))
        // With the weather time bar above the slider, the chip clears both.
        assertEquals(236, chipLift(chipWidth = 121, room = 88, blendBarHeight = 64, weatherBarHeight = 100))
        assertEquals(164, chipLift(chipWidth = 121, room = 88, weatherBarHeight = 100))
        // The slider alone does not move a chip that fits.
        assertEquals(0, chipLift(chipWidth = 121, room = 140, blendBarHeight = 64))
    }

    private fun chipLift(
        chipWidth: Int,
        room: Int,
        blendBarHeight: Int = 0,
        weatherBarHeight: Int = 0,
    ) = phoneRecordingChipLift(
        chipWidth,
        room,
        buttonRowHeight = 48,
        barHeights = listOf(blendBarHeight, weatherBarHeight),
        gap = 8,
    )

    @Test
    fun mapChipTimeIsShortUntilAnHourHasPassed() {
        assertEquals("0:00", formatCompactRecordingDuration(-5_000))
        assertEquals("0:48", formatCompactRecordingDuration(48_900))
        assertEquals("12:05", formatCompactRecordingDuration(725_000))
        assertEquals("1:23:45", formatCompactRecordingDuration(5_025_000))
    }

    private fun session(
        phase: RecordingSessionPhase,
        autoPaused: Boolean = false,
    ) = RecordingSessionLifecycleState(phase = phase, autoPaused = autoPaused)

    private fun panelStatus(
        phase: RecordingSessionPhase,
        message: PhoneRecordingMessage,
        autoPaused: Boolean = false,
    ): Int? = phoneRecordingPanelStatus(PhoneRecordingUiState(session = session(phase, autoPaused), message = message))
}
