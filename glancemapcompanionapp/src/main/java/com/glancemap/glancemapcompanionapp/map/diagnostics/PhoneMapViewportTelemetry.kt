package com.glancemap.glancemapcompanionapp.map.diagnostics

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea

internal const val PHONE_MAP_VIEWPORT_DIAGNOSTICS_TAG = "PhoneMapViewport"

/** A visible-area change counts as finished after this long without another change (a drag end). */
private const val VIEWPORT_CHANGE_IDLE_MS = 400L

/** How long after a change late camera moves and renderer resizes are attributed to it. */
private const val VIEWPORT_SETTLE_WINDOW_MS = 3_000L

/**
 * Debug-capture telemetry for [PhoneMapVisibleArea] on one renderer (main thread only).
 *
 * A panel drag changes the visible area every frame, so changes are summarised: one
 * `visible_area_change` line per gesture (inset range, centre moves, renderer resizes and camera moves
 * during it), then one `visible_area_settle` line counting camera moves and resizes in the
 * following [VIEWPORT_SETTLE_WINDOW_MS]. Resizes outside a change are logged one by one.
 */
internal class PhoneMapViewportTelemetry(
    private val renderer: () -> String,
) {
    private val handler = Handler(Looper.getMainLooper())
    private var change: ViewportChange? = null
    private var settle: ViewportSettle? = null
    private var rendererWidthPx = 0
    private var rendererHeightPx = 0
    private var ownCameraMove = false
    private val finishChange = Runnable { finishChange() }
    private val finishSettle = Runnable { finishSettle() }

    /** Records an applied inset; [centreMoved] is whether the renderer moved its camera centre for it. */
    fun onInsetApplied(
        insetPx: Int,
        centreMoved: Boolean,
    ) {
        if (!PhoneDebugCapture.isActive()) return
        val now = SystemClock.uptimeMillis()
        if (change == null) finishSettle()
        val current =
            change ?: ViewportChange(
                startedAtMs = now,
                fromInsetPx = insetPx,
                rendererAtStart = rendererSize(),
            ).also { change = it }
        current.lastInsetPx = insetPx
        current.minInsetPx = minOf(current.minInsetPx, insetPx)
        current.maxInsetPx = maxOf(current.maxInsetPx, insetPx)
        current.updates += 1
        if (centreMoved) current.centreMoves += 1
        current.lastUpdateAtMs = now
        handler.removeCallbacks(finishChange)
        handler.postDelayed(finishChange, VIEWPORT_CHANGE_IDLE_MS)
    }

    /** Runs [block] without counting the camera notifications it causes as camera moves. */
    fun ownCameraMove(block: () -> Unit) {
        val previous = ownCameraMove
        ownCameraMove = true
        try {
            block()
        } finally {
            ownCameraMove = previous
        }
    }

    /** Records a camera position change (a location fix, a gesture or a command). */
    fun onCameraMoved() {
        if (PhonePerformanceTelemetry.isCollecting()) {
            PhonePerformanceTelemetry.noteMapMoving(if (renderer().startsWith("mapsforge")) "offline" else "online")
        }
        if (ownCameraMove || !PhoneDebugCapture.isActive()) return
        val now = SystemClock.uptimeMillis()
        change?.let { it.cameraMoves += 1 }
        settle?.let { window ->
            window.cameraMoves += 1
            if (window.firstCameraMoveMs < 0) window.firstCameraMoveMs = now - window.startedAtMs
        }
    }

    /** Records the renderer's laid-out size; only real size changes count. */
    fun onRendererSize(
        widthPx: Int,
        heightPx: Int,
        insetPx: Int,
    ) {
        if (widthPx == rendererWidthPx && heightPx == rendererHeightPx) return
        val previous = rendererSize()
        rendererWidthPx = widthPx
        rendererHeightPx = heightPx
        if (!PhoneDebugCapture.isActive() || previous == "0x0") return
        val now = SystemClock.uptimeMillis()
        val current = change
        val window = settle
        when {
            current != null -> current.resizes += 1
            window != null -> {
                window.resizes += 1
                if (window.firstResizeMs < 0) window.firstResizeMs = now - window.startedAtMs
            }
            else -> Unit
        }
        if (current == null) {
            log("event=renderer_resize from=$previous to=${rendererSize()} inset=$insetPx")
        }
    }

    fun dispose() {
        handler.removeCallbacks(finishChange)
        handler.removeCallbacks(finishSettle)
        change = null
        settle = null
    }

    private fun finishChange() {
        val current = change ?: return
        change = null
        log(
            "event=visible_area_change inset_from=${current.fromInsetPx} inset_to=${current.lastInsetPx} " +
                "inset_min=${current.minInsetPx} inset_max=${current.maxInsetPx} " +
                "updates=${current.updates} centre_moves=${current.centreMoves} " +
                "renderer_resizes=${current.resizes} camera_moves=${current.cameraMoves} " +
                "renderer_start=${current.rendererAtStart} renderer_end=${rendererSize()} " +
                "duration_ms=${current.lastUpdateAtMs - current.startedAtMs}",
        )
        settle = ViewportSettle(startedAtMs = current.lastUpdateAtMs)
        handler.removeCallbacks(finishSettle)
        handler.postDelayed(finishSettle, VIEWPORT_SETTLE_WINDOW_MS)
    }

    private fun finishSettle() {
        handler.removeCallbacks(finishSettle)
        val window = settle ?: return
        settle = null
        log(
            "event=visible_area_settle window_ms=$VIEWPORT_SETTLE_WINDOW_MS " +
                "camera_moves=${window.cameraMoves} first_camera_move_ms=${window.firstCameraMoveMs.orNa()} " +
                "renderer_resizes=${window.resizes} first_resize_ms=${window.firstResizeMs.orNa()}",
        )
    }

    private fun rendererSize(): String = "${rendererWidthPx}x$rendererHeightPx"

    private fun log(message: String) {
        if (PhoneDebugCapture.isActive()) {
            PhoneDebugCapture.log(PHONE_MAP_VIEWPORT_DIAGNOSTICS_TAG, "renderer=${renderer()} $message")
        }
    }

    private class ViewportChange(
        val startedAtMs: Long,
        val fromInsetPx: Int,
        val rendererAtStart: String,
    ) {
        var lastInsetPx = fromInsetPx
        var minInsetPx = fromInsetPx
        var maxInsetPx = fromInsetPx
        var updates = 0
        var centreMoves = 0
        var resizes = 0
        var cameraMoves = 0
        var lastUpdateAtMs = startedAtMs
    }

    /** Times are from the last visible-area update (the release). */
    private class ViewportSettle(
        val startedAtMs: Long,
    ) {
        var cameraMoves = 0
        var firstCameraMoveMs = -1L
        var resizes = 0
        var firstResizeMs = -1L
    }
}

private fun Long.orNa(): String = if (this < 0) "na" else toString()
