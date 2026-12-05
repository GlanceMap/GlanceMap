package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapTapGuardTest {
    private val button = Rect(left = 300f, top = 1100f, right = 396f, bottom = 1196f)

    @Test
    fun touchJustOutsideTheButtonIsGuarded() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(button)

        guard.onTouchDown(Offset(290f, 1090f))

        assertTrue(guard.isLastTouchGuarded())
    }

    @Test
    fun touchBeyondTheMarginIsAMapTap() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(button)

        guard.onTouchDown(Offset(200f, 1000f))

        assertFalse(guard.isLastTouchGuarded())
    }

    @Test
    fun observerOffsetIsAddedToTheLocalTouchPosition() {
        val guard = PhoneMapTapGuard(marginPx = 0f)
        guard.updateGuardedBounds(button)
        guard.updateObserverOrigin(Offset(0f, 100f))

        // Local y 1050 is root y 1150, inside the button.
        guard.onTouchDown(Offset(340f, 1050f))

        assertTrue(guard.isLastTouchGuarded())
    }

    @Test
    fun hiddenButtonGuardsNothing() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(button)
        guard.onTouchDown(Offset(340f, 1150f))

        guard.updateGuardedBounds(null)
        assertFalse(guard.isLastTouchGuarded())

        guard.onTouchDown(Offset(340f, 1150f))
        assertFalse(guard.isLastTouchGuarded())
    }
}
