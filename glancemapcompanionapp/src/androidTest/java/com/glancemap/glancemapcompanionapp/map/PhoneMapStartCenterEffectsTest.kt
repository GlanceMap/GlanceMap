package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapStartCenterContext
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapStartCenterEffects
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapStartCenterInputs
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapStartCenterMemory
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapStartLocationInputs
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapStartupFallback
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapStartCenterEffectsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun offlineStartCentersOnGpxOnceAndKeepsItsMemory() {
        val target = PhoneMapCoordinate(45.0, 6.0)
        val ui = mutableStateOf(PhoneMapUiState(mapMode = PhoneMapMode(isOffline = true)))
        val memory = mutableStateOf(PhoneMapStartCenterMemory())
        val fallback = mutableStateOf(PhoneMapStartupFallback.WAITING)
        val inputs =
            PhoneMapStartCenterInputs(
                location = PhoneMapStartLocationInputs(true, null, false, false),
                center = PhoneMapStartCenterContext(true, "gpx=route", target, true, defaultPhoneMapCamera),
            )
        composeRule.setContent { PhoneMapStartCenterEffects(inputs, ui, memory, fallback) }

        composeRule.runOnIdle {
            val command = requireNotNull(ui.value.cameraCommand)
            assertEquals(target, command.target)
            assertTrue(memory.value.applied)
            ui.value = ui.value.consumeCommand(command.id)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            assertNull(ui.value.cameraCommand)
            assertEquals("gpx=route", memory.value.contextKey)
        }
    }

    @Test
    fun freshFixCancelsOnlineFallbackBeforeItsDelayExpires() {
        composeRule.mainClock.autoAdvance = false
        val target = PhoneMapCoordinate(45.0, 6.0)
        val ui = mutableStateOf(PhoneMapUiState())
        val memory = mutableStateOf(PhoneMapStartCenterMemory())
        val fallback = mutableStateOf(PhoneMapStartupFallback.WAITING)
        var location by mutableStateOf<PhoneMapLocation?>(null)
        val center = PhoneMapStartCenterContext(true, "gpx=route", target, true, defaultPhoneMapCamera)
        composeRule.setContent {
            PhoneMapStartCenterEffects(
                inputs = PhoneMapStartCenterInputs(PhoneMapStartLocationInputs(true, location, false, true), center),
                uiState = ui,
                memoryState = memory,
                fallbackState = fallback,
            )
        }

        composeRule.mainClock.advanceTimeBy(10_000L)
        composeRule.runOnIdle { location = PhoneMapLocation(45.0, 6.0, 5f, 1L) }
        composeRule.mainClock.advanceTimeBy(20_000L)
        composeRule.runOnIdle {
            assertEquals(PhoneMapStartupFallback.CANCELLED, fallback.value)
            assertNull(ui.value.cameraCommand)
        }
    }
}
