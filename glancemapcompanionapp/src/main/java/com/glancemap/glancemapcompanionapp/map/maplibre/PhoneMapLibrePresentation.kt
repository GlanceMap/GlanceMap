package com.glancemap.glancemapcompanionapp.map.maplibre

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.PHONE_MAP_LIBRE_DIAGNOSTICS_TAG
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraRenderer
import com.glancemap.glancemapcompanionapp.map.camera.applyPhoneMapTilt
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneMapCompassPresentation
import com.glancemap.glancemapcompanionapp.map.compass.phoneMapBearingNeedsSync
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapLibreOrientationTelemetry
import com.glancemap.glancemapcompanionapp.map.gestures.applyPhoneMapGestureSettings
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.overlays.withPhoneLocationMarker
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.toAndroidLocation
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.CameraMode
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style

@Composable
@SuppressLint("MissingPermission") // The component is only toggled after the location source reports permission.
@Suppress(
    "LongMethod",
    "LongParameterList",
    "CyclomaticComplexMethod",
) // Explicit branches preserve the MapLibre location and camera lifecycle ownership.
internal fun synchronizeOnlineMapPresentation(
    runtime: MapRuntime,
    locationState: MapLocationState,
    mapMode: PhoneMapMode,
    mapSettings: PhoneMapSettings,
    tiltDegrees: Double,
    userGestureActive: Boolean,
    compassSource: PhoneCompassSensorSource,
    compassPresentation: PhoneMapCompassPresentation,
    locationMarkerFresh: Boolean,
    compassConeTrustworthy: Boolean,
    showLocationMarker: Boolean = true,
    terrainOpacity: Float = 1f,
    ownsLocationFollow: Boolean = true,
    rendererRole: PhoneMapCameraRenderer = PhoneMapCameraRenderer.BASE,
    onCameraInput: () -> Unit,
) {
    val context = LocalContext.current
    val currentRuntime by rememberUpdatedState(runtime)
    val currentLocationState by rememberUpdatedState(locationState)
    val currentMapMode by rememberUpdatedState(mapMode)
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    val currentUserGestureActive by rememberUpdatedState(userGestureActive)
    var lastCameraSyncSkip by remember { mutableStateOf<PhoneOnlineCameraSyncSkipKey?>(null) }
    LaunchedEffect(runtime.map, tiltDegrees) {
        runtime.map?.applyPhoneMapTilt(tiltDegrees)
    }
    SynchronizeOnlineHillshade(runtime, mapSettings.hillShadingEnabled, terrainOpacity)
    SynchronizePhoneSlopeOverlay(runtime, mapSettings.reliefOverlayEnabled)
    LaunchedEffect(runtime.map, runtime.generation.renderer, mapMode, mapSettings.markerAnchor) {
        runtime.map?.let { activeMap ->
            activeMap.applyPhoneMapMarkerAnchor(mapSettings.markerAnchor)
            activeMap.phoneMapFollowsLocation = mapMode.follow == PhoneMapFollowMode.FOLLOW_LOCATION
            activeMap.applyPhoneMapGestureSettings(mapMode)
            if (
                mapMode.holdsBearing &&
                phoneMapBearingNeedsSync(
                    activeMap.cameraPosition.bearing.toFloat(),
                    compassPresentation.mapBearingDegrees,
                )
            ) {
                activeMap.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition
                            .Builder(activeMap.cameraPositionWithNewestPadding())
                            .bearing(compassPresentation.mapBearingDegrees.toDouble())
                            .build(),
                    ),
                )
            }
        }
    }
    PhoneMapLibreOrientationTelemetry(runtime.mapView, runtime.map) { markerReader ->
        with(markerReader) {
            runtime.map?.orientationDiagnosticSample(
                renderer =
                    "maplibre_${rendererRole.name.lowercase()}_${runtime.generation.renderer}" +
                        "_style${runtime.generation.styleRevision}",
                mapMode = mapMode,
                requestedMapDegrees = compassPresentation.mapBearingDegrees,
                markerExpected = showLocationMarker && locationState.hasPermission,
                cameraControl =
                    when {
                        mapMode.isOffline -> "offline"
                        !ownsLocationFollow -> "passive"
                        !locationState.hasPermission -> "no_permission"
                        userGestureActive -> "user_gesture"
                        mapMode.follow == PhoneMapFollowMode.FREE -> "free"
                        else -> "follow"
                    },
            )
        }
    }

    LaunchedEffect(
        runtime.map,
        runtime.generation.styleReplayKey,
        locationState.hasPermission,
        showLocationMarker,
        compassPresentation.markerScreenRotationDegrees != null,
        locationMarkerFresh,
        compassConeTrustworthy,
        mapSettings.markerStyle,
        mapSettings.gpsAccuracyCircleEnabled,
    ) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { activeMap, _, style ->
            if (currentLocationState.hasPermission && showLocationMarker) {
                activeMap.enableLocationPuck(
                    style = style,
                    context = context,
                    compassSource = compassSource,
                    compassRenderable = compassPresentation.markerScreenRotationDegrees != null,
                    compassConeRenderable = compassConeTrustworthy,
                    locationFresh = locationMarkerFresh,
                    mapSettings = mapSettings,
                )
            } else if (activeMap.locationComponent.isLocationComponentActivated) {
                activeMap.disableLocationPuck()
            }
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.LOCATION)
        }
    }

    LaunchedEffect(
        runtime.map,
        runtime.generation.styleReplayKey,
        locationState.hasPermission,
        locationState.location,
        mapSettings.markerAnchor,
        showLocationMarker,
    ) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        if (
            !showLocationMarker ||
            !locationState.hasPermission ||
            !activeMap.locationComponent.isLocationComponentActivated
        ) {
            return@LaunchedEffect
        }
        activeMap.applyPhoneMapMarkerAnchor(mapSettings.markerAnchor)
        locationState.location?.let { location ->
            activeMap.locationComponent.forceLocationUpdate(location.toAndroidLocation())
        }
    }

    LaunchedEffect(
        runtime.map,
        runtime.generation.styleReplayKey,
        locationState.hasPermission,
        locationState.location,
        mapMode,
        userGestureActive,
        compassPresentation,
        ownsLocationFollow,
    ) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        val followsLocation = if (currentUserGestureActive) showLocationMarker else ownsLocationFollow
        if (!followsLocation || !locationState.hasPermission) {
            return@LaunchedEffect
        }
        when {
            currentUserGestureActive && currentMapMode.follow == PhoneMapFollowMode.FREE -> {
                recordOnlineCameraSyncSkippedIfChanged(
                    previous = lastCameraSyncSkip,
                    current =
                        PhoneOnlineCameraSyncSkipKey(
                            reason = "user_gesture",
                            follow = currentMapMode.follow,
                            orientation = currentMapMode.orientation,
                        ),
                    onRecorded = { lastCameraSyncSkip = it },
                )
            }
            currentMapMode.follow == PhoneMapFollowMode.FREE -> {
                recordOnlineCameraSyncSkippedIfChanged(
                    previous = lastCameraSyncSkip,
                    current =
                        PhoneOnlineCameraSyncSkipKey(
                            reason = "free_mode",
                            follow = currentMapMode.follow,
                            orientation = currentMapMode.orientation,
                        ),
                    onRecorded = { lastCameraSyncSkip = it },
                )
            }
            else -> {
                lastCameraSyncSkip = null
                activeMap.applyCompassCamera(
                    location = locationState.location,
                    follow = currentMapMode.follow,
                    compassPresentation = compassPresentation,
                    preserveGestureBearing = currentUserGestureActive && currentMapMode.allowsManualRotation,
                    onCameraInput = currentOnCameraInput,
                )
            }
        }
    }
}

