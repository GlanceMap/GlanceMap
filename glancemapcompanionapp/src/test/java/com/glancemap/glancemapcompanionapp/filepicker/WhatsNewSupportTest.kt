package com.glancemap.glancemapcompanionapp.filepicker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsNewSupportTest {
    @Test
    fun `first install shows welcome even with no version history`() {
        assertEquals(
            CompanionLaunchDialog.WELCOME,
            launchDialog(lastUpdateTime = 100L),
        )
    }

    @Test
    fun `dismissed welcome stays closed on the original install`() {
        assertNull(launchDialog(welcomePending = false, lastUpdateTime = 100L))
    }

    @Test
    fun `upgrade shows whats new even without prior launch preferences`() {
        assertEquals(CompanionLaunchDialog.WHATS_NEW, launchDialog())
    }

    @Test
    fun `upgrade shows whats new when the last handled version is older`() {
        assertEquals(
            CompanionLaunchDialog.WHATS_NEW,
            launchDialog(welcomePending = false, lastHandledVersionCode = 2038L),
        )
    }

    @Test
    fun `already handled and older versions skip whats new`() {
        assertNull(launchDialog(lastHandledVersionCode = 2039L))
        assertNull(launchDialog(lastHandledVersionCode = 2040L))
    }

    @Test
    fun `missing or inconsistent install metadata skips automatic dialogs`() {
        assertNull(launchDialog(firstInstallTime = 0L))
        assertNull(launchDialog(lastUpdateTime = 99L))
    }

    @Test
    fun `play store fallback targets the companion app listing`() {
        assertEquals(
            "https://play.google.com/store/apps/details?id=com.glancemap.glancemapwearos",
            companionPlayStoreWebUrl("com.glancemap.glancemapwearos"),
        )
    }

    private fun launchDialog(
        welcomePending: Boolean = true,
        firstInstallTime: Long = 100L,
        lastUpdateTime: Long = 101L,
        lastHandledVersionCode: Long = 0L,
    ): CompanionLaunchDialog? =
        companionLaunchDialog(
            firstInstallTime = firstInstallTime,
            lastUpdateTime = lastUpdateTime,
            welcomePending = welcomePending,
            lastHandledVersionCode = lastHandledVersionCode,
            currentVersionCode = 2039L,
        )
}
