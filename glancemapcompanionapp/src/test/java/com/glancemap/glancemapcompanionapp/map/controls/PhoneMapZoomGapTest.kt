package com.glancemap.glancemapcompanionapp.map.controls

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
}
