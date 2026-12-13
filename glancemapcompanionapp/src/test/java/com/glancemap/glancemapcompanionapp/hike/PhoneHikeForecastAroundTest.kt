package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class PhoneHikeForecastAroundTest {
    private val zone = ZoneOffset.UTC
    private val departure = Instant.parse("2026-12-12T08:00:00Z")
    private val total = 6 * 3_600.0

    @Test
    fun zoomingOutReachesTheForecastAroundTheWalkAndKeepsTheCursorOnIt() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        var cursor = 0.0
        zoom.onInspect = { cursor = it }
        zoom.setAxis(-8 * 3_600.0..total + 24 * 3_600.0)

        assertEquals(0.0, zoom.window.startMeters, 0.001)
        assertEquals(total, zoom.window.lengthMeters, 0.001)
        // The whole walk is the default view, even with the forecast around it loaded.
        assertFalse(zoom.isZoomed)
        assertTrue(zoom.canZoomOut)
        zoom.zoomBy(1.0 / 8.0, cursorSeconds = total / 2)
        assertTrue(zoom.window.startMeters < 0.0)
        assertTrue(zoom.window.endMeters > total)
        assertTrue(zoom.isZoomed)
        assertFalse(zoom.canZoomOut)

        zoom.scrubStart(0.99f)
        assertEquals(total, cursor, 0.001)
        zoom.scrubEnd()
    }

    @Test
    fun aShorterAxisKeepsTheViewInsideIt() {
        val zoom = PhoneHikeGraphZoom(axis(total))
        zoom.setAxis(-8 * 3_600.0..total + 24 * 3_600.0)
        zoom.zoomBy(1.0 / 100.0, cursorSeconds = 0.0)

        zoom.setAxis(0.0..total)

        assertEquals(0.0, zoom.window.startMeters, 0.001)
        assertEquals(total, zoom.window.lengthMeters, 0.001)
    }

    @Test
    fun thinnedMarksStayOnRoundHoursThenOneADayAtNoon() {
        val hours = marks(hours = 24)
        val thinned = phoneHikeThinnedMarks(hours, zone)
        assertEquals(listOf(0, 4, 8, 12, 16, 20), thinned.map { it.instant.atZone(zone).hour })
        assertTrue(thinned.none { it.dayLabel })

        val days = phoneHikeThinnedMarks(marks(hours = 24 * 6), zone)
        assertTrue(days.all { it.dayLabel && it.instant.atZone(zone).hour == 12 })
        assertEquals(6, days.size)
    }

    private fun marks(hours: Int): List<PhoneHikeHourMark> {
        val midnight = Instant.parse("2026-12-12T00:00:00Z")
        return (0 until hours).map { hour ->
            val instant = midnight.plusSeconds(hour * 3_600L)
            PhoneHikeHourMark((instant.epochSecond - departure.epochSecond).toDouble(), instant, null, null, false)
        }
    }

    /** One metre a second, so distances on the axis read as the planned seconds. */
    private fun axis(seconds: Double) = PhoneHikeGraphAxis.linear(seconds, seconds)
}
