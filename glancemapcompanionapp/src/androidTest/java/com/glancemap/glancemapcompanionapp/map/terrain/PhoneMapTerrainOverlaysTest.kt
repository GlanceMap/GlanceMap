package com.glancemap.glancemapcompanionapp.map.terrain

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
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlayActions
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCommonOverlayState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlayActions
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapSelectionOverlayState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchActions
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchControlState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchUiState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindTiltControl
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapTerrainOverlaysTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun terrainOverlayKeepsNoticePointerAndPoiSheetActions() {
        val point = PhoneMapCoordinate(46.0, 7.0)
        var notice by mutableStateOf<Int?>(R.string.map_offline_map_missing)
        var poiActive by mutableStateOf(false)
        var showSheet by mutableStateOf(false)
        val position = mutableStateOf<PhoneMapLiveMetricsPosition?>(null)
        val events = mutableListOf<String>()
        val tilt = PhoneWorldWindTiltControl()
        compose.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapTerrainOverlays(
                        state =
                            PhoneMapTerrainOverlaysState(
                                common =
                                    PhoneMapCommonOverlayState(
                                        controls =
                                            PhoneMapControlsState(
                                                camera = { defaultPhoneMapCamera },
                                                compassHeadingDegrees = { null },
                                                mapMode = PhoneMapMode(),
                                                mapSettings = PhoneMapSettings(),
                                                northIndicatorVisible = false,
                                                showModeControl = false,
                                                toolbarVisible = true,
                                                tiltControl = tilt,
                                            ),
                                        attributions = emptyList(),
                                        search =
                                            PhoneMapSearchControlState(
                                                PhoneMapSearchUiState(),
                                                false,
                                                { defaultPhoneMapCamera },
                                                true,
                                            ),
                                        visible = true,
                                        download = PhoneOfflineBundleDownloadState.Idle,
                                        terrain = true,
                                        searchResult = null,
                                        hasSelectedPoi = false,
                                        hasSelectedFeature = false,
                                    ),
                                location = null,
                                elevationMeters = null,
                                position = position,
                                mapMode = PhoneMapMode(),
                                mapSettings = PhoneMapSettings(),
                                isMetric = true,
                                locationMessage = notice,
                                selection =
                                    PhoneMapSelectionOverlayState(
                                        terrain = true,
                                        poiCreationActive = poiActive,
                                        pointer = { point },
                                    ),
                                poiDialogVisible = showSheet,
                            ),
                        commonActions =
                            PhoneMapCommonOverlayActions(
                                controls = PhoneMapControlsActions({}, {}, {}, {}, {}, {}),
                                search = PhoneMapSearchActions({}, {}, {}, {}, {}, {}),
                                onOpenBundle = {},
                                onDismissSearchResult = {},
                                onNavigateSearchResult = {},
                                onSaveSearchResult = {},
                            ),
                        selectionActions =
                            PhoneMapSelectionOverlayActions(
                                onSelectPoi = { events += "point:${it.latitude}:${it.longitude}" },
                                onCancelPoi = {},
                                onSelectWeather = {},
                                onCancelWeather = {},
                            ),
                        onDismissLocation = { notice = null },
                        poiSheet = { Text("POI sheet") },
                    )
                }
            }
        }
        val context = compose.activity
        compose.onNodeWithText(context.getString(R.string.map_offline_map_missing)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.common_action_dismiss)).performClick()
        compose.runOnIdle { poiActive = true }
        compose.onNodeWithText(context.getString(R.string.map_poi_use_pointer)).performClick()
        compose.runOnIdle {
            assertEquals(listOf("point:46.0:7.0"), events)
            poiActive = false
            showSheet = true
        }
        compose.onNodeWithText("POI sheet").assertIsDisplayed()
    }
}
