package com.glancemap.glancemapwearos.presentation.features.navigate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import com.glancemap.glancemapwearos.data.repository.CompassHintPreferences
import com.glancemap.glancemapwearos.domain.sensors.CompassViewModel
import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState
import com.glancemap.glancemapwearos.presentation.features.settings.CompassCalibrationDialog
import com.glancemap.glancemapwearos.presentation.features.settings.SettingsViewModel
import kotlinx.coroutines.delay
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
    // Each pop-up of the app or of Android is a window of its own, which takes the focus from the map's window.
    val mapOnTop = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(state, preferences, canShow, mapOnTop, visible) {
        val mapFree = canShow && mapOnTop
        if (visible || !shouldShowCompassCalibrationHint(state, preferences, System.currentTimeMillis(), mapFree)) {
            return@LaunchedEffect
        }
        // Between two pop-ups, such as the steps of a first start, the map is on top for a moment only.
        delay(MAP_ON_TOP_HOLD_MS)
        settingsViewModel.onCompassCalibrationHintShown(System.currentTimeMillis())
        visible = true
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
private const val MAP_ON_TOP_HOLD_MS = 2_000L
