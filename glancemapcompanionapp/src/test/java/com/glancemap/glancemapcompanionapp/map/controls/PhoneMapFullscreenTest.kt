package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneMapFullscreenTest {
    @Test
    fun enteringClosesTheToolPanelAndExitingRestartsTheAutoTimer() {
        val hidden = mutableStateOf(false)
        val ui = mutableStateOf(PhoneMapUiState().selectTool(MapTool.LAYER).copy(toolLauncherExpanded = true))
        val state = PhoneMapFullscreenState(hidden, ui)

        state.enter()

        assertTrue(state.active)
        assertEquals(MapToolPanelMode.CLOSED, ui.value.toolPanel.mode)
        assertFalse(ui.value.toolLauncherExpanded)

        val before = state.interaction
        state.exit()
        assertFalse(state.active)
        assertTrue(state.interaction > before)
    }

    @Test
    fun autoModeRunsOnlyWhenOnOutsideFullScreenAndWhileTheMapIsIdle() {
        val auto = PhoneMapSettings(fullscreenAutoEnabled = true, fullscreenAutoDelaySeconds = 7)

        assertEquals(7, phoneMapFullscreenAutoDelaySeconds(auto, fullscreenActive = false, mapIdle = true))
        assertNull(phoneMapFullscreenAutoDelaySeconds(auto, fullscreenActive = true, mapIdle = true))
        assertNull(phoneMapFullscreenAutoDelaySeconds(auto, fullscreenActive = false, mapIdle = false))
        assertNull(phoneMapFullscreenAutoDelaySeconds(PhoneMapSettings(), fullscreenActive = false, mapIdle = true))
    }

    @Test
    fun autoDelayKeepsTheWatchRange() {
        assertEquals(1, PhoneMapSettings(fullscreenAutoDelaySeconds = 0).normalized().fullscreenAutoDelaySeconds)
        assertEquals(20, PhoneMapSettings(fullscreenAutoDelaySeconds = 99).normalized().fullscreenAutoDelaySeconds)
    }

    @Test
    fun exitButtonFadesExceptWhenFullScreenWasTurnedOnFromTheLayersPanel() {
        val hidden = mutableStateOf(false)
        val state = PhoneMapFullscreenState(hidden, mutableStateOf(PhoneMapUiState()))

        state.enter()
        assertTrue(state.exitButtonFades)

        state.exit()
        state.enterFromLayers()
        assertTrue(state.active)
        assertFalse(state.exitButtonFades)

        state.exit()
        assertTrue(state.exitButtonFades)
    }

    @Test
    fun exitButtonNeverFadesWhileAutoModeIsOn() {
        val state = PhoneMapFullscreenState(mutableStateOf(false), mutableStateOf(PhoneMapUiState()))

        state.enter()

        assertTrue(state.exitButtonFades(autoEnabled = false))
        assertFalse(state.exitButtonFades(autoEnabled = true))
    }

    @Test
    fun controlsShownWithoutExitEndTheLayersSession() {
        val hidden = mutableStateOf(false)
        val state = PhoneMapFullscreenState(hidden, mutableStateOf(PhoneMapUiState()))
        state.enterFromLayers()

        state.forgetLayersEntryWhenShown()
        assertFalse(state.exitButtonFades)

        hidden.value = false
        state.forgetLayersEntryWhenShown()
        assertTrue(state.exitButtonFades)
    }

    @Test
    fun aTapRestoreShowsTheControlsAndRestartsTheTimers() {
        val hidden = mutableStateOf(false)
        val state = PhoneMapFullscreenState(hidden, mutableStateOf(PhoneMapUiState()))
        state.enter()
        val before = state.interaction

        state.tapRestore.deferRestore()
        state.tapRestore.windowElapsed(requireNotNull(state.tapRestore.pendingTap))

        assertFalse(state.active)
        assertTrue(state.interaction > before)
    }

    @Test
    fun exitButtonFadesAfterThreeSecondsWithoutAMapTouchAndATouchBringsItBack() =
        runTest {
            val touches = MutableStateFlow(0L)
            val faded = mutableListOf<Boolean>()
            val job = launch { runPhoneMapFullscreenExitFade(touches) { faded += it } }
            runCurrent()
            assertEquals(listOf(false), faded)

            advanceTimeBy(PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS - 1)
            runCurrent()
            assertEquals(listOf(false), faded)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(false, true), faded)

            touches.value = 1L
            runCurrent()
            assertEquals(listOf(false, true, false), faded)

            advanceTimeBy(PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS / 2)
            touches.value = 2L
            advanceTimeBy(PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS - 1)
            runCurrent()
            assertEquals(listOf(false, true, false, false), faded)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(false, true, false, false, true), faded)
            job.cancel()
        }
}
