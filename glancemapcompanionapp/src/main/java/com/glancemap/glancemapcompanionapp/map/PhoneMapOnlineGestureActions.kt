package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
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
    onUserMapPan: () -> Unit,
): PhoneMapOnlineGestureActions =
    PhoneMapOnlineGestureActions(
        shouldSuppressPan = { gesture.value.shouldSuppressPan(ui.value.mapMode.follow) },
        onGestureActiveChanged = { type, active -> gesture.value = gesture.value.withActive(type, active) },
        onUserPan = { bearing ->
            onUserMapPan()
            ui.value = ui.value.copy(mapMode = ui.value.mapMode.detachFromLocation(bearing))
        },
        onUserRotation = { bearing ->
            ui.value = ui.value.copy(mapMode = ui.value.mapMode.withManualBearing(bearing))
        },
    )

@Composable
internal fun phoneMapOnlineGestures(
    runtime: MapRuntime,
    enabled: Boolean,
    actions: PhoneMapOnlineGestureActions,
) {
    observeOnlineUserPan(
        runtime = runtime,
        enabled = enabled,
        shouldSuppressPan = actions.shouldSuppressPan,
        onGestureActiveChanged = { active -> actions.onGestureActiveChanged(PhoneOnlineGestureType.PAN, active) },
        onUserPan = actions.onUserPan,
    )
    observeOnlineUserRotation(
        runtime = runtime,
        enabled = enabled,
        onGestureActiveChanged = { active -> actions.onGestureActiveChanged(PhoneOnlineGestureType.ROTATE, active) },
        onUserRotation = actions.onUserRotation,
    )
    observeOnlineUserScale(
        runtime = runtime,
        enabled = enabled,
        onGestureActiveChanged = { active -> actions.onGestureActiveChanged(PhoneOnlineGestureType.SCALE, active) },
    )
}
