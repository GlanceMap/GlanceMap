package com.glancemap.glancemapcompanionapp.layout

import android.content.pm.ActivityInfo
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionPortraitLockTest {
    private val storage = InMemorySharedPreferences()
    private val preferences = CompanionPortraitLockPreferences(storage)

    @Test
    fun theAppTurnsWithThePhoneUntilTheLockIsOn() {
        assertFalse(preferences.isLocked())
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, companionRequestedOrientation(portraitLocked = false))

        preferences.setLocked(true)

        assertTrue(preferences.isLocked())
        assertEquals(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, companionRequestedOrientation(portraitLocked = true))
    }

    @Test
    fun onlyLockChangesAreReportedUntilStopped() {
        var changes = 0
        val stop = preferences.observe { changes++ }

        preferences.setLocked(true)
        storage.edit().putBoolean("online_search_enabled", false).apply()
        preferences.setLocked(false)
        stop()
        preferences.setLocked(true)

        assertEquals(2, changes)
    }
}
