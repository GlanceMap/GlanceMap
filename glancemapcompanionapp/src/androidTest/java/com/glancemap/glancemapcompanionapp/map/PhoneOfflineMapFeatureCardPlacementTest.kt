package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.mapsforge.OfflineFeatureActions
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureCard
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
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

    @Test
    fun featureCardSpansTheScreenWithASmallInsetAndStaysAboveTheZoomButtons() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneOfflineMapFeatureCard(
                        feature =
                            PhoneOfflineMapFeature(
                                PhoneOfflineMapFeatureKind.POINT,
                                PhoneOfflineMapFeatureType.PEAK,
                                "A very long place name that has to be shortened on one line",
                                GeoPoint(0.0, 0.0),
                                1820,
                            ),
                        isMetric = true,
                        onDismiss = {},
                        actions = OfflineFeatureActions(onUseAsCheckpoint = {}, onNavigate = {}, onSavePoi = {}),
                    )
                }
            }
        }
        val card = composeRule.onNodeWithTag("map-place-card").fetchSemanticsNode().boundsInRoot
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        with(composeRule.density) {
            assertTrue(card.left <= 7.dp.toPx())
            assertTrue(card.right >= root.right - 7.dp.toPx())
            // The zoom + button starts roughly 200 dp below the status bar.
            assertTrue(card.bottom <= 200.dp.toPx() + root.top)
        }
    }
}
