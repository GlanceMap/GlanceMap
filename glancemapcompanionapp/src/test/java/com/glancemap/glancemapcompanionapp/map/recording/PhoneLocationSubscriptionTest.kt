package com.glancemap.glancemapcompanionapp.map.recording

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fixes are their measurement times. */
class PhoneLocationSubscriptionTest {
    private var now = 100_000L
    private val delivered = mutableListOf<Pair<PhoneLocationDelivery, List<Long>>>()
    private val connections = mutableListOf<PhoneLocationSubscription.Connection<Long>>()
    private var unregistered = 0
    private var denied = false
    private val subscription =
        PhoneLocationSubscription<Long>(
            fixElapsedMillis = { it },
            nowElapsedMillis = { now },
            onFixes = { delivery, fixes -> delivered += delivery to fixes },
            register = { _, connection ->
                if (denied) throw SecurityException()
                connections += connection
                val unregister = { unregistered += 1 }
                unregister
            },
        )

    @Test
    fun anUnchangedRequestIsKeptUnderTheNewGeneration() {
        assertTrue(update(generation = 1L))
        now += 3_000L

        assertFalse(update(generation = 2L))
        connections.single().offer(listOf(now + 1L))

        assertEquals(0, unregistered)
        assertEquals(listOf(delivery(2L) to listOf(now + 1L)), delivered)
    }

    @Test
    fun fixesMeasuredBeforeAKeptChangeGoToGuidanceOnly() {
        update(generation = 1L, recordingIntervalMillis = Long.MAX_VALUE)
        now += 3_000L
        update(generation = 2L)

        connections.single().offer(listOf(now - 1L, now, now + 3_000L))

        assertEquals(
            listOf(
                delivery(2L, recordingIntervalMillis = Long.MAX_VALUE) to listOf(now - 1L),
                delivery(2L) to listOf(now, now + 3_000L),
            ),
            delivered,
        )
    }

    @Test
    fun aChangedRequestAQuietOneOrNoGuidanceRegistersAgain() {
        update(generation = 1L)
        assertTrue(update(generation = 2L, intervalMillis = 5_000L))
        assertTrue(update(generation = 3L, intervalMillis = 5_000L, keepWithinMillis = null))
        now += KEEP_WITHIN
        assertFalse(update(generation = 4L, intervalMillis = 5_000L))
        now += 1L
        assertTrue(update(generation = 5L, intervalMillis = 5_000L))

        assertEquals(3, unregistered)
        // A replaced registration still delivers as its old generation, which the service drops.
        connections.first().offer(listOf(now))
        assertEquals(1L, delivered.single().first.generation)
    }

    @Test
    fun aRecentFixKeepsTheRegistration() {
        update(generation = 1L)
        now += 10_000L
        connections.single().offer(listOf(now))
        now += KEEP_WITHIN

        assertFalse(update(generation = 2L))
    }

    @Test
    fun disconnectingOrARefusedRequestLeavesNothingConnected() {
        update(generation = 1L)
        subscription.disconnect()
        subscription.disconnect()
        assertFalse(subscription.isConnected)
        assertFalse(subscription.isCurrent(connections.single()))
        assertEquals(1, unregistered)

        denied = true
        assertThrows(SecurityException::class.java) { update(generation = 2L) }
        assertFalse(subscription.isConnected)
    }

    private fun update(
        generation: Long,
        intervalMillis: Long = 3_000L,
        recordingIntervalMillis: Long = 3_000L,
        keepWithinMillis: Long? = KEEP_WITHIN,
    ) = subscription.update(
        PhoneLocationRequest(intervalMillis, batchDelayMillis = 0L),
        delivery(generation, recordingIntervalMillis),
        keepWithinMillis,
    )

    private fun delivery(
        generation: Long,
        recordingIntervalMillis: Long = 3_000L,
    ) = PhoneLocationDelivery(generation, recordingIntervalMillis, deliveryIntervalMillis = 3_000L)

    @Test
    fun theProviderDeliversNoSoonerThanRecordingWouldKeepTheFix() {
        listOf(5_000L, 3_000L, 1_000L).forEach { interval ->
            assertEquals(
                recordingAcceptIntervalMillis(interval).coerceAtLeast(1_000L),
                locationMinUpdateMillis(interval),
            )
        }
        assertEquals(4_500L, locationMinUpdateMillis(5_000L))
        assertEquals(2_500L, locationMinUpdateMillis(3_000L))
        assertEquals(1_000L, locationMinUpdateMillis(1_000L))
    }

    @Test
    fun recordingKeepsFixesFromHalfASecondBeforeTheIntervalButNeverUnder850Ms() {
        assertEquals(4_500L, recordingAcceptIntervalMillis(5_000L))
        assertEquals(9_500L, recordingAcceptIntervalMillis(10_000L))
        assertEquals(850L, recordingAcceptIntervalMillis(1_000L))
    }

    private companion object {
        const val KEEP_WITHIN = 12_000L
    }
}
