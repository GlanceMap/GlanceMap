package com.glancemap.glancemapcompanionapp.map.worldwind

import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapMeasureInput
import earth.worldwind.WorldWind
import earth.worldwind.WorldWindow
import earth.worldwind.geom.LookAt

/** Reports the ground under the centre of the screen, where the pointer is, when a frame shows another one there. */
internal class PhoneWorldWindPointer(
    private val window: WorldWindow,
    private val onGround: (PhoneMapCoordinate) -> Unit,
) {
    private var last: PhoneMapCoordinate? = null

    fun onFrame(lookAt: LookAt) {
        val target = lookAt.position
        val ground =
            window.phoneWorldWindGroundAt(window.width / 2f, window.height / 2f)
                ?: PhoneMapCoordinate(target.latitude.inDegrees, target.longitude.inDegrees)
        if (ground == last) return
        last = ground
        onGround(ground)
    }
}

@Composable
internal fun PhoneWorldWindMeasureEffects(
    window: PhoneWorldWindWindow?,
    input: PhoneMapMeasureInput?,
) {
    DisposableEffect(window, input) {
        if (window != null && input != null) {
            window.measure = PhoneWorldWindMeasure(window.context, window, input) { window.cancelMapGesture() }
            window.engine.layers.addLayer(window.measureLayer.layer)
        }
        onDispose {
            window?.measure?.reset()
            window?.measure = null
            window?.engine?.layers?.removeLayer(window.measureLayer.layer)
        }
    }
    LaunchedEffect(window, input?.measurement, input?.draggedEndpoint) {
        val view = window ?: return@LaunchedEffect
        view.measureLayer.update(input?.measurement, input?.draggedEndpoint)
        WorldWind.requestRedraw()
    }
}

/** Reports the pointer's ground, and draws the live distance guide to it. */
@Composable
internal fun PhoneWorldWindPointerEffect(
    window: PhoneWorldWindWindow?,
    onPointerGround: (PhoneMapCoordinate) -> Unit,
    live: PhoneWorldWindLiveState,
) {
    val latestOnPointerGround by rememberUpdatedState(onPointerGround)
    var ground by remember(window) { mutableStateOf<PhoneMapCoordinate?>(null) }
    DisposableEffect(window) {
        window?.pointer =
            PhoneWorldWindPointer(window) {
                ground = it
                latestOnPointerGround(it)
            }
        onDispose { window?.pointer = null }
    }
    PhoneWorldWindLiveDistanceEffect(window, live, ground)
}

/** Measuring takes over a touch the map may already have seen, or a map still gliding from the last one. */
private fun PhoneWorldWindWindow.cancelMapGesture() {
    controller.cancelFling()
    val now = SystemClock.uptimeMillis()
    val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
    tapDetector.onTouchEvent(cancel)
    controller.onTouchEvent(cancel)
    cancel.recycle()
}
