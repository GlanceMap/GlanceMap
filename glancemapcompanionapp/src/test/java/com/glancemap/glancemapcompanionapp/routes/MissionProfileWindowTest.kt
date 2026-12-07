package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionProfileWindowTest {
    private val total = 100_000.0

    @Test
    fun zoomingInKeepsTheFocusUnderTheFingers() {
        val zoomed = MissionProfileWindow.whole(total).zoomedBy(4.0, focusMeters = 50_000.0, totalMeters = total)

        assertEquals(25_000.0, zoomed.lengthMeters, 0.001)
        assertEquals(0.5, zoomed.fractionOf(50_000.0), 0.001)
        assertTrue(zoomed.isZoomed(total))
    }

    @Test
    fun zoomStopsAtTwoKilometresAndAtTheWholeTrip() {
        val deep = MissionProfileWindow.whole(total).zoomedBy(1_000.0, 50_000.0, total)
        assertEquals(2_000.0, deep.lengthMeters, 0.001)

        val out = deep.zoomedBy(0.0001, 50_000.0, total)
        assertEquals(MissionProfileWindow.whole(total), out)
        assertFalse(out.isZoomed(total))
    }

    @Test
    fun zoomNearAnEndStaysInsideTheTrip() {
        val zoomed = MissionProfileWindow.whole(total).zoomedBy(4.0, focusMeters = total, totalMeters = total)

        assertEquals(total, zoomed.endMeters, 0.001)
    }

    @Test
    fun panningStopsAtBothEnds() {
        val window = MissionProfileWindow(40_000.0, 10_000.0)

        assertEquals(0.0, window.pannedBy(-80_000.0, total).startMeters, 0.0)
        assertEquals(90_000.0, window.pannedBy(80_000.0, total).startMeters, 0.0)
        assertEquals(45_000.0, window.pannedBy(5_000.0, total).startMeters, 0.0)
    }

    @Test
    fun aPickedDaySlidesIntoViewAtTheSameZoom() {
        val window = MissionProfileWindow(0.0, 10_000.0)

        assertEquals(window, window.showing(2_000.0, 8_000.0, total))
        assertEquals(20_000.0, window.showing(25_000.0, 30_000.0, total).startMeters, 0.0)
        // A day wider than the window is centred.
        assertEquals(45_000.0, window.showing(40_000.0, 60_000.0, total).startMeters, 0.0)
    }

    @Test
    fun tapsMapAcrossTheVisibleStretch() {
        val window = MissionProfileWindow(20_000.0, 10_000.0)

        assertEquals(20_000.0, window.metersAt(0f), 0.0)
        assertEquals(25_000.0, window.metersAt(0.5f), 0.0)
        assertEquals(30_000.0, window.metersAt(2f), 0.0)
    }

    @Test
    fun aCustomMinimumLimitsTheZoomInstead() {
        val deep = MissionProfileWindow.whole(total, minimumLength = 600.0).zoomedBy(1_000.0, 50_000.0, total)
        assertEquals(600.0, deep.lengthMeters, 0.001)
        assertEquals(600.0, deep.pannedBy(10_000.0, total).lengthMeters, 0.001)
    }
}
