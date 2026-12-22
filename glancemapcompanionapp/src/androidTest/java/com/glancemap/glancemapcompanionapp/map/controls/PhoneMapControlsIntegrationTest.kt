package com.glancemap.glancemapcompanionapp.map.controls

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolBarEndCover
import com.glancemap.glancemapcompanionapp.map.tools.LocalMapToolbarHeight
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                    state = controlsState(tilt = tilt.takeIf { terrain }),
                    actions = controlsActions(onZoomIn = { zoomIns++ }, onZoomOut = { zoomOuts++ }),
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

    @Test
    fun zoomButtonsMoveUpToFitAShortLandscapeMap() {
        // The map's height on a 360dp-high phone in landscape, between its system bars.
        var mapHeight by mutableStateOf(259.dp)
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.consumeWindowInsets(WindowInsets.systemBars).size(320.dp, mapHeight).testTag("map")) {
                    CompositionLocalProvider(LocalMapToolbarHeight provides 0.dp) {
                        MapControls(controlsState(north = true), controlsActions())
                    }
                }
            }
        }
        val zoomIn = composeRule.activity.getString(R.string.map_zoom_in_content_description)
        val zoomOut = composeRule.activity.getString(R.string.map_zoom_out_content_description)

        fun bounds(description: String) = composeRule.onNodeWithContentDescription(description).getUnclippedBoundsInRoot()

        fun mapTop() = composeRule.onNodeWithTag("map").getUnclippedBoundsInRoot().top

        val minus = bounds(zoomOut)
        assertEquals(40f, (minus.bottom - minus.top).value, 1f)
        assertTrue("− ends at ${minus.bottom - mapTop()}", minus.bottom - mapTop() <= 259.dp - 63.dp)

        composeRule.runOnIdle { mapHeight = 500.dp }
        assertEquals(200f, (bounds(zoomIn).top - mapTop()).value, 1f)
    }

    @Test
    fun theFullScreenButtonSitsBelowZoomAndThe3dButtonAndStaysPutInFullScreen() {
        val hidden = mutableStateOf(false)
        val tilt = PhoneWorldWindTiltControl().apply { visible = true }
        val fullscreen =
            PhoneMapFullscreenState(
                hidden = hidden,
                ui = mutableStateOf(PhoneMapUiState()),
                settings = mutableStateOf(PhoneMapSettings(fullscreenAutoEnabled = true)),
            )
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.consumeWindowInsets(WindowInsets.systemBars).size(360.dp, 640.dp)) {
                    CompositionLocalProvider(LocalMapToolbarHeight provides 0.dp) {
                        MapControls(
                            controlsState(north = true, tilt = tilt)
                                .copy(toolbarVisible = !hidden.value, fullscreen = fullscreen),
                            controlsActions(),
                        )
                    }
                }
            }
        }
        val label = composeRule.activity.getString(R.string.phone_worldwind_viewing_angle)
        val tiltButton = composeRule.onNodeWithContentDescription(label).getUnclippedBoundsInRoot()
        val button = composeRule.onNodeWithTag("map-fullscreen-button").getUnclippedBoundsInRoot()
        assertTrue("${button.top} is below ${tiltButton.bottom}", button.top >= tiltButton.bottom)
        // The button's clickable sits inside its 40 dp size, so its node reports the disc, not the 48 dp target.
        assertEquals(40f, (button.right - button.left).value, 1f)
        assertEquals(tiltButton.right.value, button.right.value, 1f)

        composeRule.onNodeWithTag("map-fullscreen-button").performClick()
        composeRule.runOnIdle { assertTrue(hidden.value) }
        assertEquals(button, composeRule.onNodeWithTag("map-fullscreen-button").getUnclippedBoundsInRoot())
    }

    @Test
    fun theCentreButtonSitsAtTheBottomOfTheStartHalfBesideAHalfScreenBar() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.consumeWindowInsets(WindowInsets.systemBars).size(320.dp, 400.dp).testTag("map")) {
                    // A 56 dp bar over the bottom of the 160 dp end half, with no panel open.
                    CompositionLocalProvider(
                        LocalMapToolbarHeight provides 56.dp,
                        LocalMapToolBarEndCover provides 160.dp,
                    ) {
                        MapControls(controlsState().copy(showModeControl = true), controlsActions())
                    }
                }
            }
        }
        val status =
            composeRule.activity.getString(
                if (PhoneMapSettings().autoRecenterEnabled) {
                    R.string.map_auto_center_enabled
                } else {
                    R.string.map_auto_center_disabled
                },
            )
        val map = composeRule.onNodeWithTag("map").getUnclippedBoundsInRoot()
        val button = composeRule.onNode(hasStateDescription(status)).getUnclippedBoundsInRoot()
        // Centred in the start half, and at the bottom instead of above the bar.
        assertEquals((map.left + 80.dp).value, ((button.left + button.right) / 2).value, 1f)
        assertTrue("${button.bottom} is at the bottom of ${map.bottom}", button.bottom > map.bottom - 40.dp)
        assertTrue("${button.bottom} is inside ${map.bottom}", button.bottom <= map.bottom)
    }

    private fun controlsState(
        north: Boolean = false,
        tilt: PhoneWorldWindTiltControl? = null,
    ) = PhoneMapControlsState(
        camera = { defaultPhoneMapCamera },
        compassHeadingDegrees = { null },
        mapMode = PhoneMapMode(),
        mapSettings = PhoneMapSettings(),
        northIndicatorVisible = north,
        showModeControl = false,
        toolbarVisible = true,
        tiltControl = tilt,
    )

    private fun controlsActions(
        onZoomIn: () -> Unit = {},
        onZoomOut: () -> Unit = {},
    ) = PhoneMapControlsActions(
        onOpenMenu = {},
        onZoomIn = onZoomIn,
        onZoomOut = onZoomOut,
        onCycleMapMode = {},
        onToggleAutoRecenter = {},
        onFaceNorth = {},
    )
}
