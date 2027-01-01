package com.glancemap.glancemapcompanionapp.transfer.strategy

import org.junit.Assert.assertEquals
import org.junit.Test

class HttpTransferProgressTextTest {
    private val mib = 1024L * 1024L

    @Test
    fun `bytes are formatted in binary units`() {
        assertEquals("512 B", formatBytes(512L))
        assertEquals("2 KiB", formatBytes(2048L))
        assertEquals("1.50 MiB", formatBytes(mib + mib / 2))
        assertEquals("2.00 GiB", formatBytes(2048L * mib))
        assertEquals("-5 B", formatBytes(-5L))
    }

    @Test
    fun `milestones fall on the next 32 MiB boundary`() {
        assertEquals(32L * mib, nextMilestoneAfter(0L))
        assertEquals(32L * mib, nextMilestoneAfter(-1L))
        assertEquals(32L * mib, nextMilestoneAfter(1L))
        assertEquals(64L * mib, nextMilestoneAfter(32L * mib))
        assertEquals(160L * mib, nextMilestoneAfter(130L * mib))
    }

    @Test
    fun `milestone text shows a percentage only for a known size`() {
        assertEquals("32.00 MiB / 128.00 MiB (25.0%)", buildMilestoneText(32L * mib, 128L * mib))
        assertEquals("32.00 MiB", buildMilestoneText(32L * mib, 0L))
    }

    @Test
    fun `reconnect wait text keeps the bytes sent so far`() {
        assertEquals(
            "Waiting for watch reconnect…\nHTTP: 64.00 MiB / 128.00 MiB",
            buildReconnectWaitText(64L * mib, 128L * mib),
        )
        assertEquals("Waiting for watch reconnect…\nHTTP: 64.00 MiB", buildReconnectWaitText(64L * mib, 0L))
    }

    @Test
    fun `finalization text says verifying only for a resumed download`() {
        assertEquals("HTTP: 128.00 MiB / 128.00 MiB", formatFinalizationText(128L * mib, 128L * mib, 0L))
        assertEquals(
            "Verifying…\nHTTP: 128.00 MiB / 128.00 MiB",
            formatFinalizationText(128L * mib, 128L * mib, 64L * mib),
        )
    }
}
