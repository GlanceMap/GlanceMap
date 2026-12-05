package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchActions
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchControlState
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchOverlay
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResult
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchResultCard
import com.glancemap.glancemapcompanionapp.map.search.PhoneMapSearchUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapSearchOverlayTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun expandedSearchPanelOnlyAppearsWhenMapIsVisible() {
        var visible by mutableStateOf(false)
        val presentation = PhoneMapSearchControlState(PhoneMapSearchUiState(), true, defaultPhoneMapCamera, true)
        val actions = PhoneMapSearchActions({}, {}, {}, {}, {}, {})
        composeRule.setContent {
            Box { PhoneMapSearchOverlay(presentation, actions, isVisible = visible) }
        }
        val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.map_search_online_enabled)

        composeRule.onNodeWithContentDescription(label).assertDoesNotExist()
        composeRule.runOnIdle { visible = true }
        composeRule.onNodeWithContentDescription(label).assertIsDisplayed()
        composeRule.runOnIdle { visible = false }
        composeRule.onNodeWithContentDescription(label).assertDoesNotExist()
    }

    @Test
    fun searchResultCardKeepsItsNavigateSaveAndCloseActions() {
        val result = PhoneMapSearchResult("fixture", "Trailhead", "Nearby", PhoneMapCoordinate(45.0, 6.0))
        val actions = mutableListOf<String>()
        composeRule.setContent {
            Box {
                PhoneMapSearchResultCard(
                    result = result,
                    onDismiss = { actions += "close" },
                    onNavigate = { actions += "navigate" },
                    onSave = { actions += "save" },
                )
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        composeRule.onNodeWithText("Trailhead").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.offline_feature_navigate)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.offline_feature_save_poi)).performClick()
        composeRule.onNodeWithContentDescription(context.getString(R.string.common_action_close)).performClick()
        composeRule.runOnIdle { assertEquals(listOf("navigate", "save", "close"), actions) }
    }
}
