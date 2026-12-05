package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapControlsActions
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapControlsState
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapZoomHold
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlayActions
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlayState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlays
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchActions
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchControlState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchUiState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapCommonOverlaysTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun searchResultAndZoomActionsStayConnectedInBothMapModes() {
        val result = PhoneMapSearchResult("place", "Trailhead", "Nearby", PhoneMapCoordinate(45.0, 6.0))
        var selection by mutableStateOf<PhoneMapSearchResult?>(result)
        var terrain by mutableStateOf(false)
        val events = mutableListOf<String>()
        val tilt = PhoneWorldWindTiltControl()
        val zoomHold = PhoneMapZoomHold()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapCommonOverlays(
                        state =
                            PhoneMapCommonOverlayState(
                                controls =
                                    PhoneMapControlsState(
                                        camera = defaultPhoneMapCamera,
                                        compassHeadingDegrees = null,
                                        mapMode = PhoneMapMode(),
                                        mapSettings = PhoneMapSettings(),
                                        northIndicatorVisible = false,
                                        showModeControl = false,
                                        toolbarVisible = true,
                                        tiltControl = tilt.takeIf { terrain },
                                        zoomHold = zoomHold.takeUnless { terrain },
                                    ),
                                attributions = listOf("Map credit"),
                                search =
                                    PhoneMapSearchControlState(
                                        PhoneMapSearchUiState(),
                                        false,
                                        defaultPhoneMapCamera,
                                        true,
                                    ),
                                visible = true,
                                download = PhoneOfflineBundleDownloadState.Idle,
                                terrain = terrain,
                                searchResult = selection,
                                hasSelectedPoi = false,
                                hasSelectedFeature = false,
                            ),
                        actions =
                            PhoneMapCommonOverlayActions(
                                controls =
                                    PhoneMapControlsActions(
                                        {},
                                        { events += "zoom-in" },
                                        { events += "zoom-out" },
                                        {},
                                        {},
                                        {},
                                    ),
                                search = PhoneMapSearchActions({}, {}, {}, {}, {}, {}),
                                onOpenBundle = {},
                                onDismissSearchResult = {
                                    selection = null
                                    events += "dismiss"
                                },
                                onNavigateSearchResult = { events += "navigate:${it.id}" },
                                onSaveSearchResult = { events += "save:${it.id}" },
                            ),
                    ) { Text("Comparison slot") }
                }
            }
        }
        val resources = compose.activity
        compose.onNodeWithText("Map credit").assertIsDisplayed()
        compose.onNodeWithText("Comparison slot").assertIsDisplayed()
        compose.onNodeWithText("Trailhead").assertIsDisplayed()
        compose.onNodeWithContentDescription(resources.getString(R.string.offline_feature_navigate)).performClick()
        compose.runOnIdle { terrain = true }
        compose.onNodeWithContentDescription(resources.getString(R.string.offline_feature_save_poi)).performClick()
        compose.onNodeWithContentDescription(resources.getString(R.string.common_action_close)).performClick()
        compose.onNodeWithText("Trailhead").assertDoesNotExist()
        compose.onNodeWithContentDescription(resources.getString(R.string.map_zoom_out_content_description)).performClick()
        compose.runOnIdle { terrain = false }
        compose.onNodeWithContentDescription(resources.getString(R.string.map_zoom_in_content_description)).performClick()
        compose.runOnIdle {
            assertEquals(listOf("navigate:place", "save:place", "dismiss", "zoom-out", "zoom-in"), events)
        }
    }
}
