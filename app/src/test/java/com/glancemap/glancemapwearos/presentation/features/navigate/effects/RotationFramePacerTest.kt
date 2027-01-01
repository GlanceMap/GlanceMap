package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RotationFramePacerTest {
    private val pacer = RotationFramePacer()

    @Test
    fun everyFrameRunsUntilNothingTurnedForAWhile() =
        runTest {
            repeat(RotationFramePacer.STILL_FRAMES_BEFORE_REST - 1) {
                pacer.onFrame()
                assertFalse(pacer.restWhileStill())
            }
            pacer.onFrame()
            pacer.onTurned()
            assertFalse(pacer.restWhileStill())
            assertEquals(0L, currentTime)
        }

    @Test
    fun aRestEndsWithTheNextCompassState() =
        runTest {
            standStill()
            launch {
                delay(20)
                pacer.onCompassState()
            }
            assertTrue(pacer.restWhileStill())
            assertEquals(20L, currentTime)
        }

    @Test
    fun aRestWithoutCompassStatesIsShort() =
        runTest {
            standStill()
            assertTrue(pacer.restWhileStill())
            assertEquals(RotationFramePacer.MAX_REST_MS, currentTime)
        }

    @Test
    fun aStateThatArrivedDuringTheLastFrameIsNotLost() =
        runTest {
            standStill()
            pacer.onCompassState()
            assertTrue(pacer.restWhileStill())
            assertEquals(0L, currentTime)
        }

    private fun standStill() = repeat(RotationFramePacer.STILL_FRAMES_BEFORE_REST) { pacer.onFrame() }
}
