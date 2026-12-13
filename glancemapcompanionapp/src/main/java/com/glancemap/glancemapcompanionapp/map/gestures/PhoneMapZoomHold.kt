package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.runtime.Stable
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest

/** Zoom levels per second once a held zoom button reaches full speed. */
internal const val PHONE_MAP_ZOOM_HOLD_LEVELS_PER_SECOND = 6.0

/** A hold starts at this share of full speed, so the first frames stay controllable. */
internal const val PHONE_MAP_ZOOM_HOLD_START_SPEED_FRACTION = 0.4

/** Time to reach full speed after the hold starts. */
internal const val PHONE_MAP_ZOOM_HOLD_RAMP_MS = 300.0

/**
 * A late frame advances at most this long, so a stall does not jump the map. Offline maps draw at 15–20 frames per
 * second on older phones; at 50 ms those frames slowed the hold down.
 */
internal const val PHONE_MAP_ZOOM_HOLD_MAX_FRAME_MS = 80.0

/** A held zoom button starts zooming after this long, or the system's long-press time if shorter. */
internal const val PHONE_MAP_ZOOM_HOLD_START_MS = 250L

/**
 * Which way a held zoom button zooms: 1 in, -1 out, 0 when released. The map that owns camera
 * commands zooms by a fraction every frame, like a pinch, instead of a whole level per repeat.
 */
@Stable
internal class PhoneMapZoomHold {
    private val directionState = MutableStateFlow(0)
    val direction: StateFlow<Int> = directionState

    /** False while no map applies holds, for example in 3D; the buttons then repeat whole steps. */
    val hasRenderer: Boolean
        get() = directionState.subscriptionCount.value > 0

    fun start(direction: Int) {
        require(direction == 1 || direction == -1)
        directionState.value = direction
    }

    fun stop() {
        directionState.value = 0
    }
}

/** Zoom levels to move for a frame [frameMs] long, [heldMs] after the hold started. */
internal fun phoneMapZoomHoldStep(
    heldMs: Double,
    frameMs: Double,
): Double {
    val ramp = (heldMs / PHONE_MAP_ZOOM_HOLD_RAMP_MS).coerceIn(0.0, 1.0)
    val speedFraction =
        PHONE_MAP_ZOOM_HOLD_START_SPEED_FRACTION + (1.0 - PHONE_MAP_ZOOM_HOLD_START_SPEED_FRACTION) * ramp
    val frame = frameMs.coerceIn(0.0, PHONE_MAP_ZOOM_HOLD_MAX_FRAME_MS)
    return PHONE_MAP_ZOOM_HOLD_LEVELS_PER_SECOND * speedFraction * frame / 1_000.0
}

/** Calls [zoomBy] once per frame with a signed zoom change while a zoom button is held. */
internal suspend fun PhoneMapZoomHold.drive(
    onStart: () -> Unit,
    zoomBy: (Double) -> Unit,
) {
    direction.collectLatest { held ->
        if (held == 0) return@collectLatest
        onStart()
        val startNanos = withFrameNanos { it }
        var lastNanos = startNanos
        while (true) {
            withFrameNanos { now ->
                val step = phoneMapZoomHoldStep((now - startNanos) / 1e6, (now - lastNanos) / 1e6)
                lastNanos = now
                zoomBy(held * step)
            }
        }
    }
}
