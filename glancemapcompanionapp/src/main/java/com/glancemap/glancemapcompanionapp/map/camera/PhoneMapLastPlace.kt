package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.phoneMapCameraStateSaver
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlin.math.abs

/** The map's camera, opening where the last session left it, north-up. */
@Composable
internal fun rememberPhoneMapCameraSlot(): MutableState<PhoneMapCameraState> {
    val context = LocalContext.current
    val store = remember(context) { PhoneMapLastPlaceStore(context) }
    val slot =
        rememberSaveable(stateSaver = phoneMapCameraStateSaver) {
            mutableStateOf(PhoneMapCameraState(store.load() ?: defaultPhoneMapCamera))
        }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { store.save(slot.value.camera) }
    return slot
}

/** Only a start without a last place needs somewhere else to go when no position comes. */
internal fun phoneMapStartupFallbackAt(camera: PhoneMapCameraSnapshot): PhoneMapStartupFallback =
    if (phoneMapHasPlace(camera)) {
        PhoneMapStartupFallback.CANCELLED
    } else {
        PhoneMapStartupFallback.WAITING
    }

/** False while the camera still shows the world it starts with, where nobody looked at the map. */
internal fun phoneMapHasPlace(camera: PhoneMapCameraSnapshot): Boolean {
    // A tall window needs more map than the world's height, which moves the world view up or down, never sideways.
    val showsWorld =
        camera.zoom < defaultPhoneMapCamera.zoom + 1.0 &&
            abs(camera.longitude - defaultPhoneMapCamera.longitude) < PHONE_MAP_WORLD_LONGITUDE_TOLERANCE
    return !showsWorld && !phoneMapIsNear(camera.center, defaultPhoneMapCamera.center)
}

/**
 * A map left far out, such as a whole region, opens like that too. When it then moves to the first position by
 * itself, it takes the usual start scale, so the streets and paths around the user are visible. After a start with
 * the world view that also holds for the first position the user asks for with the centre button.
 */
@Composable
internal fun PhoneMapFirstPositionZoomEffect(
    inputs: PhoneMapStartCenterInputs,
    uiState: MutableState<PhoneMapUiState>,
) {
    var handled by rememberSaveable { mutableStateOf(false) }
    val startedAtPlace = rememberSaveable { phoneMapHasPlace(inputs.center.camera()) }
    val location = inputs.location.location
    val detached = uiState.value.mapMode.isDetachedFromLocation
    LaunchedEffect(location != null, detached) {
        val followed = location?.takeUnless { detached }
        val movedFromPlace = detached && startedAtPlace
        if (handled || (followed == null && !movedFromPlace)) return@LaunchedEffect
        handled = true
        if (followed != null && inputs.center.camera().zoom < PHONE_MAP_FAR_ZOOM) {
            val position = PhoneMapCoordinate(followed.latitude, followed.longitude)
            uiState.value = uiState.value.requestStartScaleAt(position)
        }
    }
}

/** Keeps following, unlike a search result; a command without a zoom of its own takes the usual start scale. */
internal fun PhoneMapUiState.requestStartScaleAt(target: PhoneMapCoordinate): PhoneMapUiState =
    copy(
        cameraCommand = PhoneMapCameraCommand(id = nextCameraCommandId, target = target, instant = true),
        nextCameraCommandId = nextCameraCommandId + 1L,
    )

/** About a 1 km scale; the usual start scale is 250 m, near zoom 14. */
internal const val PHONE_MAP_FAR_ZOOM = 12.0

private const val PHONE_MAP_WORLD_LONGITUDE_TOLERANCE = 0.05