@Suppress("LongParameterList") // Keeps the existing explicit inputs unchanged.
@SuppressLint("MissingPermission")
private fun MapLibreMap.enableLocationPuck(
    style: Style,
    context: Context,
    compassSource: PhoneCompassSensorSource,
    compassRenderable: Boolean,
    compassConeRenderable: Boolean,
    locationFresh: Boolean,
    mapSettings: PhoneMapSettings,
) {
    val locationComponent = locationComponent
    if (!locationComponent.isLocationComponentActivated) {
        locationComponent.activateLocationComponent(
            LocationComponentActivationOptions
                .builder(context.applicationContext, style)
                .useDefaultLocationEngine(false)
                .build(),
        )
    }
    locationComponent.isLocationComponentEnabled = true
    locationComponent.cameraMode = CameraMode.NONE
    locationComponent.compassEngine = compassSource
    locationComponent.renderMode = if (compassRenderable) RenderMode.COMPASS else RenderMode.NORMAL
    locationComponent.applyStyle(
        locationComponent.getLocationComponentOptions().withPhoneLocationMarker(
            settings = mapSettings,
            compassRenderable = compassRenderable,
            locationFresh = locationFresh,
            compassConeRenderable = compassConeRenderable,
        ),
    )
}

private fun MapLibreMap.disableLocationPuck() {
    try {
        locationComponent.setLocationComponentEnabled(false)
    } catch (_: SecurityException) {
        PhoneDebugCapture.log("PhoneMapLocation", "event=puck_disable_failed category=permission")
    }
    locationComponent.setLocationEngine(null)
    locationComponent.setCompassEngine(null)
}

