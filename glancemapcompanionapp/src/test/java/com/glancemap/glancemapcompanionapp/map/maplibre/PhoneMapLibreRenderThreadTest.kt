package com.glancemap.glancemapcompanionapp.map.maplibre

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLibreRenderThreadTest {
    private val posted = mutableListOf<Runnable>()

    @Test
    fun isIdleOnceTheThreadAnswers() =
        runTest {
            assertTrue(PhoneMapLibreRenderThread { it.run() }.awaitIdle(100L))
        }

    @Test
    fun asksABusyThreadOnlyOnce() =
        runTest {
            val thread = PhoneMapLibreRenderThread { posted += it }

            repeat(3) { assertFalse(thread.awaitIdle(100L)) }

            assertEquals(1, posted.size)
        }

    @Test
    fun asksAgainAfterAnAnswer() =
        runTest {
            val thread = PhoneMapLibreRenderThread { posted += it }
            thread.awaitIdle(100L)
            posted.single().run()

            assertFalse(thread.awaitIdle(100L))
            assertEquals(2, posted.size)
        }

    @Test
    fun aDestroyedMapViewIsNeverIdle() =
        runTest {
            assertFalse(PhoneMapLibreRenderThread { error("destroyed") }.awaitIdle(100L))
        }
}
