package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.ComponentCallbacks2
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWorldWindPauseTest {
    @Test
    fun aNormalViewKeepsItsTexturesWhileTheScreenIsOff() {
        assertTrue(phoneWorldWindKeepsTexturesPaused(usedBytes = 155 * MIB, capacityBytes = 690 * MIB))
    }

    @Test
    fun aVeryLargeSetOfTexturesIsNotHeldInTheBackground() {
        assertFalse(phoneWorldWindKeepsTexturesPaused(usedBytes = 240 * MIB, capacityBytes = 690 * MIB))
        // A phone with plenty of memory has a high limit of its own.
        assertFalse(phoneWorldWindKeepsTexturesPaused(usedBytes = 300 * MIB, capacityBytes = 2_300 * MIB))
    }

    @Test
    fun turningTheScreenOffIsNoReasonToDropTextures() {
        assertFalse(phoneWorldWindTrimDropsPausedTextures(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN))
        assertFalse(phoneWorldWindTrimDropsPausedTextures(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND))
    }

    @Suppress("DEPRECATION") // Sent up to Android 13.
    @Test
    fun aPhoneRunningLowOnMemoryGetsItBack() {
        assertTrue(phoneWorldWindTrimDropsPausedTextures(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW))
        assertTrue(phoneWorldWindTrimDropsPausedTextures(ComponentCallbacks2.TRIM_MEMORY_MODERATE))
        assertTrue(phoneWorldWindTrimDropsPausedTextures(ComponentCallbacks2.TRIM_MEMORY_COMPLETE))
    }

    private companion object {
        const val MIB = 1024L * 1024L
    }
}
