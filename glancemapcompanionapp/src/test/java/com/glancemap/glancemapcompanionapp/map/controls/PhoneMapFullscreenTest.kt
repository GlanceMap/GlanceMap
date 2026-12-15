package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.settings.PhoneFullscreenControl
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    fun enteringShowsTheMapButtonAndOnlyItsTapLeaves() {
        val state = savingState()
        assertFalse(state.buttonShown)

        state.enter()
        assertTrue(state.active)
        assertTrue(state.buttonShown)

        state.touched()
        assertTrue(state.active)

        state.toggle()
        assertFalse(state.active)
        assertFalse(state.buttonShown)
        assertFalse(state.autoOn)
    }

    @Test
    fun aLongPressSwitchesAutoModeWithoutChangingFullScreen() {
        val state = savingState()
        val before = state.interaction

        state.toggleAuto()
        assertTrue(state.autoOn)
        assertTrue(state.buttonShown)
        assertFalse(state.active)
        assertTrue(state.interaction > before)

        state.toggle()
        state.toggleAuto()
        assertFalse(state.autoOn)
        assertTrue(state.active)
        assertTrue(state.buttonShown)
    }

    @Test
    fun outsideFullScreenTheMapButtonShowsOnlyWhileAutoModeIsOn() {
        val state = savingState()
        state.toggleAuto()
        assertTrue(state.buttonShown)

        state.toggleAuto()
        assertFalse(state.buttonShown)
    }

    @Test
    fun fullScreenKeepsOnlyTheCentreButtonByDefault() {
        val defaults = PhoneMapSettings()

        assertTrue(defaults.showsInFullscreen(PhoneFullscreenControl.MODE, fullscreenActive = true))
        PhoneFullscreenControl.entries.filter { it != PhoneFullscreenControl.MODE }.forEach { control ->
            assertFalse(defaults.showsInFullscreen(control, fullscreenActive = true))
            assertTrue(defaults.showsInFullscreen(control, fullscreenActive = false))
        }
        val hidden = PhoneMapSettings(fullscreenVisibleControls = emptySet())
        assertFalse(hidden.showsInFullscreen(PhoneFullscreenControl.MODE, fullscreenActive = true))
    }

    @Test
    fun exitButtonFadesOnceAfterThreeSeconds() =
        runTest {
            val faded = mutableListOf<Boolean>()
            val job = launch { runPhoneMapFullscreenExitFade { faded += it } }
            runCurrent()
            assertEquals(listOf(false), faded)

            advanceTimeBy(PHONE_MAP_FULLSCREEN_EXIT_FADE_DELAY_MS - 1)
            runCurrent()
            assertEquals(listOf(false), faded)

            advanceTimeBy(1)
            runCurrent()
            assertEquals(listOf(false, true), faded)
            assertTrue(job.isCompleted)
        }

    private fun savingState() =
        PhoneMapFullscreenState(
            hidden = mutableStateOf(false),
            ui = mutableStateOf(PhoneMapUiState()),
            settings = mutableStateOf(PhoneMapSettings()),
            saveSettings = PhoneMapSettings::normalized,
        )
}
