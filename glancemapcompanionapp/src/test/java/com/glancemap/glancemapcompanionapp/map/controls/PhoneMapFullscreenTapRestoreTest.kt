package com.glancemap.glancemapcompanionapp.map.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapFullscreenTapRestoreTest {
    private var restores = 0
    private val restore = PhoneMapFullscreenTapRestore { restores++ }

    @Test
    fun emptyTapRestoresTheControlsOnceItsPopupWindowPassed() {
        restore.deferRestore()
        val tap = requireNotNull(restore.pendingTap)
        assertEquals(0, restores)

        restore.windowElapsed(tap)

        assertEquals(1, restores)
        assertNull(restore.pendingTap)
    }

    @Test
    fun tapThatOpensAPopupKeepsTheControlsHidden() {
        restore.deferRestore()
        val tap = requireNotNull(restore.pendingTap)

        restore.popupOpened()
        restore.windowElapsed(tap)

        assertEquals(0, restores)
    }

    @Test
    fun runningFeatureLookupHoldsTheRestoreUntilItFindsNothing() {
        restore.deferRestore()
        val tap = requireNotNull(restore.pendingTap)
        val lookup = restore.lookupStarted()

        restore.windowElapsed(tap)
        assertEquals(0, restores)

        restore.lookupFinished(lookup)
        assertEquals(1, restores)
    }

    @Test
    fun featureFoundByTheLookupKeepsTheControlsHidden() {
        restore.deferRestore()
        val tap = requireNotNull(restore.pendingTap)
        val lookup = restore.lookupStarted()

        restore.popupOpened()
        restore.lookupFinished(lookup)
        restore.windowElapsed(tap)

        assertEquals(0, restores)
    }

    @Test
    fun olderTapsLookupOrWindowCannotRestoreForANewerTap() {
        restore.deferRestore()
        val first = requireNotNull(restore.pendingTap)
        val firstLookup = restore.lookupStarted()
        restore.deferRestore()

        restore.lookupFinished(firstLookup)
        restore.windowElapsed(first)
        assertEquals(0, restores)

        restore.windowElapsed(requireNotNull(restore.pendingTap))
        assertEquals(1, restores)
    }

    @Test
    fun lookupWithoutAPendingTapNeverRestores() {
        val lookup = restore.lookupStarted()

        restore.lookupFinished(lookup)

        assertNull(lookup)
        assertEquals(0, restores)
    }
}
