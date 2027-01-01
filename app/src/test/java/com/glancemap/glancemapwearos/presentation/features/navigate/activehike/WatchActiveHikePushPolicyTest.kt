package com.glancemap.glancemapwearos.presentation.features.navigate.activehike

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchActiveHikePushPolicyTest {
    @Test
    fun aChangeIsSentEvenWhenThePhoneNeverAsked() {
        assertTrue(push(stateChanged = true, lastSent = 99_000L, lastRequest = null))
        assertTrue(push(stateChanged = true, idle = true, lastSent = 99_000L, lastRequest = null))
    }

    @Test
    fun valuesAreOnlyRefreshedWhileThePhoneIsAsking() {
        assertFalse(push(lastSent = 10_000L, lastRequest = null))
        assertFalse(push(lastSent = 10_000L, lastRequest = 69_000L))
        assertTrue(push(lastSent = 95_000L, lastRequest = 71_000L))
        assertFalse(push(lastSent = 96_000L, lastRequest = 99_000L))
        assertFalse(push(idle = true, lastSent = 10_000L, lastRequest = 99_000L))
    }

    private fun push(
        stateChanged: Boolean = false,
        idle: Boolean = false,
        lastSent: Long?,
        lastRequest: Long?,
    ): Boolean =
        shouldPushActiveHike(
            stateChanged = stateChanged,
            idle = idle,
            nowElapsedMillis = 100_000L,
            lastSentElapsedMillis = lastSent,
            lastPhoneRequestElapsedMillis = lastRequest,
        )
}
