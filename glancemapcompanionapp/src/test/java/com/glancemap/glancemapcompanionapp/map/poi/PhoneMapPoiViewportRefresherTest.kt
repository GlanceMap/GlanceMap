package com.glancemap.glancemapcompanionapp.map.poi

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapPoiViewportRefresherTest {
    private val started = mutableListOf<PhoneMapViewport>()
    private val finished = mutableListOf<PhoneMapViewport>()

    @Test
    fun aMapThatStopsIsReadOnceAfterThePause() =
        runTest {
            val refresher = refresher(readMillis = 0)
            refresher.moveTo(shifted(0.0))
            advanceTimeBy(100)
            refresher.moveTo(shifted(0.3))
            advanceUntilIdle()

            assertEquals(listOf(shifted(0.3)), finished)
        }

    /** The capture that led to this: ten moves a second and reads of 0.7 s, none of which ever finished. */
    @Test
    fun aMapThatKeepsFollowingStillGetsItsPois() =
        runTest {
            val refresher = refresher(readMillis = 700)
            repeat(100) { step ->
                refresher.moveTo(shifted(step * 0.01))
                advanceTimeBy(100)
            }

            assertTrue("finished ${finished.size}", finished.size in 4..10)
            assertEquals("no read was thrown away", 0, started.size - finished.size - runningReads())
        }

    @Test
    fun jitterAroundOnePlaceDoesNotReadAgain() =
        runTest {
            val refresher = refresher(readMillis = 50)
            refresher.moveTo(shifted(0.0))
            advanceTimeBy(1_500)
            repeat(200) { step ->
                refresher.moveTo(shifted(if (step % 2 == 0) 0.001 else 0.002))
                advanceTimeBy(100)
            }

            assertEquals(listOf(shifted(0.0)), started)
        }

    @Test
    fun aSmallMoveIsReadOnceTheMapRests() =
        runTest {
            val refresher = refresher(readMillis = 50)
            refresher.moveTo(shifted(0.0))
            advanceUntilIdle()
            refresher.moveTo(shifted(0.02))
            advanceUntilIdle()

            assertEquals(listOf(shifted(0.0), shifted(0.02)), finished)
        }

    @Test
    fun aMapMovedToAnotherAreaDropsTheRunningRead() =
        runTest {
            val refresher = refresher(readMillis = 5_000)
            refresher.moveTo(shifted(0.0))
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(listOf(shifted(0.0)), started)

            refresher.moveTo(shifted(3.0))
            advanceUntilIdle()

            assertEquals(listOf(shifted(3.0)), finished)
        }

    @Test
    fun changedChoicesReadTheSameAreaAgainAndCancelStopsIt() =
        runTest {
            val refresher = refresher(readMillis = 50)
            refresher.moveTo(shifted(0.0))
            advanceUntilIdle()
            refresher.restart(shifted(0.0))
            advanceUntilIdle()
            assertEquals(2, finished.size)

            refresher.restart(shifted(0.0))
            refresher.cancel()
            advanceUntilIdle()
            assertEquals(2, finished.size)

            // After a cancel the same area counts as not read.
            refresher.moveTo(shifted(0.0))
            advanceUntilIdle()
            assertEquals(3, finished.size)
        }

    @Test
    fun aReadThatEndsWithoutAResultDoesNotBlockTheNextMove() =
        runTest {
            val refresher =
                PhoneMapPoiViewportRefresher(this) { viewport ->
                    started += viewport
                    if (started.size == 1) throw CancellationException("interrupted")
                    finished += viewport
                }
            refresher.moveTo(shifted(0.0))
            advanceUntilIdle()
            refresher.moveTo(shifted(0.01))
            advanceUntilIdle()

            assertEquals(listOf(shifted(0.01)), finished)
        }

    @Test
    fun theChangeIsMeasuredAgainstTheReadArea() {
        val read = shifted(0.0)
        assertEquals(PhoneMapPoiViewportChange.NONE, phoneMapPoiViewportChange(read, read))
        assertEquals(PhoneMapPoiViewportChange.SMALL, phoneMapPoiViewportChange(read, shifted(0.04)))
        assertEquals(PhoneMapPoiViewportChange.MOVED, phoneMapPoiViewportChange(read, shifted(0.2)))
        assertEquals(PhoneMapPoiViewportChange.FAR, phoneMapPoiViewportChange(read, shifted(0.6)))
        // Zoom 10 starts showing every POI, so the same area needs a new read.
        assertEquals(
            PhoneMapPoiViewportChange.FAR,
            phoneMapPoiViewportChange(read.copy(zoom = 9.9), read.copy(zoom = 10.0)),
        )
    }

    private fun runningReads() = if (started.size > finished.size) 1 else 0

    /** A one-degree area moved east by [share] of its width. */
    private fun shifted(share: Double) = PhoneMapViewport(45.0, 46.0, 6.0 + share, 7.0 + share, zoom = 14.0)

    private fun TestScope.refresher(readMillis: Long) =
        PhoneMapPoiViewportRefresher(this) { viewport ->
            started += viewport
            delay(readMillis)
            finished += viewport
        }
}
