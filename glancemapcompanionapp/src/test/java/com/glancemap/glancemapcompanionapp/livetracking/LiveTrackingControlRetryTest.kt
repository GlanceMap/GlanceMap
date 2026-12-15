package com.glancemap.glancemapcompanionapp.livetracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LiveTrackingControlRetryTest {
    @Test
    fun retrySleepsWithoutPollingWhenThereIsNoPendingControl() =
        runTest {
            val signals = Channel<Unit>(Channel.CONFLATED)
            var pending = false
            var checks = 0
            var attempts = 0
            backgroundScope.launch {
                runLiveTrackingControlRetry(
                    signals,
                    30_000L,
                    hasPending = {
                        checks++
                        pending
                    },
                    retry = {
                        attempts++
                        pending = false
                    },
                )
            }
            signals.trySend(Unit)
            runCurrent()
            advanceTimeBy(90_000L)
            runCurrent()
            assertEquals(1, checks)
            pending = true
            signals.trySend(Unit)
            runCurrent()
            advanceTimeBy(30_000L)
            runCurrent()
            assertEquals(1, attempts)
            val checksAfterRetry = checks
            advanceTimeBy(90_000L)
            runCurrent()
            assertEquals(checksAfterRetry, checks)
        }

    @Test
    fun failedAttemptRetriesAndKeepsSignalsArrivingDuringAnAttempt() =
        runTest {
            val signals = Channel<Unit>(Channel.CONFLATED)
            var pending = true
            var attempts = 0
            var failures = 0
            backgroundScope.launch {
                runLiveTrackingControlRetry(
                    signals,
                    30_000L,
                    hasPending = { pending },
                    retry = {
                        attempts++
                        if (attempts == 1) {
                            signals.trySend(Unit)
                            error("temporary failure")
                        }
                        pending = false
                    },
                    onFailure = { failures++ },
                )
            }
            signals.trySend(Unit)
            runCurrent()
            advanceTimeBy(60_000L)
            runCurrent()
            assertEquals(2, attempts)
            assertEquals(1, failures)
        }

    @Test
    fun deliveredControlIsNotRetriedAfterTheDelay() =
        runTest {
            val signals = Channel<Unit>(Channel.CONFLATED)
            var pending = true
            var attempts = 0
            backgroundScope.launch {
                runLiveTrackingControlRetry(
                    signals,
                    30_000L,
                    hasPending = { pending },
                    retry = { attempts++ },
                )
            }
            signals.trySend(Unit)
            runCurrent()
            pending = false
            advanceTimeBy(30_000L)
            runCurrent()
            assertEquals(0, attempts)
        }
}
