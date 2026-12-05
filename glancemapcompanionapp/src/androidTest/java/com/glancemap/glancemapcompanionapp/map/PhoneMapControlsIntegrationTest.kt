package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.MapControls
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapControlsActions
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapControlsState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapControlsIntegrationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun zoomActionsRemainConnectedInBothFlatAndTerrainModes() {
        var terrain by mutableStateOf(false)
        var zoomIns = 0
        var zoomOuts = 0
        val tilt = PhoneWorldWindTiltControl()
        composeRule.setContent {
            MaterialTheme {
                MapControls(
                    state =
                        PhoneMapControlsState(
                            camera = defaultPhoneMapCamera,
                            compassHeadingDegrees = null,
                            mapMode = PhoneMapMode(),
                            mapSettings = PhoneMapSettings(),
                            northIndicatorVisible = false,
                            showModeControl = false,
                            toolbarVisible = true,
                            tiltControl = tilt.takeIf { terrain },
                        ),
                    actions =
                        PhoneMapControlsActions(
                            onOpenMenu = {},
                            onZoomIn = { zoomIns++ },
                            onZoomOut = { zoomOuts++ },
                            onCycleMapMode = {},
                            onToggleAutoRecenter = {},
                            onModeButtonBounds = {},
                        ),
                )
            }
        }

        val zoomIn = composeRule.activity.getString(R.string.map_zoom_in_content_description)
        val zoomOut = composeRule.activity.getString(R.string.map_zoom_out_content_description)
        composeRule.onNodeWithContentDescription(zoomIn).performClick()
        composeRule.runOnIdle { terrain = true }
        composeRule.onNodeWithContentDescription(zoomOut).performClick()
        composeRule.runOnIdle {
            assertEquals(1, zoomIns)
            assertEquals(1, zoomOuts)
        }
    }
}
