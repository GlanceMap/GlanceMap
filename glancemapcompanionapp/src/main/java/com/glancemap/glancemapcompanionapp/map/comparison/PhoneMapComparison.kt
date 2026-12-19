package com.glancemap.glancemapcompanionapp.map.comparison

import com.glancemap.glancemapcompanionapp.map.compass.phoneMapBearingNeedsSync
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.layers.asComparisonLayer
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlin.math.abs

private const val PHONE_MAP_COMPARISON_COORDINATE_TOLERANCE = 0.000001
private const val PHONE_MAP_COMPARISON_ZOOM_TOLERANCE = 0.01

/** Rendering purposes for MapLibre surfaces with different Android compositing requirements. */
internal enum class PhoneMapLibreSurfaceMode {
    PRIMARY,
    COMPARISON,
}

internal fun phoneMapLibreSurfaceUsesTexture(
    mode: PhoneMapLibreSurfaceMode,
): Boolean = mode == PhoneMapLibreSurfaceMode.COMPARISON

internal fun phoneMapComparisonOwnsSemanticOverlays(
    offlineComparisonActive: Boolean,
    onlineComparisonActive: Boolean,
): Boolean = offlineComparisonActive || onlineComparisonActive

internal fun phoneMapComparisonOwnsUserCamera(
    offlineComparisonActive: Boolean,
    onlineComparisonActive: Boolean,
): Boolean = offlineComparisonActive || onlineComparisonActive

internal fun phoneMapComparisonOwnsFollowAndCommands(
    baseSource: PhoneMapSource,
    onlineComparisonActive: Boolean,
    offlineComparisonActive: Boolean = false,
): Boolean = baseSource is PhoneMapSource.Offline && (onlineComparisonActive || offlineComparisonActive)

internal fun phoneMapComparisonOwnsInitialGpxFit(
    baseSource: PhoneMapSource,
    onlineComparisonActive: Boolean,
    offlineComparisonActive: Boolean = false,
): Boolean = baseSource is PhoneMapSource.Offline && (onlineComparisonActive || offlineComparisonActive)

/** A comparison renderer owns GPX exactly once, including its initial fit-to-route behavior. */
internal fun phoneMapComparisonBaseGpxSegments(
    segments: List<PhoneMapRouteSegment>,
    comparisonOwnsSemanticOverlays: Boolean,
): List<PhoneMapRouteSegment> = if (comparisonOwnsSemanticOverlays) emptyList() else segments

/** Avoids camera feedback loops while the interactive comparison layer drives the base renderer. */
internal fun phoneMapComparisonCameraNeedsSync(
    current: PhoneMapCameraSnapshot,
    target: PhoneMapCameraSnapshot,
): Boolean =
    abs(current.latitude - target.latitude) > PHONE_MAP_COMPARISON_COORDINATE_TOLERANCE ||
        abs(current.longitude - target.longitude) > PHONE_MAP_COMPARISON_COORDINATE_TOLERANCE ||
        abs(current.zoom - target.zoom) > PHONE_MAP_COMPARISON_ZOOM_TOLERANCE ||
        phoneMapBearingNeedsSync(current.bearingDegrees, target.bearingDegrees)

@Suppress("MaxLineLength") // The alpha conversion is intentionally a single pure expression.
internal fun PhoneMapComparisonState.overlayAlpha(): Float =
    (
        1f - transparencyPercent.coerceIn(
            0f,
            100f,
        ) / 100f
    ).coerceIn(0f, 1f)

internal fun PhoneMapUiState.swapComparison(baseOnlineSource: PhoneOnlineMapSource): PhoneMapUiState {
    val upper = comparison.layer
    // No map never holds a comparison layer, so there is nothing to swap with it.
    val lower = source.asComparisonLayer(baseOnlineSource)
    if (upper == null || lower == null) return this
    val newBase =
        when (upper) {
            is PhoneMapComparisonLayer.Online -> PhoneMapSource.Online
            is PhoneMapComparisonLayer.Offline -> PhoneMapSource.Offline(upper.map)
        }
    return nextComparisonSelectionRequest()
        .changeBaseSource(newBase)
        .selectComparisonLayer(lower)
        .setComparisonTransparency(100f - comparison.transparencyPercent)
}
