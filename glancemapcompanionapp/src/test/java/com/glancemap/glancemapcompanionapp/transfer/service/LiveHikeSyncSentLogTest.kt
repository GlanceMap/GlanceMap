package com.glancemap.glancemapcompanionapp.transfer.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveHikeSyncSentLogTest {
    @Test
    fun theSameSettingSentMomentsAgoIsNotRepeated() {
        val log = LiveHikeSyncSentLog(repeatAfterMillis = 5_000L)
        assertFalse(log.isRecent("watch", setting = true, nowElapsedMillis = 1_000L))

        log.record("watch", setting = true, nowElapsedMillis = 1_000L)

        assertTrue(log.isRecent("watch", setting = true, nowElapsedMillis = 1_028L))
    }

    @Test
    fun anotherValueAnotherWatchOrALaterSyncStillSends() {
        val log = LiveHikeSyncSentLog(repeatAfterMillis = 5_000L)
        log.record("watch", setting = true, nowElapsedMillis = 1_000L)

        assertFalse(log.isRecent("watch", setting = false, nowElapsedMillis = 1_100L))
        assertFalse(log.isRecent("other", setting = true, nowElapsedMillis = 1_100L))
        assertFalse(log.isRecent("watch", setting = true, nowElapsedMillis = 6_000L))
    }

    @Test
    fun aClockGoingBackDoesNotHideASend() {
        val log = LiveHikeSyncSentLog(repeatAfterMillis = 5_000L)
        log.record("watch", setting = true, nowElapsedMillis = 10_000L)

        assertFalse(log.isRecent("watch", setting = true, nowElapsedMillis = 9_000L))
    }
}
