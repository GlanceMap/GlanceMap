package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapDiscoveryStateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun savedSelectionsRestoreWhileTemporarySearchPointResets() {
        val restoration = StateRestorationTester(compose)
        lateinit var state: PhoneMapDiscoveryState
        lateinit var ui: MutableState<PhoneMapUiState>
        restoration.setContent {
            val open = rememberSaveable { mutableStateOf(false) }
            val picking = rememberSaveable { mutableStateOf(false) }
            val pending = rememberSaveable { mutableStateOf(false) }
            ui = rememberSaveable(stateSaver = phoneMapUiStateSaver) { mutableStateOf(PhoneMapUiState()) }
            state = rememberPhoneMapDiscoveryState(open, picking, pending)
            PhoneMapDiscoveryEffects(state, ui, initialRequest = null)
        }
        compose.runOnIdle {
            ui.value = ui.value.openToolPage(MapTool.GPX, featureSettings = false)
            state.open.value = true
            state.pickingPoint.value = true
            state.nearMePending.value = true
            state.searchPoint.value = PhoneMapCoordinate(46.0, 7.0)
        }
        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle {
            assertTrue(state.open.value)
            assertTrue(state.pickingPoint.value)
            assertTrue(state.nearMePending.value)
            assertNull(state.searchPoint.value)
        }
    }

    @Test
    fun activityRecreationRestoresSavedDiscoveryFlags() {
        lateinit var state: PhoneMapDiscoveryState
        lateinit var ui: MutableState<PhoneMapUiState>
        val content: @Composable () -> Unit = {
            val open = rememberSaveable { mutableStateOf(false) }
            val picking = rememberSaveable { mutableStateOf(false) }
            val pending = rememberSaveable { mutableStateOf(false) }
            ui = rememberSaveable(stateSaver = phoneMapUiStateSaver) { mutableStateOf(PhoneMapUiState()) }
            state = rememberPhoneMapDiscoveryState(open, picking, pending)
            PhoneMapDiscoveryEffects(state, ui, initialRequest = null)
        }
        compose.setContent(content)
        compose.runOnIdle {
            ui.value = ui.value.openToolPage(MapTool.GPX, featureSettings = false)
            state.open.value = true
            state.pickingPoint.value = true
            state.nearMePending.value = true
            state.searchPoint.value = PhoneMapCoordinate(46.0, 7.0)
        }
        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }
        compose.runOnIdle {
            assertTrue(state.open.value)
            assertTrue(state.pickingPoint.value)
            assertTrue(state.nearMePending.value)
            assertNull(state.searchPoint.value)
            assertEquals(MapTool.GPX, ui.value.toolPanel.activeTool)
        }
    }

    @Test
    fun cleanupRunsOnlyWhenItsKeysChangeAndNewRequestOpensGpx() {
        lateinit var state: PhoneMapDiscoveryState
        val ui = mutableStateOf(PhoneMapUiState())
        var request by mutableStateOf<Long?>(null)
        compose.setContent {
            val open = rememberSaveable { mutableStateOf(false) }
            val picking = rememberSaveable { mutableStateOf(false) }
            val pending = rememberSaveable { mutableStateOf(false) }
            state = rememberPhoneMapDiscoveryState(open, picking, pending)
            PhoneMapDiscoveryEffects(state, ui, request)
            key(state.searchPoint.value) { }
        }
        compose.runOnIdle { request = 1 }
        compose.runOnIdle {
            assertTrue(state.open.value)
            assertEquals(MapTool.GPX, ui.value.toolPanel.activeTool)
            state.pickingPoint.value = true
            state.nearMePending.value = true
        }
        compose.runOnIdle { ui.value = ui.value.openToolPage(MapTool.POI, featureSettings = false) }
        compose.runOnIdle {
            assertFalse(state.pickingPoint.value)
            assertFalse(state.nearMePending.value)
            state.pickingPoint.value = true
            state.searchPoint.value = PhoneMapCoordinate(45.0, 6.0)
        }
        compose.runOnIdle { assertTrue(state.pickingPoint.value) }
        compose.runOnIdle { request = 2 }
        compose.runOnIdle {
            assertEquals(MapTool.GPX, ui.value.toolPanel.activeTool)
            assertTrue(state.pickingPoint.value)
        }
    }
}