private fun MapLibreMap.applyCompassCamera(
    location: PhoneMapLocation?,
    follow: PhoneMapFollowMode,
    compassPresentation: PhoneMapCompassPresentation,
    preserveGestureBearing: Boolean = false,
    onCameraInput: () -> Unit,
) {
    if (follow == PhoneMapFollowMode.FREE) return
    val current = cameraPositionWithNewestPadding()
    val next =
        CameraPosition
            .Builder(current)
            .bearing(if (preserveGestureBearing) current.bearing else compassPresentation.mapBearingDegrees.toDouble())
            .apply {
                if (follow == PhoneMapFollowMode.FOLLOW_LOCATION && location != null) {
                    target(LatLng(location.latitude, location.longitude))
                }
            }.build()
    val targetChanged = next.target != current.target
    val zoomChanged = next.zoom != current.zoom
    val bearingChanged =
        phoneMapBearingNeedsSync(
            currentDegrees = current.bearing.toFloat(),
            targetDegrees = next.bearing.toFloat(),
        )
    val cameraChanged = targetChanged || zoomChanged || bearingChanged
    if (cameraChanged || phoneMapPaddingWaits) {
        phoneMapPaddingWaits = false
        onCameraInput()
        moveCamera(CameraUpdateFactory.newCameraPosition(next))
    }
}

private fun recordOnlineCameraSyncSkippedIfChanged(
    previous: PhoneOnlineCameraSyncSkipKey?,
    current: PhoneOnlineCameraSyncSkipKey,
    onRecorded: (PhoneOnlineCameraSyncSkipKey) -> Unit,
) {
    if (!shouldRecordPhoneOnlineCameraSyncSkip(previous, current)) return
    PhoneDebugCapture.log(
        PHONE_MAP_LIBRE_DIAGNOSTICS_TAG,
        "event=online_camera_sync_skipped reason=${current.reason} " +
            "follow=${current.follow} orientation=${current.orientation}",
    )
    onRecorded(current)
}

internal data class PhoneOnlineCameraSyncSkipKey(
    val reason: String,
    val follow: PhoneMapFollowMode,
    val orientation: PhoneMapOrientation,
)

internal fun shouldRecordPhoneOnlineCameraSyncSkip(
    previous: PhoneOnlineCameraSyncSkipKey?,
    current: PhoneOnlineCameraSyncSkipKey,
): Boolean = previous != current

internal data class MapLocationState(
    val hasPermission: Boolean,
    val location: PhoneMapLocation?,
)
