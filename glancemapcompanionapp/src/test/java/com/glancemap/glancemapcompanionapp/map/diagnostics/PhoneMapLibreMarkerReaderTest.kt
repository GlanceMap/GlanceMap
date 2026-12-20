package com.glancemap.glancemapcompanionapp.map.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneMapLibreMarkerReaderTest {
    private var now = 1_000L
    private val reader = PhoneMapLibreMarkerReader(nowMs = { now })

    @Test
    fun readsTheMarkerWhileNoFrameIsBeingDrawn() {
        val marker = reader.read(style = null, mapBearing = 10f, animationEnabled = false)

        assertEquals("source_unavailable", marker.observedVia)
        assertEquals(1_000L, marker.sampleElapsedMs)
    }

    @Test
    fun keepsTheLastReadingWithItsAgeWhileAFrameIsBeingDrawn() {
        val before = reader.read(style = null, mapBearing = 10f, animationEnabled = false)
        reader.onFrameStarted()
        now = 11_000L

        val during = reader.read(style = null, mapBearing = 20f, animationEnabled = false)

        assertSame(before, during)
        assertEquals(1_000L, during.sampleElapsedMs)
    }

    @Test
    fun readsAgainOnceTheFrameIsFinished() {
        reader.read(style = null, mapBearing = 10f, animationEnabled = false)
        reader.onFrameStarted()
        now = 11_000L
        reader.onFrameFinished()

        assertEquals(11_000L, reader.read(style = null, mapBearing = 10f, animationEnabled = false).sampleElapsedMs)
    }

    @Test
    fun reportsABusyRendererBeforeAnyReading() {
        reader.onFrameStarted()

        val marker = reader.read(style = null, mapBearing = 10f, animationEnabled = false)

        assertEquals("render_busy", marker.observedVia)
        assertEquals(null, marker.sampleElapsedMs)
    }
}
