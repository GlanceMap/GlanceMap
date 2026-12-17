package com.glancemap.glancemapcompanionapp.map.tools

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.libraryTestMapActions
import com.glancemap.glancemapcompanionapp.library.libraryTestMapState
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapToolSettingsSearchPageTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun typingANameFindsItAndOpensItsPage() {
        val opened = mutableListOf<MapToolSettingsPage>()
        val state = mutableStateOf(libraryTestMapState(composeRule.activity))
        val actions = libraryTestMapActions(state).copy(onSettingsSearchResult = { opened.add(it) })
        composeRule.setContent { MapToolSettingsSearchPage(PhoneActivityProfile.HIKE, actions) }

        val label = composeRule.activity.getString(R.string.map_tools_maps_accuracy_circle)
        composeRule.onNodeWithTag("settings-search").assertIsFocused().performTextInput(label)
        composeRule.onNodeWithTag("settings-search-clear").assertIsDisplayed()
        val page = composeRule.activity.getString(R.string.map_tools_maps_settings_display_title)
        composeRule.onNodeWithText(page, substring = true).performClick()
        composeRule.runOnIdle {
            assertEquals(
                listOf(MapToolSettingsPage(MapTool.MAPS, MapToolFeatureSettingsSection.MAP_DISPLAY)),
                opened,
            )
        }

        composeRule.onNodeWithTag("settings-search").performTextReplacement("zzzz")
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.settings_search_empty)).assertIsDisplayed()
    }
}
