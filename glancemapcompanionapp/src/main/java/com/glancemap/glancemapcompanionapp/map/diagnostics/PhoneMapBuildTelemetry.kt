package com.glancemap.glancemapcompanionapp.map.diagnostics

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.diagnostics.PHONE_FRAMES_TAG
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneFrameBuild
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.diagnostics.notePhoneFrameBuild
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/** The debug capture as the map screen reads it; a running capture counts each time the caller is composed. */
@Composable
internal fun rememberPhoneMapScreenCapture(): State<PhoneDebugCaptureState> {
    PhoneMapBuildCount(PhoneFrameBuild.SCREEN)
    return PhoneDebugCapture.state.collectAsStateWithLifecycle()
}

/**
 * Counts each time the online map's part is composed, and names once per capture, and on a change, the map options
 * that work on every step of a map move.
 */
@Composable
@NonRestartableComposable
internal fun PhoneMapOnlineBuildTelemetry(settings: PhoneMapSettings) {
    PhoneMapBuildCount(PhoneFrameBuild.MAP)
    val capture = PhoneDebugCapture.state.collectAsStateWithLifecycle()
    val captureId by remember { derivedStateOf { capture.value.run { sessionId.takeIf { active } } } }
    val options = phoneMapMoveOptions(settings)
    LaunchedEffect(captureId, options) {
        if (PhonePerformanceTelemetry.isCollecting()) {
            PhoneDebugCapture.log(PHONE_FRAMES_TAG, "event=map_options $options")
        }
    }
}

internal fun phoneMapMoveOptions(settings: PhoneMapSettings): String =
    "live_elevation=${settings.liveElevationEnabled} live_distance=${settings.liveDistanceEnabled} " +
        "live_route=${settings.liveRoutingEnabled} north_locked=${settings.northLocked}"

/** Not restartable, so it runs with its caller and never alone. */
@Composable
@NonRestartableComposable
private fun PhoneMapBuildCount(build: PhoneFrameBuild) {
    SideEffect { notePhoneFrameBuild(build) }
}
