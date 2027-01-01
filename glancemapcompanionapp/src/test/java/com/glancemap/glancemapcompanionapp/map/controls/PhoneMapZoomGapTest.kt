package com.glancemap.glancemapcompanionapp.map.controls

import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapZoomButtonsMode
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapZoomGapTest {
    @Test
    fun `a tall map keeps the full gap`() {
        assertEquals(120, gap(room = 600))
        assertEquals(120, gap(room = 184))
    }

    @Test
    fun `a short map shrinks the gap to keep the bottom buttons clear`() {
        assertEquals(11, gap(room = 75))
    }

    @Test
    fun `the gap goes before the buttons do`() {
        assertEquals(0, gap(room = 64))
        assertEquals(0, gap(room = 0))
    }

    private fun gap(room: Int) = phoneMapZoomGapHeight(room, wanted = 120, bottomRow = 64)

    @Test
    fun fullScreenKeepsTheRoomOfTheZoomAnd3dButtonsItHides() {
        // Each button after the first sits behind an 8 dp spacer in the 8 dp spaced column, so 24 dp apart.
        assertEquals(104f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.BOTH, tiltShown = false).value)
        assertEquals(168f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.BOTH, tiltShown = true).value)
        assertEquals(40f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.HIDE_PLUS, tiltShown = false).value)
        assertEquals(104f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.HIDE_PLUS, tiltShown = true).value)
        assertEquals(40f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.HIDE_MINUS, tiltShown = false).value)
        assertEquals(104f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.HIDE_MINUS, tiltShown = true).value)
        assertEquals(40f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.HIDE_BOTH, tiltShown = true).value)
        assertEquals(0f, phoneMapZoomControlsHeight(PhoneMapZoomButtonsMode.HIDE_BOTH, tiltShown = false).value)
    }
}
