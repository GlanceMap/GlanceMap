package com.glancemap.glancemapcompanionapp.gpxopen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneGpxOpenPlanTest {
    private fun plan(
        choices: PhoneGpxOpenChoices,
        allInLibrary: Boolean = false,
        watchReady: Boolean = true,
    ) = phoneGpxOpenPlan(allInLibrary, choices, watchReady)

    @Test
    fun `the button follows the ticked destinations`() {
        assertEquals(PhoneGpxOpenAction.SAVE, plan(PhoneGpxOpenChoices()).action)
        assertEquals(PhoneGpxOpenAction.SAVE_AND_SEND, plan(PhoneGpxOpenChoices(send = true)).action)
        assertEquals(PhoneGpxOpenAction.SEND, plan(PhoneGpxOpenChoices(save = false, send = true)).action)
    }

    @Test
    fun `nothing ticked cannot be confirmed`() {
        assertFalse(plan(PhoneGpxOpenChoices(save = false)).enabled)
    }

    @Test
    fun `a remembered watch tick is ignored while the watch is away`() {
        val plan = plan(PhoneGpxOpenChoices(send = true), watchReady = false)
        assertTrue(plan.saves)
        assertFalse(plan.sends)
        assertEquals(PhoneGpxOpenAction.SAVE, plan.action)
        assertFalse(plan(PhoneGpxOpenChoices(save = false, send = true), watchReady = false).enabled)
    }

    @Test
    fun `a stored file is never saved again unless a copy is asked for`() {
        val shown = plan(PhoneGpxOpenChoices(), allInLibrary = true)
        assertFalse(shown.saves)
        assertTrue(shown.enabled)
        assertEquals(PhoneGpxOpenAction.DONE, shown.action)
        assertEquals(
            PhoneGpxOpenAction.SEND,
            plan(PhoneGpxOpenChoices(send = true), allInLibrary = true).action,
        )
        val copy = plan(PhoneGpxOpenChoices(saveCopy = true), allInLibrary = true)
        assertTrue(copy.saves)
        assertEquals(PhoneGpxOpenAction.SAVE_COPY, copy.action)
        assertEquals(
            PhoneGpxOpenAction.COPY_AND_SEND,
            plan(PhoneGpxOpenChoices(saveCopy = true, send = true), allInLibrary = true).action,
        )
    }
}
