package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.delay

internal data class PhoneMapStartLocationInputs(
    val mapActive: Boolean,
    val location: PhoneMapLocation?,
    val hasAcceptedLocation: Boolean,
    val hasPermission: Boolean,
    /** Without permission: whether the question of the app's start is still open. */
    val positionExpected: Boolean = hasPermission,
)

internal data class PhoneMapStartCenterContext(
    val boundsReady: Boolean,
    val contextKey: String,
    val gpxCenter: PhoneMapCoordinate?,
    val hasGpx: Boolean,
    val camera: () -> PhoneMapCameraSnapshot,
)

internal data class PhoneMapStartCenterInputs(
    val location: PhoneMapStartLocationInputs,
    val center: PhoneMapStartCenterContext,
)

/**
 * Runs the startup fallback effects, then centering, then viewport memory, in the original order:
 * centering reads the fallback state the first group updates.
 */
@Composable
internal fun PhoneMapStartCenterEffects(
    inputs: PhoneMapStartCenterInputs,
    uiState: MutableState<PhoneMapUiState>,
    memoryState: MutableState<PhoneMapStartCenterMemory>,
    fallbackState: MutableState<PhoneMapStartupFallback>,
) {
    PhoneMapStartupFallbackEffects(inputs.location, uiState, fallbackState)
    PhoneMapRefusedLocationEffect(inputs, uiState, fallbackState)
    PhoneMapStartCenteringEffects(inputs, uiState, memoryState, fallbackState)
    PhoneMapStartViewportMemoryEffect(inputs, uiState, memoryState)
    PhoneMapFirstPositionZoomEffect(inputs, uiState)
}

@Composable
private fun PhoneMapStartupFallbackEffects(
    location: PhoneMapStartLocationInputs,
    uiState: MutableState<PhoneMapUiState>,
    fallbackState: MutableState<PhoneMapStartupFallback>,
) {
    val mapUiState by uiState
    var startupFallback by fallbackState
    LaunchedEffect(mapUiState.mapMode.isOffline) {
        if (mapUiState.mapMode.isOffline) startupFallback = PhoneMapStartupFallback.WAITING
    }
    LaunchedEffect(mapUiState.mapMode, location.location, location.hasAcceptedLocation) {
        val locationAvailable = location.location != null || location.hasAcceptedLocation
        val userDetached = mapUiState.mapMode.follow == PhoneMapFollowMode.FREE
        if (!mapUiState.mapMode.isOffline && (locationAvailable || userDetached)) {
            startupFallback = PhoneMapStartupFallback.CANCELLED
        }
    }
    LaunchedEffect(
        location.mapActive,
        mapUiState.mapMode.isOffline,
        mapUiState.mapMode.follow,
        location.location != null,
        location.hasAcceptedLocation,
        location.hasPermission,
        startupFallback,
    ) {
        val locationAvailable = location.location != null || location.hasAcceptedLocation
        val canTrack = location.mapActive && !mapUiState.mapMode.isOffline && location.hasPermission
        val waitingForFix = !locationAvailable && mapUiState.mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION
        if (canTrack && waitingForFix && startupFallback == PhoneMapStartupFallback.WAITING) {
            delay(15_000L)
            startupFallback = PhoneMapStartupFallback.READY
        }
    }
}

/** Without location there is no position to wait for, so a map that shows no place yet takes its fallback at once. */
@Composable
private fun PhoneMapRefusedLocationEffect(
    inputs: PhoneMapStartCenterInputs,
    uiState: MutableState<PhoneMapUiState>,
    fallbackState: MutableState<PhoneMapStartupFallback>,
) {
    val refused = inputs.location.mapActive && !inputs.location.positionExpected
    val following = !uiState.value.mapMode.isDetachedFromLocation
    LaunchedEffect(refused, following, fallbackState.value) {
        val waiting = refused && following && fallbackState.value == PhoneMapStartupFallback.WAITING
        if (waiting && !phoneMapHasPlace(inputs.center.camera())) fallbackState.value = PhoneMapStartupFallback.READY
    }
}

@Composable
private fun PhoneMapStartCenteringEffects(
    inputs: PhoneMapStartCenterInputs,
    uiState: MutableState<PhoneMapUiState>,
    memoryState: MutableState<PhoneMapStartCenterMemory>,
    fallbackState: MutableState<PhoneMapStartupFallback>,
) {
    var mapUiState by uiState
    var startCenterMemory by memoryState
    var startupFallback by fallbackState
    val startCenteringEnabled = mapUiState.mapMode.isOffline || startupFallback == PhoneMapStartupFallback.READY
    LaunchedEffect(
        startCenteringEnabled,
        inputs.center.boundsReady,
        inputs.center.contextKey,
        inputs.center.gpxCenter,
        inputs.location.mapActive,
    ) {
        if (!startCenteringEnabled) {
            startCenterMemory = startCenterMemory.reset()
            return@LaunchedEffect
        }
        val locationAvailable = inputs.location.location != null || inputs.location.hasAcceptedLocation
        val followWithoutFix = !locationAvailable && mapUiState.mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION
        val fallbackReady =
            inputs.location.mapActive &&
                inputs.center.gpxCenter != null &&
                startupFallback == PhoneMapStartupFallback.READY
        val canApplyOnlineFallback = followWithoutFix && fallbackReady
        if (!inputs.center.boundsReady || (!mapUiState.mapMode.isOffline && !canApplyOnlineFallback)) {
            return@LaunchedEffect
        }
        val (memory, action) =
            startCenterMemory.resolve(
                contextKey = inputs.center.contextKey,
                hasGpx = inputs.center.hasGpx,
                gpxCenter = inputs.center.gpxCenter,
            )
        startCenterMemory = memory
        if (action is PhoneMapStartCenterAction.Center) {
            mapUiState = mapUiState.startCentred(action, from = inputs.center.camera())
            if (!mapUiState.mapMode.isOffline) startupFallback = PhoneMapStartupFallback.CANCELLED
        }
    }
}

/** Keeps the zoom, except from the world view a start without any place shows. */
private fun PhoneMapUiState.startCentred(
    action: PhoneMapStartCenterAction.Center,
    from: PhoneMapCameraSnapshot,
): PhoneMapUiState =
    if (action.zoom != null || phoneMapHasPlace(from)) {
        requestStartCenter(action.target, action.zoom)
    } else {
        requestStartScaleAt(action.target)
    }

/** Remembers the offline viewport per start context so returning to it restores the view. */
@Composable
private fun PhoneMapStartViewportMemoryEffect(
    inputs: PhoneMapStartCenterInputs,
    uiState: MutableState<PhoneMapUiState>,
    memoryState: MutableState<PhoneMapStartCenterMemory>,
) {
    val mapUiState by uiState
    var startCenterMemory by memoryState
    // Only the offline view is remembered, so other modes do not follow every step of a map move here.
    val camera = if (mapUiState.mapMode.isOffline) inputs.center.camera() else null
    LaunchedEffect(
        mapUiState.mapMode.isOffline,
        inputs.center.contextKey,
        camera,
        mapUiState.cameraCommand,
    ) {
        if (camera != null && mapUiState.cameraCommand == null) {
            startCenterMemory =
                startCenterMemory.saveViewport(
                    contextKey = inputs.center.contextKey,
                    center = PhoneMapCoordinate(camera.latitude, camera.longitude),
                    zoom = camera.zoom,
                )
        }
    }
}
