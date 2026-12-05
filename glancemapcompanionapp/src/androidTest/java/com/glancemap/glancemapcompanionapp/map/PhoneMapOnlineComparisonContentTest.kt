package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapOnlineComparisonContent
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapOnlineComparisonObserverActions
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapOnlineComparisonObserverInputs
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapOnlineComparisonSlots
import com.glancemap.glancemapcompanionapp.map.comparison.phoneMapOnlineComparisonSlots
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapOnlineGestureActions
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapOnlineComparisonContentTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun realObserversReadLiveStateOnlyWhenTheComparisonIsActive() {
        var active by mutableStateOf(false)
        var stateReads = 0
        var settingsReads = 0
        val inputs =
            PhoneMapOnlineComparisonObserverInputs(
                runtime = MapRuntime(),
                currentMapUiState = {
                    stateReads++
                    PhoneMapUiState()
                },
                currentMapSettings = {
                    settingsReads++
                    PhoneMapSettings()
                },
                routePointSelectionPhase = null,
                currentPoiCreationActive = { false },
                location = null,
                storageMoveActive = false,
                pois = emptyList(),
                zoomHold = PhoneMapZoomHold(),
                gestures = PhoneMapOnlineGestureActions({ false }, { _, _ -> }, {}, {}),
            )
        val actions = PhoneMapOnlineComparisonObserverActions({}, {}, {}, {}, {}, {})
        compose.setContent {
            PhoneMapOnlineComparisonContent(
                active = active,
                onlineBase = false,
                slots = phoneMapOnlineComparisonSlots(inputs, actions, presentation = {}),
                surface = {},
            )
        }
        compose.runOnIdle {
            assertEquals(0, stateReads)
            assertEquals(0, settingsReads)
            active = true
        }
        compose.runOnIdle {
            assertTrue(stateReads > 0)
            assertTrue(settingsReads > 0)
        }
    }

    @Test
    fun onlineBaseAttachesCameraBeforePoisAndDoesNotOwnControls() {
        val attached = mutableListOf<String>()
        compose.setContent {
            PhoneMapOnlineComparisonContent(
                active = true,
                onlineBase = true,
                slots = slots(attached),
                surface = { record("surface", attached) },
            )
        }
        compose.runOnIdle {
            assertEquals(listOf("presentation", "camera", "pois", "gestures", "surface"), attached)
        }
    }

    @Test
    fun offlineBaseAttachesPoisBeforeCameraAndOwnsControls() {
        val attached = mutableListOf<String>()
        compose.setContent {
            PhoneMapOnlineComparisonContent(
                active = true,
                onlineBase = false,
                slots = slots(attached),
                surface = { record("surface", attached) },
            )
        }
        compose.runOnIdle {
            assertEquals(listOf("presentation", "pois", "camera", "gestures", "controls", "surface"), attached)
        }
    }

    @Test
    fun inactiveComparisonKeepsPresentationAndSurfaceButDisposesInputObservers() {
        val attached = mutableListOf<String>()
        val disposed = mutableListOf<String>()
        var active by mutableStateOf(false)
        compose.setContent {
            PhoneMapOnlineComparisonContent(
                active = active,
                onlineBase = false,
                slots = slots(attached, disposed),
                surface = { record("surface", attached, disposed) },
            )
        }
        compose.runOnIdle {
            assertEquals(listOf("presentation", "surface"), attached)
            attached.clear()
            active = true
        }
        compose.runOnIdle {
            assertEquals(listOf("pois", "camera", "gestures", "controls"), attached)
            active = false
        }
        compose.runOnIdle {
            assertEquals(setOf("pois", "camera", "gestures", "controls"), disposed.toSet())
        }
    }

    @Composable
    private fun slots(
        attached: MutableList<String>,
        disposed: MutableList<String> = mutableListOf(),
    ) = PhoneMapOnlineComparisonSlots(
        presentation = { record("presentation", attached, disposed) },
        cameraAndPosition = { record("camera", attached, disposed) },
        pois = { record("pois", attached, disposed) },
        gestures = { record("gestures", attached, disposed) },
        offlineBaseControls = { record("controls", attached, disposed) },
    )

    @Composable
    private fun record(
        name: String,
        attached: MutableList<String>,
        disposed: MutableList<String> = mutableListOf(),
    ) {
        DisposableEffect(Unit) {
            attached += name
            onDispose { disposed += name }
        }
    }
}
