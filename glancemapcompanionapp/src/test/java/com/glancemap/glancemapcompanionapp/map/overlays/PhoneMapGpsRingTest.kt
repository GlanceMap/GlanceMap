package com.glancemap.glancemapcompanionapp.map.overlays

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapGpsRingTest {
    private fun input(
        fixAt: Long? = 100_000L,
        accuracy: Float? = 5f,
        interval: Long = 2_000L,
        locationOff: Boolean = false,
        permission: Boolean = true,
    ) = PhoneGpsRingInput(locationOff, permission, fixAt, accuracy, interval)

    @Test
    fun staleThresholdMatchesWatchIndicatorFormula() {
        assertEquals(3_000L, phoneGpsIndicatorStaleThresholdMillis(2_000L))
        assertEquals(3_000L, phoneGpsIndicatorStaleThresholdMillis(1_000L))
        assertEquals(15_000L, phoneGpsIndicatorStaleThresholdMillis(10_000L))
        assertEquals(3_000L, phoneGpsIndicatorStaleThresholdMillis(0L))
    }

    @Test
    fun freshAccurateFixShowsNoRing() {
        val raw = resolvePhoneGpsRawState(input(), nowElapsedRealtimeMillis = 102_000L)
        assertEquals(PhoneGpsRawState.GOOD, raw)
        assertEquals(PhoneGpsRingState.GOOD, resolvePhoneGpsRingState(raw, 0L, 102_000L))
    }

    @Test
    fun freshFixWorseThanTwelveMetresIsCautionAtOnce() {
        val raw = resolvePhoneGpsRawState(input(accuracy = 14f), nowElapsedRealtimeMillis = 101_000L)
        assertEquals(PhoneGpsRawState.POOR, raw)
        assertTrue(isPhoneGpsRawStateAbnormal(raw))
        assertEquals(PhoneGpsRingState.CAUTION, resolvePhoneGpsRingState(raw, 101_000L, 101_000L))
    }

    @Test
    fun lateFixSearchesThenEscalatesLikeTheWatch() {
        val raw = resolvePhoneGpsRawState(input(), nowElapsedRealtimeMillis = 103_001L)
        assertEquals(PhoneGpsRawState.SEARCHING, raw)
        val since = 103_001L
        assertEquals(PhoneGpsRingState.SEARCHING, resolvePhoneGpsRingState(raw, since, since + 11_999L))
        assertEquals(PhoneGpsRingState.CAUTION, resolvePhoneGpsRingState(raw, since, since + 12_000L))
        assertEquals(PhoneGpsRingState.CAUTION, resolvePhoneGpsRingState(raw, since, since + 29_999L))
        assertEquals(PhoneGpsRingState.LOST, resolvePhoneGpsRingState(raw, since, since + 30_000L))
    }

    @Test
    fun noFixOrUnknownAccuracySearches() {
        assertEquals(PhoneGpsRawState.SEARCHING, resolvePhoneGpsRawState(input(fixAt = null), 1L))
        assertEquals(PhoneGpsRawState.SEARCHING, resolvePhoneGpsRawState(input(accuracy = Float.NaN), 100_500L))
    }

    @Test
    fun locationOffShowsNoRingAndMissingPermissionIsUnavailable() {
        assertEquals(PhoneGpsRawState.GOOD, resolvePhoneGpsRawState(input(fixAt = null, locationOff = true), 1L))
        val raw = resolvePhoneGpsRawState(input(permission = false), 100_500L)
        assertEquals(PhoneGpsRawState.UNAVAILABLE, raw)
        assertFalse(isPhoneGpsRawStateAbnormal(raw))
        assertEquals(PhoneGpsRingState.UNAVAILABLE, resolvePhoneGpsRingState(raw, 0L, 100_500L))
    }

    @Test
    fun nextChangeIsTheEarliestUpcomingBoundary() {
        assertEquals(103_001L, nextPhoneGpsRingChangeAtMillis(input(), 0L, 101_000L))
        assertEquals(115_001L, nextPhoneGpsRingChangeAtMillis(input(), 103_001L, 104_000L))
        assertEquals(133_001L, nextPhoneGpsRingChangeAtMillis(input(), 103_001L, 116_000L))
        assertNull(nextPhoneGpsRingChangeAtMillis(input(), 103_001L, 134_000L))
        assertNull(nextPhoneGpsRingChangeAtMillis(input(locationOff = true), 0L, 1L))
    }
}
