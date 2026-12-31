package com.glancemap.glancemapcompanionapp.map.camera

import android.graphics.PointF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.PHONE_MAP_LIBRE_DIAGNOSTICS_TAG
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapComparisonCameraNeedsSync
import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_DEFAULT_ZOOM
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.controls.phoneMapZoomForScale
import com.glancemap.glancemapcompanionapp.map.controls.requestedZoom
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.gestures.drive
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.applyPhoneMapMarkerAnchor
import com.glancemap.glancemapcompanionapp.map.maplibre.cameraPosition
import com.glancemap.glancemapcompanionapp.map.maplibre.cameraPositionWithNewestPadding
import com.glancemap.glancemapcompanionapp.map.maplibre.cameraSnapshotOrNull
import com.glancemap.glancemapcompanionapp.map.maplibre.commandTarget
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapVisibleBottomInsetPx
import com.glancemap.glancemapcompanionapp.map.maplibre.phoneMapVisibleSideInsets
import com.glancemap.glancemapcompanionapp.map.maplibre.settleWaitingPadding
import com.glancemap.glancemapcompanionapp.map.maplibre.toMapLibreCameraUpdate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_CLOSEST_SCALE_METERS
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_DEFAULT_SCALE_METERS
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_FARTHEST_SCALE_METERS
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.gestures.MoveGestureDetector
import org.maplibre.android.gestures.RotateGestureDetector
import org.maplibre.android.gestures.StandardScaleGestureDetector
import org.maplibre.android.maps.MapLibreMap

@Composable
internal fun ObserveOnlineCamera(
    runtime: MapRuntime,
    onCameraChanged: (PhoneMapCameraSnapshot) -> Unit,
    onUserCameraInput: () -> Unit,
    userInputEnabled: Boolean = true,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnCameraChanged by rememberUpdatedState(onCameraChanged)
    val currentOnUserCameraInput by rememberUpdatedState(onUserCameraInput)
    val currentUserInputEnabled by rememberUpdatedState(userInputEnabled)
    DisposableEffect(runtime.map, runtime.generation.renderer) {
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val listener =
            MapLibreMap.OnCameraMoveListener {
                if (runtime.isRendererCurrentIn(currentRuntime)) {
                    activeMap
                        .cameraSnapshotOrNull(runtime.mapView?.pixelRatio?.toDouble() ?: 1.0)
                        ?.let(currentOnCameraChanged)
                }
            }
        val inputListener =
            MapLibreMap.OnCameraMoveStartedListener { reason ->
                if (
                    reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE &&
                    currentUserInputEnabled &&
                    runtime.isRendererCurrentIn(currentRuntime)
                ) {
                    currentOnUserCameraInput()
                }
            }
        activeMap.addOnCameraMoveStartedListener(inputListener)
        activeMap.addOnCameraMoveListener(listener)
        onDispose {
            activeMap.removeOnCameraMoveStartedListener(inputListener)
            activeMap.removeOnCameraMoveListener(listener)
        }
    }
}

@Composable
internal fun ObserveOnlineLiveMapPosition(
    runtime: MapRuntime,
    enabled: Boolean,
    location: PhoneMapLocation?,
    markerAnchor: PhoneMapMarkerAnchor,
    onPositionChanged: (PhoneMapLiveMetricsPosition) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentLocation by rememberUpdatedState(location)
    val currentOnPositionChanged by rememberUpdatedState(onPositionChanged)
    DisposableEffect(
        runtime.map,
        runtime.generation.renderer,
        enabled,
        location?.fixElapsedRealtimeMillis,
        markerAnchor,
    ) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val activeMapView = runtime.mapView ?: return@DisposableEffect onDispose {}

        fun publish() {
            if (!runtime.isRendererCurrentIn(currentRuntime) || activeMap.width <= 0 || activeMap.height <= 0) return
            val markerAnchorChanged = activeMap.applyPhoneMapMarkerAnchor(markerAnchor)
            val target =
                runCatching {
                    activeMap.projection.fromScreenLocation(
                        PointF(
                            phoneMapVisibleCenterXPx(activeMap.width.toInt(), activeMap.phoneMapVisibleSideInsets),
                            phoneMapVisibleCenterYPx(activeMap.height.toInt(), activeMap.phoneMapVisibleBottomInsetPx),
                        ),
                    )
                }.getOrNull() ?: return
            val userScreenPoint =
                currentLocation?.let { user ->
                    runCatching {
                        val point =
                            activeMap.projection.toScreenLocation(
                                LatLng(user.latitude, user.longitude),
                            )
                        PhoneMapScreenPoint(point.x, point.y)
                    }.getOrNull()
                }
            currentOnPositionChanged(
                PhoneMapLiveMetricsPosition(
                    target = PhoneMapCoordinate(target.latitude, target.longitude),
                    userScreenPoint = userScreenPoint,
                    origin =
                        currentLocation?.let { user ->
                            PhoneMapCoordinate(user.latitude, user.longitude)
                        },
                    metersPerScreenPixel =
                        runCatching {
                            activeMap.projection.getMetersPerPixelAtLatitude(target.latitude) /
                                activeMapView.pixelRatio
                        }.getOrNull(),
                ),
            )
            if (markerAnchorChanged) {
                activeMapView.post { publish() }
            }
        }

        val listener = MapLibreMap.OnCameraMoveListener { publish() }
        activeMap.addOnCameraMoveListener(listener)
        publish()
        onDispose { activeMap.removeOnCameraMoveListener(listener) }
    }
}

