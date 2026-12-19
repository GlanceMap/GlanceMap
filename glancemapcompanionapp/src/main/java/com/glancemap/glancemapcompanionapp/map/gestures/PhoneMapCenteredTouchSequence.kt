package com.glancemap.glancemapcompanionapp.map.gestures

import android.view.MotionEvent
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode

/**
 * A pinch owns its remaining finger until the whole touch sequence ends. The offline map locks only
 * in follow mode; the online map passes [locksWhileBrowsing] so a browsing pinch stays centred too.
 */
internal class PhoneMapCenteredTouchSequence(
    private val locksWhileBrowsing: Boolean = false,
) {
    var isLocked: Boolean = false
        private set

    fun onTouch(
        action: Int,
        pointerCount: Int,
        mode: PhoneMapMode,
    ) {
        when (action) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> reset()
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (pointerCount >= 2 && (locksWhileBrowsing || mode.follow == PhoneMapFollowMode.FOLLOW_LOCATION)) {
                    isLocked = true
                }
            }
        }
    }

    fun reset() {
        isLocked = false
    }
}
