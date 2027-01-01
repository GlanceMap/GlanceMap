package com.glancemap.glancemapwearos.presentation.features.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OamDownloadForegroundServiceTimeoutTest {
    @Test
    fun `timeout during download claims a resumable pause`() {
        val gate = OamDownloadOperationGate()
        val session = gate.begin()
        val paused = runningPlan().copy(status = OamPersistedDownloadStatus.PAUSED)

        assertSame(session, gate.claimActive(OamDownloadOperationEnd.TIMEOUT))
        assertEquals(OamDownloadOperationEnd.TIMEOUT, gate.terminalEndFor(session))
        assertEquals(OamPersistedDownloadStatus.PAUSED, paused.status)
    }

    @Test
    fun `resume after timeout during extraction preserves existing position`() {
        val gate = OamDownloadOperationGate()
        val session = gate.begin()
        val paused = runningPlan(nextAreaIndex = 1).copy(status = OamPersistedDownloadStatus.PAUSED)

        gate.claimActive(OamDownloadOperationEnd.TIMEOUT)
        val resumed = resumedOrNewDownloadPlan(paused, paused.areaIds, paused.selection)

        assertEquals(OamDownloadOperationEnd.TIMEOUT, gate.terminalEndFor(session))
        assertEquals(OamPersistedDownloadStatus.RUNNING, resumed.status)
        assertEquals(1, resumed.nextAreaIndex)
    }

    @Test
    fun `timeout after completion does nothing`() {
        val gate = OamDownloadOperationGate()
        val session = gate.begin()

        assertSame(session, gate.claim(session, OamDownloadOperationEnd.COMPLETE))
        assertTrue(gate.finish(session))
        assertNull(gate.claimActive(OamDownloadOperationEnd.TIMEOUT))
    }

    @Test
    fun `timeout and user pause race has one terminal owner`() {
        val gate = OamDownloadOperationGate()
        val session = gate.begin()

        assertSame(session, gate.claimActive(OamDownloadOperationEnd.PAUSE))
        assertNull(gate.claimActive(OamDownloadOperationEnd.TIMEOUT))
        assertEquals(OamDownloadOperationEnd.PAUSE, gate.terminalEndFor(session))
    }

    @Test
    fun `timeout claims keepalive cleanup exactly once`() {
        val gate = OamDownloadOperationGate()
        val session = gate.begin()

        assertSame(session, gate.claimActive(OamDownloadOperationEnd.TIMEOUT))
        assertNull(gate.claimActive(OamDownloadOperationEnd.TIMEOUT))
    }

    @Test
    fun `timeout pauses the running operation even after an earlier one ended`() {
        val gate = OamDownloadOperationGate()
        val first = gate.begin()
        gate.claim(first, OamDownloadOperationEnd.PAUSE)
        gate.finish(first)
        val restarted = gate.begin()

        assertSame(restarted, gate.claimActive(OamDownloadOperationEnd.TIMEOUT))
        assertNull(gate.claim(first, OamDownloadOperationEnd.TIMEOUT))
    }

    @Test
    fun `refused foreground start pauses at the same area and leaves the next start free`() {
        val gate = OamDownloadOperationGate()
        val refused = gate.begin()
        val paused = runningPlan(nextAreaIndex = 1).copy(status = OamPersistedDownloadStatus.PAUSED)

        assertSame(refused, gate.claim(refused, OamDownloadOperationEnd.PAUSE))
        assertTrue(gate.finish(refused))
        assertNull(gate.claimActive(OamDownloadOperationEnd.TIMEOUT))

        val resumed = resumedOrNewDownloadPlan(paused, paused.areaIds, paused.selection)
        val next = gate.begin()
        assertEquals(1, resumed.nextAreaIndex)
        assertTrue(gate.owns(next))
    }

    private fun runningPlan(nextAreaIndex: Int = 0): OamPersistedDownloadPlan =
        OamPersistedDownloadPlan(
            areaIds = listOf("area"),
            selection = OamDownloadSelection(includeMap = true),
            nextAreaIndex = nextAreaIndex,
        )
}
