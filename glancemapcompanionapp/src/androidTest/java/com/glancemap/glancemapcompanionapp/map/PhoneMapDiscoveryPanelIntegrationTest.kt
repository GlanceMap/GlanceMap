package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryActions
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryPanel
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryUiState
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryViewModel
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapDiscoveryPanelIntegrationTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun discoveryContentUsesPanelActionsForPointSelection() {
        val ui = mutableStateOf(PhoneMapUiState().openToolPage(MapTool.GPX, featureSettings = false))
        val picking = mutableStateOf(false)
        val pending = mutableStateOf(false)
        val selected = mutableListOf<PhoneMapCoordinate>()
        val point = PhoneMapCoordinate(46.0, 7.0)
        val open = mutableStateOf(true)
        val preview = mutableStateOf<PublishedTrail?>(null)
        val fitted = mutableStateOf(true)
        compose.setContent {
            MaterialTheme {
                PhoneMapDiscoveryPanel(
                    viewModel = viewModel<TrailDiscoveryViewModel>(factory = TrailDiscoveryViewModel.Factory),
                    camera = defaultPhoneMapCamera,
                    slots =
                        PhoneMapDiscoveryPanelSlots(
                            ui,
                            open,
                            picking,
                            pending,
                            preview,
                            fitted,
                        ),
                    dependencies =
                        PhoneMapDiscoveryPanelDependencies(
                            currentCamera = { defaultPhoneMapCamera },
                            hasLocationPermission = { false },
                            requestLocationPermission = {},
                            currentPointer = { point },
                            selectPoint = { selected.add(it) },
                            searchPlace = {},
                        ),
                )
            }
        }
        val context = compose.activity
        compose.onNodeWithText(context.getString(R.string.discovery_choose_point)).performClick()
        compose.onNodeWithText(context.getString(R.string.discovery_use_center)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf(point), selected) }
    }

    @Test
    fun originButtonsUseThePanelActionsAndCurrentPointer() {
        val ui = mutableStateOf(PhoneMapUiState().openToolPage(MapTool.GPX, featureSettings = false))
        val picking = mutableStateOf(false)
        val pending = mutableStateOf(false)
        val point = PhoneMapCoordinate(46.0, 7.0)
        val events = mutableListOf<String>()
        val actions =
            PhoneMapDiscoveryPanelActions(
                slots =
                    PhoneMapDiscoveryPanelSlots(
                        ui = ui,
                        open = mutableStateOf(true),
                        pickingPoint = picking,
                        nearMePending = pending,
                        preview = mutableStateOf<PublishedTrail?>(null),
                        hasFittedGpx = mutableStateOf(true),
                    ),
                dependencies =
                    PhoneMapDiscoveryPanelDependencies(
                        currentCamera = { defaultPhoneMapCamera },
                        hasLocationPermission = { false },
                        requestLocationPermission = { events += "permission" },
                        currentPointer = { point },
                        selectPoint = {
                            events += "point:${it.latitude}:${it.longitude}"
                            picking.value = false
                            pending.value = false
                        },
                        searchPlace = {},
                    ),
            )
        compose.setContent {
            MaterialTheme {
                TrailDiscoveryPanel(
                    state = TrailDiscoveryUiState(),
                    actions = TrailDiscoveryActions({}, {}, {}, {}, map = actions.mapActions()),
                )
            }
        }
        val context = compose.activity
        compose.onNodeWithText(context.getString(R.string.discovery_near_me)).performClick()
        compose.runOnIdle {
            assertTrue(pending.value)
            assertEquals(listOf("permission"), events)
        }
        compose.onNodeWithText(context.getString(R.string.discovery_choose_point)).performClick()
        compose.onNodeWithText(context.getString(R.string.discovery_use_center)).assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertFalse(picking.value)
            assertFalse(pending.value)
            assertEquals(listOf("permission", "point:46.0:7.0"), events)
        }
    }
}
