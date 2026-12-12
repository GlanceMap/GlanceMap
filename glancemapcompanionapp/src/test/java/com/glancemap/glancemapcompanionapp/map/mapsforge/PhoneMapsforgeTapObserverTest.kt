package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.view.MotionEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapsforgeTapObserverTest {
    private val observer = PhoneMapsforgeTapObserver(tapSlopPx = 10f)

    private fun touch(
        action: Int,
        x: Float = 100f,
        y: Float = 100f,
        timeMs: Long = 0L,
        pointers: Int = 1,
    ): Boolean = observer.onTouch(action, pointers, x, y, timeMs)

    @Test
    fun shortStillPressIsATap() {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_MOVE, x = 105f, timeMs = 100L)

        assertTrue(touch(MotionEvent.ACTION_UP, x = 105f, timeMs = 500L))
    }

    @Test
    fun movingPastTheTouchSlopIsNotATap() {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_MOVE, x = 111f, timeMs = 100L)

        assertFalse(touch(MotionEvent.ACTION_UP, x = 111f, timeMs = 200L))
    }

    @Test
    fun longPressIsNotATap() {
        touch(MotionEvent.ACTION_DOWN)

        assertFalse(touch(MotionEvent.ACTION_UP, timeMs = 501L))
    }

    @Test
    fun secondFingerCancelsTheTap() {
        touch(MotionEvent.ACTION_DOWN)
        touch(MotionEvent.ACTION_POINTER_DOWN, pointers = 2)

        assertFalse(touch(MotionEvent.ACTION_UP, timeMs = 100L))
    }

    @Test
    fun suppressedTapIsSkippedOnceAndTheNextTapCounts() {
        touch(MotionEvent.ACTION_DOWN)
        observer.suppressNextTap = true

        assertFalse(touch(MotionEvent.ACTION_UP, timeMs = 100L))
        assertFalse(observer.suppressNextTap)
        touch(MotionEvent.ACTION_DOWN, timeMs = 200L)
        assertTrue(touch(MotionEvent.ACTION_UP, timeMs = 300L))
    }

    @Test
    fun cancelClearsTheCandidateAndTheSuppression() {
        touch(MotionEvent.ACTION_DOWN)
        observer.suppressNextTap = true
        touch(MotionEvent.ACTION_CANCEL)

        assertFalse(observer.suppressNextTap)
        assertFalse(touch(MotionEvent.ACTION_UP, timeMs = 100L))
    }

    @Test
    fun cancelledCandidateIsNotATap() {
        touch(MotionEvent.ACTION_DOWN)
        observer.cancelCandidate()

        assertFalse(touch(MotionEvent.ACTION_UP, timeMs = 100L))
    }
}
