package com.glancemap.glancemapcompanionapp.transfer.service.internal

import com.glancemap.glancemapcompanionapp.power.PhoneWorkLocks
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchTransferPauseGateTest {
    private val locks =
        object : PhoneWorkLocks {
            var held = false

            override fun acquire() {
                held = true
            }

            override fun release() {
                held = false
            }
        }

    @Test
    fun aPausedBatchLetsThePhoneSleepUntilItResumes() =
        runTest {
            val gate = BatchTransferPauseGate()
            gate.holdWhileWorking(locks)
            assertTrue(locks.held)

            gate.setPaused(true)
            var continued = false
            val transfer =
                launch {
                    gate.awaitWhilePaused()
                    continued = true
                }
            runCurrent()

            assertFalse(locks.held)
            assertFalse(continued)

            gate.setPaused(false)
            transfer.join()

            assertTrue(locks.held)
            assertTrue(continued)
        }

    @Test
    fun aFinishedBatchHoldsNothing() {
        val gate = BatchTransferPauseGate()
        gate.holdWhileWorking(locks)

        gate.releaseLocks()
        assertFalse(locks.held)

        gate.setPaused(true)
        gate.setPaused(false)
        assertFalse(locks.held)
    }
}
