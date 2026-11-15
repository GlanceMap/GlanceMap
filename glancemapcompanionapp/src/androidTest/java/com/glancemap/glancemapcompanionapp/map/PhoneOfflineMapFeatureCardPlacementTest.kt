package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneOfflineMapFeatureCardPlacementTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun featureCardLeavesRoomForTopMapControls() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    phoneOfflineMapFeatureCard(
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
                    )
                }
            }
        }
        val top =
            composeRule
                .onNodeWithTag("map-place-card")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue(top >= with(composeRule.density) { 72.dp.toPx() })
    }
}
