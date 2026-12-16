package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeGraphZoomTest {
    private val total = 6 * 3_600.0

    @Test
    fun aSlideKeepsTheCursorUnderTheFinger() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        var cursor = -1.0
        zoom.onInspect = { cursor = it }

        zoom.scrubStart(0.5f)
        assertEquals(total / 2, cursor, 0.001)

        zoom.scrubBy(0.25f, fingerFraction = 0.75f)
        assertEquals(zoom.secondsAt(0.75f), cursor, 0.001)
        zoom.scrubBy(-0.5f, fingerFraction = 0.25f)
        assertEquals(zoom.secondsAt(0.25f), cursor, 0.001)
    }

    @Test
    fun aSlideOnAZoomedGraphFollowsTheFingerAtThatZoom() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        var cursor = -1.0
        zoom.onInspect = { cursor = it }
        zoom.zoomBy(4.0, cursorSeconds = total / 2)
        val window = zoom.window

        zoom.scrubStart(0.5f)
        zoom.scrubBy(0.2f, fingerFraction = 0.7f)

        assertEquals(window, zoom.window)
        assertEquals(zoom.secondsAt(0.7f), cursor, 0.001)
    }

    @Test
    fun holdingTheFingerAtTheEdgeCarriesTheCursorToTheEnd() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        var cursor = -1.0
        zoom.onInspect = { cursor = it }
        zoom.scrubStart(0.5f)
        zoom.scrubBy(0.45f, fingerFraction = 0.99f)
        val beforePush = cursor

        repeat(60) { zoom.edge.step(0.1) }

        assertTrue(cursor > beforePush)
        assertEquals(total, cursor, 0.001)
        zoom.scrubEnd()
        assertEquals(0f, zoom.edge.speed, 0f)
    }

    @Test
    fun zoomStopsAtTenMinutesAndFollowsTheCursor() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        repeat(20) { zoom.zoomBy(2.0, cursorSeconds = 3_600.0) }
        assertEquals(600.0, zoom.window.lengthMeters, 0.001)
        assertTrue(zoom.isVisible(3_600.0))

        zoom.reveal(5 * 3_600.0)
        assertTrue(zoom.isVisible(5 * 3_600.0))
        assertFalse(zoom.isVisible(3_600.0))
    }

    @Test
    fun onlyWalksLongerThanTheNarrowestWindowZoomAndThatIsTheScreenReadersRuleToo() {
        assertFalse(PhoneHikeGraphZoom(axis(500.0)).zoomable)
        val short = PhoneHikeGraphZoom(axis(1_200.0))
        assertTrue(short.zoomable)
        short.pinch(0.5f, 2.0)
        assertTrue(short.isZoomed)
        assertTrue(PhoneHikeGraphZoom(axis(total)).zoomable)
    }

    @Test
    fun aSecondFingerEndsTheSlideSoThePinchDoesNotMoveTheCursor() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        var cursor = -1.0
        zoom.onInspect = { cursor = it }
        zoom.scrubStart(0.5f)
        val before = cursor

        zoom.pinch(0.5f, 0.5)
        zoom.scrubBy(0.3f, fingerFraction = 0.8f)

        assertEquals(before, cursor, 0.0)
        assertEquals(0f, zoom.edge.speed, 0f)
    }

    @Test
    fun zoomedInCountsAsZoomedAndTheWholeWalkDoesNot() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        assertFalse(zoom.isZoomed)
        zoom.zoomBy(2.0, cursorSeconds = total / 2)
        assertTrue(zoom.isZoomed)
    }

    /** One metre a second, so distances on the axis read as the planned seconds. */
    private fun axis(seconds: Double) = PhoneHikeGraphAxis.linear(seconds, seconds)
}
