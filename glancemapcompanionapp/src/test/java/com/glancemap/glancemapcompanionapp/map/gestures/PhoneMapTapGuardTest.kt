package com.glancemap.glancemapcompanionapp.map.gestures

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapTapGuardTest {
    private val button = Rect(left = 300f, top = 1100f, right = 396f, bottom = 1196f)
    private val zoom = Rect(left = 900f, top = 300f, right = 1020f, bottom = 540f)

    @Test
    fun touchJustOutsideTheButtonIsGuarded() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, button)

        guard.onTouchDown(Offset(290f, 1090f))

        assertTrue(guard.isLastTouchGuarded())
    }

    @Test
    fun touchBeyondTheMarginIsAMapTap() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, button)

        guard.onTouchDown(Offset(200f, 1000f))

        assertFalse(guard.isLastTouchGuarded())
    }

    @Test
    fun observerOffsetIsAddedToTheLocalTouchPosition() {
        val guard = PhoneMapTapGuard(marginPx = 0f)
        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, button)
        guard.updateObserverOrigin(Offset(0f, 100f))

        // Local y 1050 is root y 1150, inside the button.
        guard.onTouchDown(Offset(340f, 1050f))

        assertTrue(guard.isLastTouchGuarded())
    }

    @Test
    fun hiddenButtonGuardsNothing() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, button)
        guard.onTouchDown(Offset(340f, 1150f))

        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, null)
        assertFalse(guard.isLastTouchGuarded())

        guard.onTouchDown(Offset(340f, 1150f))
        assertFalse(guard.isLastTouchGuarded())
    }

    @Test
    fun everyShownButtonIsGuardedAndHidingOneKeepsTheOthers() {
        val guard = PhoneMapTapGuard(marginPx = 48f)
        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, button)
        guard.updateGuardedBounds(PhoneMapGuardedControl.ZOOM, zoom)

        // Just left of the zoom buttons.
        guard.onTouchDown(Offset(870f, 400f))
        assertTrue(guard.isLastTouchGuarded())

        guard.updateGuardedBounds(PhoneMapGuardedControl.MODE, null)
        guard.onTouchDown(Offset(870f, 400f))
        assertTrue(guard.isLastTouchGuarded())
        guard.onTouchDown(Offset(340f, 1150f))
        assertFalse(guard.isLastTouchGuarded())
    }
}
