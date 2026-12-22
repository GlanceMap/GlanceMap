package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderThread
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneMapLibreMarkerReaderTest {
    private var now = 1_000L
    private var busy = false
    private val waiting = mutableListOf<Runnable>()
    private val renderThread = PhoneMapLibreRenderThread { if (busy) waiting += it else it.run() }
    private val reader = PhoneMapLibreMarkerReader(renderThread, nowMs = { now })

    private fun read() = reader.read(style = null, mapBearing = 10f, animationEnabled = false)

    @Test
    fun readsTheMarkerOnceTheRenderThreadAnswered() =
        runTest {
            reader.checkRenderThread()

            val marker = read()

            assertEquals("source_unavailable", marker.observedVia)
            assertEquals(1_000L, marker.sampleElapsedMs)
        }

    @Test
    fun keepsTheLastReadingWithItsAgeWhileTheRenderThreadIsBusy() =
        runTest {
            reader.checkRenderThread()
            val before = read()
            busy = true
            now = 11_000L

            reader.checkRenderThread()

            assertSame(before, read())
            assertEquals(1_000L, before.sampleElapsedMs)
        }

    @Test
    fun readsAgainOnceTheRenderThreadIsFree() =
        runTest {
            busy = true
            reader.checkRenderThread()
            busy = false
            waiting.forEach(Runnable::run)
            now = 11_000L

            reader.checkRenderThread()

            assertEquals(11_000L, read().sampleElapsedMs)
        }

    @Test
    fun reportsABusyRendererBeforeAnyReading() =
        runTest {
            busy = true
            reader.checkRenderThread()

            assertEquals("render_busy", read().observedVia)
            assertNull(read().sampleElapsedMs)
        }

    @Test
    fun readsNothingWithoutAMapView() =
        runTest {
            val reader = PhoneMapLibreMarkerReader(renderThread = null)
            reader.checkRenderThread()

            assertEquals("render_busy", reader.read(null, 10f, false).observedVia)
        }
}
