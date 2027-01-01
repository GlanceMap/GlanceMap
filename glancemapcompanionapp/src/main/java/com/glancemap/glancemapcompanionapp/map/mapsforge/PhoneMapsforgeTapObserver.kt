package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.view.MotionEvent
import kotlin.math.hypot

/** Recognises a single short one-finger tap on the offline map from its raw touch events. */
internal class PhoneMapsforgeTapObserver(
    private val tapSlopPx: Float,
) {
    private var candidate = false
    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L

    /** Set when a measurement drag ends, so lifting its finger is not also a map tap. */
    var suppressNextTap = false

    fun cancelCandidate() {
        candidate = false
    }

    /** Returns true when this event completes a tap at ([x], [y]). */
    fun onTouch(
        actionMasked: Int,
        pointerCount: Int,
        x: Float,
        y: Float,
        eventTimeMs: Long,
    ): Boolean {
        when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                candidate = true
                downX = x
                downY = y
                downTimeMs = eventTimeMs
            }

            MotionEvent.ACTION_POINTER_DOWN -> candidate = false
            MotionEvent.ACTION_MOVE -> {
                if (pointerCount != 1 || hypot(x - downX, y - downY) > tapSlopPx) candidate = false
            }

            MotionEvent.ACTION_UP -> return onUp(pointerCount, eventTimeMs)
            MotionEvent.ACTION_CANCEL -> {
                candidate = false
                suppressNextTap = false
            }
        }
        return false
    }

    private fun onUp(
        pointerCount: Int,
        eventTimeMs: Long,
    ): Boolean {
        if (suppressNextTap) {
            suppressNextTap = false
            candidate = false
            return false
        }
        val isTap = candidate && pointerCount == 1 && eventTimeMs - downTimeMs <= MAX_TAP_DURATION_MS
        candidate = false
        return isTap
    }

    private companion object {
        const val MAX_TAP_DURATION_MS = 500L
    }
}
