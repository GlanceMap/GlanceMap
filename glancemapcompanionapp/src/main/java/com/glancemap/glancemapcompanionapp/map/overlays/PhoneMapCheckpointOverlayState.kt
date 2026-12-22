package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.IntSize
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.checkpointCallout
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapScreenPoint
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import java.time.ZoneId

internal data class PhoneMapCheckpointOverlayState(
    val checkpointId: String,
    val hike: PhoneHikeUiState,
    val camera: () -> PhoneMapCameraSnapshot,
    val viewport: IntSize,
    val isMetric: Boolean,
)

@Composable
internal fun BoxScope.PhoneMapCheckpointOverlay(
    state: PhoneMapCheckpointOverlayState,
    place: PhoneMapCheckpointPlace?,
    onDismiss: () -> Unit,
) {
    val model = state.hike.model
    val plan = state.hike.plan
    val callout =
        remember(model, plan, state.checkpointId, state.hike.currentPosition) {
            if (model != null && plan != null) {
                model.checkpointCallout(plan, state.checkpointId, state.hike.currentPosition)
            } else {
                null
            }
        }
    val anchor =
        callout
            ?.let {
                phoneMapScreenPoint(
                    camera = state.camera(),
                    widthPx = state.viewport.width,
                    heightPx = state.viewport.height,
                    point = PhoneMapCoordinate(it.coordinate.latitude, it.coordinate.longitude),
                )
            }?.takeIf { it.isInside(state.viewport) }
    if (callout == null) {
        LaunchedEffect(state.checkpointId) { onDismiss() }
    } else if (anchor != null) {
        val zone = remember { ZoneId.systemDefault() }
        PhoneMapCheckpointCallout(
            callout = callout,
            anchor = anchor,
            isMetric = state.isMetric,
            extras =
                PhoneMapCheckpointCalloutExtras(
                    departure = plan?.departureInstant(zone)?.atZone(plan.zoneId?.let(ZoneId::of) ?: zone),
                    place = place,
                ),
            onDismiss = onDismiss,
        )
    }
}
