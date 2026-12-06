package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
