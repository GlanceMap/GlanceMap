package com.glancemap.glancemapwearos.presentation.features.navigate

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import org.mapsforge.core.model.LatLong
import kotlin.math.floor
import kotlin.math.log2

// Pure rules for map gestures and the time chip on the navigate screen.

internal fun shouldStartMapPan(
    start: ScreenAnchor?,
    current: ScreenAnchor,
    touchSlopPx: Int,
): Boolean {
    if (start == null) return false
    val deltaX = current.x - start.x
    val deltaY = current.y - start.y
    return deltaX * deltaX + deltaY * deltaY > touchSlopPx.toDouble() * touchSlopPx
}

internal fun shouldSuppressMultiTouchMapGesture(
    pinchZoomEnabled: Boolean,
    isMultiTouchGesture: Boolean,
): Boolean = isMultiTouchGesture && !pinchZoomEnabled

internal fun pinchZoomOutStep(scaleFactor: Float): Int =
    if (scaleFactor.isFinite() && scaleFactor < 1f) {
        floor(log2(scaleFactor.toDouble()))
            .toInt()
            .coerceAtMost(-1)
    } else {
        0
    }

internal fun shouldOpenMapLongPressActions(
    actionsEnabled: Boolean,
    gpxInspectionHandled: Boolean,
    selectingGpxPointB: Boolean,
): Boolean = actionsEnabled && !gpxInspectionHandled && !selectingGpxPointB

internal fun shouldRunNavigateTimeChipClock(
    visible: Boolean,
    isScreenInteractive: Boolean,
    showTime: Boolean,
): Boolean = visible && isScreenInteractive && showTime

internal fun shouldEnableNavigateTimeChipTap(
    recordingActive: Boolean,
    guidanceSessionActive: Boolean,
): Boolean = recordingActive || guidanceSessionActive

internal fun shouldEnterPanningAfterDoubleTap(
    center: LatLong?,
    marker: LatLong?,
    thresholdMeters: Double = DOUBLE_TAP_PANNING_DISTANCE_THRESHOLD_METERS,
): Boolean {
    if (center == null || marker == null) return false
    return navigateHaversineMeters(center, marker) > thresholdMeters
}

internal fun shouldRefreshRouteToolOverlayForViewport(routeToolSessionActive: Boolean): Boolean = routeToolSessionActive

private const val DOUBLE_TAP_PANNING_DISTANCE_THRESHOLD_METERS = 4.0
