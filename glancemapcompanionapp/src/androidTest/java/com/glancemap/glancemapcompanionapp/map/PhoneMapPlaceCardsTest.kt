package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCardSlots
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCards
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCardsActions
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCardsState
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceOverlayInputs
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceOverlaySlots
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceOverlays
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapPlaceCardsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun placeOverlaysKeepPoiPriorityAndDismissMissingCheckpoint() {
        val selected =
            mutableStateOf<PhoneMapPoi?>(
                PhoneMapPoi("poi", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "Selected POI", null),
            )
        val feature =
            mutableStateOf<PhoneOfflineMapFeature?>(
                PhoneOfflineMapFeature(
                    kind = PhoneOfflineMapFeatureKind.POINT,
                    type = PhoneOfflineMapFeatureType.PEAK,
                    name = "Map summit",
                    location = GeoPoint(46.0, 6.0),
                    elevationMeters = 1_000,
                ),
            )
        val checkpoint = mutableStateOf<String?>("missing")
        val slots =
            PhoneMapPlaceOverlaySlots(
                cards =
                    PhoneMapPlaceCardSlots(
                        selected,
                        feature,
                        mutableStateOf(""),
                        mutableStateOf(PhoneMapUiState()),
                    ),
                checkpoint = checkpoint,
            )
        composeRule.setContent {
            Box(Modifier.fillMaxSize()) {
                PhoneMapPlaceOverlays(
                    inputs =
                        PhoneMapPlaceOverlayInputs(
                            isMetric = true,
                            hikeController = null,
                            hike = PhoneHikeUiState(),
                            camera = defaultPhoneMapCamera,
                            viewport = { IntSize(400, 400) },
                        ),
                    slots = slots,
                    navigate = {},
                    selectPoint = {},
                )
            }
        }

        composeRule.onNodeWithText("Selected POI").assertIsDisplayed()
        composeRule.onNodeWithText("Map summit").assertDoesNotExist()
        composeRule.runOnIdle {
            assertNull(checkpoint.value)
            selected.value = null
        }
        composeRule.onNodeWithText("Map summit").assertIsDisplayed()
    }

    @Test
    fun selectedPoiHidesTheMapFeatureUntilItIsDismissed() {
        var selectedPoi by mutableStateOf<PhoneMapPoi?>(
            PhoneMapPoi("poi", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "Selected POI", null),
        )
        val feature =
            PhoneOfflineMapFeature(
                kind = PhoneOfflineMapFeatureKind.POINT,
                type = PhoneOfflineMapFeatureType.PEAK,
                name = "Map summit",
                location = GeoPoint(46.0, 6.0),
                elevationMeters = 1_000,
            )
        composeRule.setContent {
            Box(Modifier.fillMaxSize()) {
                PhoneMapPlaceCards(
                    state = PhoneMapPlaceCardsState(selectedPoi, feature, true, null, false),
                    actions =
                        PhoneMapPlaceCardsActions(
                            onDismissPoi = { selectedPoi = null },
                            onDismissFeature = {},
                            onNavigateFeature = {},
                            onSaveFeature = {},
                            onPoiCheckpointAdded = {},
                            onFeatureCheckpointAdded = {},
                        ),
                )
            }
        }

        composeRule.onNodeWithText("Selected POI").assertIsDisplayed()
        composeRule.onNodeWithText("Map summit").assertDoesNotExist()
        composeRule.runOnIdle { selectedPoi = null }
        composeRule.onNodeWithText("Map summit").assertIsDisplayed()
    }
}
