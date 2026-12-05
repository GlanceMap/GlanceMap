package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceSessionStore
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.mapsforge.OfflineFeatureActions
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineFeatureNavigation
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureCard
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
import com.glancemap.glancemapcompanionapp.map.mapsforge.navigationTarget
import com.glancemap.glancemapcompanionapp.map.mapsforge.rememberOfflineFeatureNavigation
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceSession
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneOfflineMapFeatureActionsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun activeGuidanceRequiresConfirmationAndCancelKeepsIt() {
        val previous =
            TrailGuidanceSession(
                trackId = "existing",
                trackTitle = "Existing route",
                trackPoints = emptyList(),
                cumulativeDistancesMeters = emptyList(),
                totalDistanceMeters = 0.0,
                instructions = emptyList(),
            )
        PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState(session = previous))
        try {
            composeRule.setContent {
                MaterialTheme {
                    val navigate =
                        rememberOfflineFeatureNavigation(
                            context = composeRule.activity,
                            inputs = PhoneOfflineFeatureNavigation(null, false, PhoneGeneralSettings(), PhoneMapGpxSettings()),
                            onRouteSaved = {},
                        )
                    Box(Modifier.fillMaxSize()) {
                        PhoneOfflineMapFeatureCard(
                            feature =
                                PhoneOfflineMapFeature(
                                    PhoneOfflineMapFeatureKind.POINT,
                                    PhoneOfflineMapFeatureType.OTHER,
                                    "Place",
                                    GeoPoint(0.0, 0.0),
                                    null,
                                ),
                            isMetric = true,
                            onDismiss = {},
                            actions = OfflineFeatureActions(onNavigate = { navigate(featureForTest().navigationTarget()) }),
                        )
                    }
                }
            }
            composeRule
                .onNodeWithContentDescription(composeRule.activity.getString(R.string.offline_feature_navigate))
                .performClick()
            composeRule.onNodeWithText(composeRule.activity.getString(R.string.offline_feature_replace_title)).assertExists()
            composeRule.onNodeWithText(composeRule.activity.getString(R.string.common_action_cancel)).performClick()
            assertEquals(previous, PhoneGuidanceSessionStore.state.value.session)
        } finally {
            PhoneGuidanceSessionStore.publish(PhoneGuidanceUiState())
        }
    }

    private fun featureForTest() =
        PhoneOfflineMapFeature(
            PhoneOfflineMapFeatureKind.POINT,
            PhoneOfflineMapFeatureType.OTHER,
            "Place",
            GeoPoint(0.0, 0.0),
            null,
        )

    @Test
    fun popupActionsInvokeTheirOwnCallbacks() {
        var navigations = 0
        var saves = 0
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneOfflineMapFeatureCard(
                        feature =
                            PhoneOfflineMapFeature(
                                PhoneOfflineMapFeatureKind.POINT,
                                PhoneOfflineMapFeatureType.OTHER,
                                "Place",
                                GeoPoint(0.0, 0.0),
                                null,
                            ),
                        isMetric = true,
                        onDismiss = {},
                        actions = OfflineFeatureActions(onNavigate = { navigations++ }, onSavePoi = { saves++ }),
                    )
                }
            }
        }
        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.offline_feature_navigate))
            .performClick()
        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.offline_feature_save_poi))
            .performClick()
        composeRule.runOnIdle {
            assertEquals(1, navigations)
            assertEquals(1, saves)
        }
    }
}
