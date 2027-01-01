package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneFrameBuild
import com.glancemap.glancemapcompanionapp.diagnostics.notePhoneFrameBuild
import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineUserPan
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineUserRotation
import com.glancemap.glancemapcompanionapp.map.camera.ObserveOnlineUserScale
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

internal data class PhoneMapOnlineGestureActions(
    val shouldSuppressPan: () -> Boolean,
    val onGestureActiveChanged: (PhoneOnlineGestureType, Boolean) -> Unit,
    val onUserPan: (Float) -> Unit,
    val onUserRotation: (Float) -> Unit,
)

internal fun phoneMapOnlineGestureActions(
    ui: MutableState<PhoneMapUiState>,
    gesture: MutableState<PhoneOnlineGestureState>,
    playback: ActivityPlaybackController? = null,
): PhoneMapOnlineGestureActions =
    PhoneMapOnlineGestureActions(
        shouldSuppressPan = { gesture.value.shouldSuppressPan(ui.value.mapMode.follow) },
        onGestureActiveChanged = { type, active -> gesture.value = gesture.value.withActive(type, active) },
        onUserPan = { bearing ->
            // A pinch also moves the map, but only a drag means looking at something else.
            if (!gesture.value.isScaleOrRotateActive) playback?.stopFollowing()
            ui.value = ui.value.copy(mapMode = ui.value.mapMode.detachFromLocation(bearing))
        },
        onUserRotation = { bearing ->
            notePhoneFrameBuild(PhoneFrameBuild.TURN)
            ui.value = ui.value.copy(mapMode = ui.value.mapMode.withManualBearing(bearing))
        },
    )

@Composable
internal fun PhoneMapOnlineGestures(
    runtime: MapRuntime,
    enabled: Boolean,
    actions: PhoneMapOnlineGestureActions,
) {
    ObserveOnlineUserPan(
        runtime = runtime,
        enabled = enabled,
        shouldSuppressPan = actions.shouldSuppressPan,
        onGestureActiveChanged = { active -> actions.onGestureActiveChanged(PhoneOnlineGestureType.PAN, active) },
        onUserPan = actions.onUserPan,
    )
    ObserveOnlineUserRotation(
        runtime = runtime,
        enabled = enabled,
        onGestureActiveChanged = { active -> actions.onGestureActiveChanged(PhoneOnlineGestureType.ROTATE, active) },
        onUserRotation = actions.onUserRotation,
    )
    ObserveOnlineUserScale(
        runtime = runtime,
        enabled = enabled,
        onGestureActiveChanged = { active -> actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, active) },
    )
}