@Composable
internal fun ObserveOnlineUserPan(
    runtime: MapRuntime,
    enabled: Boolean = true,
    shouldSuppressPan: () -> Boolean = { false },
    onGestureActiveChanged: (Boolean) -> Unit,
    onUserPan: (Float) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentShouldSuppressPan by rememberUpdatedState(shouldSuppressPan)
    val currentOnGestureActiveChanged by rememberUpdatedState(onGestureActiveChanged)
    val currentOnUserPan by rememberUpdatedState(onUserPan)
    DisposableEffect(runtime.map, runtime.generation.renderer, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val listener =
            object : MapLibreMap.OnMoveListener {
                override fun onMoveBegin(detector: MoveGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnGestureActiveChanged(true)
                        recordOnlineGestureEvent("online_pan_begin", activeMap)
                    }
                }

                override fun onMove(detector: MoveGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime) && !currentShouldSuppressPan()) {
                        currentOnUserPan(activeMap.cameraPosition.bearing.toFloat())
                    }
                }

                override fun onMoveEnd(detector: MoveGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        recordOnlineGestureEvent("online_pan_end", activeMap)
                        currentOnGestureActiveChanged(false)
                    }
                }
            }
        activeMap.addOnMoveListener(listener)
        onDispose {
            activeMap.removeOnMoveListener(listener)
            currentOnGestureActiveChanged(false)
        }
    }
}

@Composable
internal fun ObserveOnlineUserScale(
    runtime: MapRuntime,
    enabled: Boolean = true,
    onGestureActiveChanged: (Boolean) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnGestureActiveChanged by rememberUpdatedState(onGestureActiveChanged)
    DisposableEffect(runtime.map, runtime.generation.renderer, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        val listener =
            object : MapLibreMap.OnScaleListener {
                override fun onScaleBegin(detector: StandardScaleGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnGestureActiveChanged(true)
                        recordOnlineGestureEvent("online_scale_begin", activeMap)
                    }
                }

                override fun onScale(detector: StandardScaleGestureDetector) = Unit

                override fun onScaleEnd(detector: StandardScaleGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        recordOnlineGestureEvent("online_scale_end", activeMap)
                        currentOnGestureActiveChanged(false)
                    }
                }
            }
        activeMap.addOnScaleListener(listener)
        onDispose {
            activeMap.removeOnScaleListener(listener)
            currentOnGestureActiveChanged(false)
        }
    }
}

@Composable
internal fun ObserveOnlineUserRotation(
    runtime: MapRuntime,
    enabled: Boolean = true,
    onGestureActiveChanged: (Boolean) -> Unit,
    onUserRotation: (Float) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnGestureActiveChanged by rememberUpdatedState(onGestureActiveChanged)
    val currentOnUserRotation by rememberUpdatedState(onUserRotation)
    DisposableEffect(runtime.map, runtime.generation.renderer, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val activeMap = runtime.map ?: return@DisposableEffect onDispose {}
        activeMap.uiSettings.setDisableRotateWhenScaling(false)
        val listener =
            object : MapLibreMap.OnRotateListener {
                override fun onRotateBegin(detector: RotateGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnGestureActiveChanged(true)
                        recordOnlineGestureEvent("online_rotate_begin", activeMap)
                    }
                }

                override fun onRotate(detector: RotateGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        currentOnUserRotation(activeMap.cameraPosition.bearing.toFloat())
                    }
                }

                override fun onRotateEnd(detector: RotateGestureDetector) {
                    if (runtime.isRendererCurrentIn(currentRuntime)) {
                        recordOnlineGestureEvent("online_rotate_end", activeMap)
                        currentOnGestureActiveChanged(false)
                    }
                }
            }
        activeMap.addOnRotateListener(listener)
        onDispose {
            activeMap.removeOnRotateListener(listener)
            currentOnGestureActiveChanged(false)
        }
    }
}

/** True when the camera still sits on the untouched default start position and zoom. */
private fun isDefaultPhoneMapCameraPosition(
    target: LatLng,
    zoom: Double,
): Boolean =
    target.latitude == defaultPhoneMapCamera.latitude &&
        target.longitude == defaultPhoneMapCamera.longitude &&
        zoom == PHONE_MAP_DEFAULT_ZOOM

