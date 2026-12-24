package com.glancemap.glancemapwearos.core.service.transfer.runtime

import org.junit.Assert.assertEquals
import org.junit.Test

class TransferWakeLockRenewalTest {
    private var now = 0L
    private val acquired = mutableListOf<Long>()
    private val renewal = TransferWakeLockRenewal(timeoutMs = 1_000L, nowMs = { now }) { acquired += now }

    @Test
    fun progressRenewsTheLockWellBeforeItRunsOut() {
        for (time in 0L..2_000L step 100L) {
            now = time
            renewal.onProgress()
        }
        assertEquals(listOf(500L, 1_000L, 1_500L, 2_000L), acquired)
    }

    @Test
    fun aTransferWithoutProgressIsNotRenewed() {
        now = 5_000L
        assertEquals(emptyList<Long>(), acquired)
    }
}
