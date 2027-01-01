package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.checkpointNear
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.trailcore.geo.GeoPoint

/** Finger room around a checkpoint flag, a little wider than the 16 dp flag itself. */
internal val PHONE_MAP_CHECKPOINT_TAP_TOLERANCE = 28.dp

/**
 * The id of the checkpoint flag under [tap] on the open hike plan, or null. [hike] is null while
 * the hike track is hidden, so hidden flags cannot be tapped.
 */
internal fun phoneMapCheckpointAtTap(
    hike: PhoneHikeUiState?,
    camera: PhoneMapCameraSnapshot,
    tap: PhoneMapCoordinate,
    tolerancePx: Float,
): String? {
    val model = hike?.model
    val plan = hike?.plan
    val metersPerPixel = camera.groundResolutionMetersPerPixel?.takeIf { it > 0.0 && it.isFinite() }
    return if (model != null && plan != null && metersPerPixel != null) {
        model.checkpointNear(plan, GeoPoint(tap.latitude, tap.longitude), tolerancePx * metersPerPixel)
    } else {
        null
    }
}

internal fun PhoneMapScreenPoint.isInside(size: IntSize): Boolean {
    val insideX = x >= 0f && x <= size.width
    return insideX && y >= 0f && y <= size.height
}
