package com.glancemap.glancemapwearos.presentation.features.navigate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.glancemap.glancemapwearos.data.repository.CompassHintPreferences
import com.glancemap.glancemapwearos.domain.sensors.CompassViewModel
import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState
import com.glancemap.glancemapwearos.presentation.features.settings.CompassCalibrationDialog
import com.glancemap.glancemapwearos.presentation.features.settings.SettingsViewModel
import kotlin.math.abs

/** At most once a day, however often the app is opened. [preferences] are null until they have been read. */
internal fun shouldShowCompassCalibrationHint(
    state: MagneticCalibrationState,
    preferences: CompassHintPreferences?,
    nowMs: Long,
    canShow: Boolean,
): Boolean {
    if (!canShow || state != MagneticCalibrationState.UNCALIBRATED || preferences?.enabled != true) return false
    // A corrected clock may leave the last hint in the future; that must not silence it for longer than a day.
    return preferences.lastShownAtMs?.let { abs(nowMs - it) >= HINT_INTERVAL_MS } ?: true
}

@Composable
@Suppress("FunctionNaming")
internal fun NavigateCompassCalibrationHint(
    compassViewModel: CompassViewModel,
    settingsViewModel: SettingsViewModel,
    visibility: MutableState<Boolean>,
    canShow: Boolean,
    isScreenActive: Boolean,
) {
    var visible by visibility
    val state by compassViewModel.magneticCalibration.collectAsState()
    val preferences by settingsViewModel.compassHint.preferences.collectAsState(initial = null)
    LaunchedEffect(state, preferences, canShow, visible) {
        val nowMs = System.currentTimeMillis()
        if (!visible && shouldShowCompassCalibrationHint(state, preferences, nowMs, canShow)) {
            settingsViewModel.onCompassCalibrationHintShown(nowMs)
            visible = true
        }
    }
    LaunchedEffect(isScreenActive) {
        if (!isScreenActive) visible = false
    }
    if (!visible) return
    CompassCalibrationDialog(
        calibration = compassViewModel.magneticCalibration,
        isHint = true,
        onClose = { visible = false },
        onNeverShowAgain = {
            settingsViewModel.setCompassCalibrationHintEnabled(false)
            visible = false
        },
    )
}

private const val HINT_INTERVAL_MS = 24 * 60 * 60_000L
