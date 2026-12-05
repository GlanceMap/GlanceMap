package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointerOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapPoiPromptPlacementTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun promptClearsTopControlsAndZoomAreaAndKeepsActions() {
        val point = PhoneMapCoordinate(1.0, 2.0)
        var selected: PhoneMapCoordinate? = null
        var cancelled = false
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize()) {
                    PhoneMapPointerOverlay(
                        showPointer = false,
                        poiCreationActive = true,
                        pointerCoordinate = point,
                        onSelectPoiAtPointer = { selected = it },
                        onCancelPoi = { cancelled = true },
                    )
                }
            }
        }
        val card = composeRule.onNodeWithTag("map-prompt-card").fetchSemanticsNode().boundsInRoot
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val density = composeRule.density
        assertTrue(card.top >= with(density) { 72.dp.toPx() })
        assertTrue(card.right <= root.right - with(density) { 56.dp.toPx() })
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_poi_use_pointer)).performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.common_action_cancel)).performClick()
        composeRule.runOnIdle {
            assertEquals(point, selected)
            assertTrue(cancelled)
        }
    }
}
