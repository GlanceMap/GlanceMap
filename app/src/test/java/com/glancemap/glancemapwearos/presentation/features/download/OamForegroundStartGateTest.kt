package com.glancemap.glancemapwearos.presentation.features.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OamForegroundStartGateTest {
    private val gate = OamForegroundStartGate()

    @Test
    fun `stop runs at once when the service handled every start`() {
        assertTrue(gate.mayStopNow {})
        gate.startRequested()
        assertNull(gate.startHandled())
        assertTrue(gate.mayStopNow {})
    }

    @Test
    fun `stop right after a start waits until the last start is in the foreground`() {
        var stopped = 0
        gate.startRequested()
        gate.startRequested()

        assertFalse(gate.mayStopNow { stopped++ })
        assertNull(gate.startHandled())
        gate.startHandled()?.invoke()

        assertEquals(1, stopped)
        assertTrue(gate.mayStopNow {})
    }

    @Test
    fun `a new refresh replaces a stop that still waits`() {
        gate.startRequested()
        assertFalse(gate.mayStopNow {})
        gate.startRequested()

        assertNull(gate.startHandled())
        assertNull(gate.startHandled())
    }

    @Test
    fun `a start that Android refused to send does not hold up a stop`() {
        gate.startRequested()
        gate.startNotSent()

        assertTrue(gate.mayStopNow {})
    }

    @Test
    fun `a destroyed service releases the waiting stop and later stops`() {
        gate.startRequested()
        assertFalse(gate.mayStopNow {})

        assertNotNull(gate.serviceDestroyed())
        assertNull(gate.serviceDestroyed())
        assertTrue(gate.mayStopNow {})
    }
}