@Composable
internal fun SynchronizeOnlineMapControls(
    runtime: MapRuntime,
    command: PhoneMapCameraCommand?,
    mapSettings: PhoneMapSettings,
    onCameraCommandHandled: (Long) -> Unit,
    onCameraInput: () -> Unit,
) {
    val currentOnCameraCommandHandled by rememberUpdatedState(onCameraCommandHandled)
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    LaunchedEffect(runtime.map, runtime.mapView, runtime.generation.renderer, command, mapSettings) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        val requestedTarget = command?.target
        if (command?.keepsCentre == true) {
            // A panel may have moved the centre since the last camera move.
            currentOnCameraInput()
            activeMap.settleWaitingPadding()
        }
        val camera = activeMap.cameraPositionWithNewestPadding()
        val target =
            if (requestedTarget == null) {
                camera.target ?: return@LaunchedEffect
            } else {
                LatLng(requestedTarget.latitude, requestedTarget.longitude)
            }
        val viewportWidthPx = activeMap.width.toDouble()
        val tileSizePx = PHONE_MAPLIBRE_CAMERA_TILE_SIZE_PX * (runtime.mapView?.pixelRatio?.toDouble() ?: 1.0)
        if (viewportWidthPx > 0.0) {
            val zoomForScale = { scaleMeters: Int ->
                phoneMapZoomForScale(target.latitude, scaleMeters, viewportWidthPx, tileSizePx)
            }

            val minimumZoom = zoomForScale(PHONE_MAP_FARTHEST_SCALE_METERS)
            val maximumZoom = zoomForScale(PHONE_MAP_CLOSEST_SCALE_METERS)
            if (minimumZoom != null && maximumZoom != null && minimumZoom <= maximumZoom) {
                activeMap.setMinZoomPreference(minimumZoom)
                activeMap.setMaxZoomPreference(maximumZoom)
                if (isDefaultPhoneMapCameraPosition(target, camera.zoom)) {
                    zoomForScale(PHONE_MAP_DEFAULT_SCALE_METERS)?.let { defaultZoom ->
                        currentOnCameraInput()
                        activeMap.moveCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder(camera).zoom(defaultZoom).build(),
                            ),
                        )
                    }
                }
            }
        }
        val pendingCommand = command ?: return@LaunchedEffect
        val requestedZoom =
            pendingCommand
                .requestedZoom(activeMap.cameraPosition.zoom, viewportWidthPx, tileSizePx)
                .coerceIn(activeMap.minZoomLevel, activeMap.maxZoomLevel)
        currentOnCameraInput()
        val update =
            CameraUpdateFactory.newCameraPosition(
                pendingCommand.cameraPosition(
                    current = activeMap.cameraPositionWithNewestPadding(),
                    target = activeMap.commandTarget(pendingCommand, target, requestedZoom, runtime.mapView),
                    zoom = requestedZoom,
                ),
            )
        if (pendingCommand.instant) activeMap.moveCamera(update) else activeMap.animateCamera(update)
        currentOnCameraCommandHandled(pendingCommand.id)
    }
}

/** While a zoom button is held, zooms this MapLibre map by a fraction every frame, like a pinch. */
@Composable
internal fun DriveOnlineZoomHold(
    runtime: MapRuntime,
    zoomHold: PhoneMapZoomHold?,
    onCameraInput: () -> Unit,
) {
    val currentOnCameraInput by rememberUpdatedState(onCameraInput)
    LaunchedEffect(runtime.map, zoomHold) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        val onStart = {
            currentOnCameraInput()
            activeMap.settleWaitingPadding()
        }
        zoomHold?.drive(onStart = onStart) { levels ->
            val camera = activeMap.cameraPositionWithNewestPadding()
            val zoom = (camera.zoom + levels).coerceIn(activeMap.minZoomLevel, activeMap.maxZoomLevel)
            activeMap.moveCamera(
                CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(camera).zoom(zoom).build()),
            )
        }
    }
}

@Composable
internal fun SynchronizeComparisonOnlineCamera(
    runtime: MapRuntime,
    camera: PhoneMapCameraSnapshot?,
) {
    LaunchedEffect(runtime.map, runtime.generation.renderer, camera) {
        if (camera == null) return@LaunchedEffect
        val activeMap = runtime.map ?: return@LaunchedEffect
        val pixelRatio = runtime.mapView?.pixelRatio?.toDouble() ?: 1.0
        val current = activeMap.cameraSnapshotOrNull(pixelRatio)
        if (current == null || phoneMapComparisonCameraNeedsSync(current, camera)) {
            activeMap.moveCamera(camera.toMapLibreCameraUpdate(activeMap, pixelRatio))
        }
    }
}

private fun recordOnlineGestureEvent(
    event: String,
    map: MapLibreMap,
) {
    val camera = map.cameraPosition
    PhoneDebugCapture.log(
        PHONE_MAP_LIBRE_DIAGNOSTICS_TAG,
        "event=$event bearing=${camera.bearing.toFloat()} zoom=${camera.zoom}",
    )
}
