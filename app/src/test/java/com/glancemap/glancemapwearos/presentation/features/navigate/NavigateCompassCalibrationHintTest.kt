package com.glancemap.glancemapwearos.presentation.features.navigate

import com.glancemap.glancemapwearos.data.repository.CompassHintPreferences
import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigateCompassCalibrationHintTest {
    private val nowMs = 1_800_000_000_000L
    private val hourMs = 60 * 60_000L

    @Test
    fun onlyAnUncalibratedSensorShowsTheHint() {
        assertTrue(show())
        assertFalse(show(state = MagneticCalibrationState.UNKNOWN))
        assertFalse(show(state = MagneticCalibrationState.CALIBRATED))
    }

    @Test
    fun theHintShowsAtMostOnceADay() {
        assertFalse(show(lastShownAtMs = nowMs))
        assertFalse(show(lastShownAtMs = nowMs - 23 * hourMs))
        assertTrue(show(lastShownAtMs = nowMs - 24 * hourMs))
    }

    @Test
    fun aClockThatWasFarAheadDoesNotSilenceTheHint() {
        assertFalse(show(lastShownAtMs = nowMs + hourMs))
        assertTrue(show(lastShownAtMs = nowMs + 400 * 24 * hourMs))
    }

    @Test
    fun turnedOffBusyOrNotYetReadSettingsShowNothing() {
        assertFalse(show(enabled = false))
        assertFalse(show(canShow = false))
        assertFalse(
            shouldShowCompassCalibrationHint(MagneticCalibrationState.UNCALIBRATED, null, nowMs, canShow = true),
        )
    }

    private fun show(
        state: MagneticCalibrationState = MagneticCalibrationState.UNCALIBRATED,
        enabled: Boolean = true,
        lastShownAtMs: Long? = null,
        canShow: Boolean = true,
    ) = shouldShowCompassCalibrationHint(state, CompassHintPreferences(enabled, lastShownAtMs), nowMs, canShow)
}
