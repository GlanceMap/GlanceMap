package com.glancemap.glancemapcompanionapp.map.overlays

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapLiveMetricChipsTest {
    @Test
    fun chipsRestUnderTheMenuRowWhenNoCardIsOpen() {
        assertEquals(200f, phoneMapLiveChipsTopPx(restingTopPx = 200f, lowestOverlayBottomPx = null, gapPx = 16f))
    }

    @Test
    fun chipsMoveBelowATopCardThatReachesThem() {
        assertEquals(516f, phoneMapLiveChipsTopPx(restingTopPx = 200f, lowestOverlayBottomPx = 500f, gapPx = 16f))
    }

    @Test
    fun aShortCardAboveTheChipsDoesNotMoveThem() {
        assertEquals(200f, phoneMapLiveChipsTopPx(restingTopPx = 200f, lowestOverlayBottomPx = 120f, gapPx = 16f))
    }

    @Test
    fun theLowestOpenCardWinsAndClosedCardsStopCounting() {
        val overlays = PhoneMapTopOverlays()
        val notice = Any()
        val place = Any()

        overlays.report(notice, 180f)
        overlays.report(place, 420f)
        assertEquals(420f, overlays.lowestBottomPx)

        overlays.clear(place)
        assertEquals(180f, overlays.lowestBottomPx)

        overlays.clear(notice)
        assertNull(overlays.lowestBottomPx)
    }
}
