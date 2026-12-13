package com.glancemap.glancemapcompanionapp.transfer

import com.glancemap.shared.transfer.WatchActivityListResult
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchActivitySyncClientTest {
    @Test
    fun `a reply the phone cannot read says so with its size`() {
        assertEquals("undecodable_reply bytes=12", ignoredListReplyReason(decoded = null, bytes = 12))
    }

    @Test
    fun `a readable reply to another request is told apart`() {
        assertEquals(
            "other_request",
            ignoredListReplyReason(WatchActivityListResult("old", emptyList()), bytes = 40),
        )
    }

    @Test
    fun `a timeout names what arrived, or that nothing did`() {
        assertEquals(
            "list reply watch=76afc71d timeout reason=no_reply waitedMs=20000",
            listTimeoutMessage("76afc71d", ignoredReply = null),
        )
        assertEquals(
            "list reply watch=76afc71d timeout reason=other_request waitedMs=20000",
            listTimeoutMessage("76afc71d", ignoredReply = "other_request"),
        )
    }
}
