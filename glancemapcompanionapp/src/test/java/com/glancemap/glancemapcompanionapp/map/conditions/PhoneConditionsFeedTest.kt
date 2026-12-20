package com.glancemap.glancemapcompanionapp.map.conditions

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneConditionsFeedTest {
    private var clock = 5_000L
    private var requests = 0

    @Test
    fun aSuccessWaitsForTheNormalRefresh() =
        runTest {
            val feed = feed { "first" }
            feed.refreshIfDue()
            feed.refreshIfDue()
            assertEquals(1, requests)
            assertEquals(120_000L, feed.millisUntilDue)
            clock += 120_000L
            feed.refreshIfDue()
            assertEquals(2, requests)
        }

    @Test
    fun aFailureKeepsTheLastAnswerAndRetriesAfterAMinute() =
        runTest {
            var answer: String? = "first"
            val feed = feed { answer }
            feed.refreshIfDue()
            answer = null
            clock += 120_000L
            feed.refreshIfDue()
            assertTrue(feed.failed)
            assertEquals("first", feed.latest)
            assertEquals(60_000L, feed.millisUntilDue)
            clock += 59_999L
            feed.refreshIfDue()
            assertEquals(2, requests)
            clock += 1L
            answer = "second"
            feed.refreshIfDue()
            assertFalse(feed.failed)
            assertEquals("second", feed.latest)
        }

    @Test
    fun anInterruptedRequestIsDueAtOnce() =
        runTest {
            val answer = CompletableDeferred<String>()
            val feed = feed { answer.await() }
            val job = launch { feed.refreshIfDue() }
            runCurrent()
            job.cancelAndJoin()
            assertEquals(1, requests)
            assertNull(feed.latest)
            assertFalse(feed.failed)
            assertEquals(0L, feed.millisUntilDue)
            answer.complete("first")
            feed.refreshIfDue()
            assertEquals(2, requests)
            assertEquals("first", feed.latest)
        }

    private fun feed(answer: suspend () -> String?) =
        PhoneConditionsFeed(refreshMillis = 120_000L, elapsedMillis = { clock }) {
            requests += 1
            answer()
        }
}
