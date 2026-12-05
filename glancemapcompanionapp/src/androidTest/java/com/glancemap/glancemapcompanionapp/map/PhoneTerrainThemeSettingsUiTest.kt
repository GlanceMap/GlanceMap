package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.libraryTestMapActions
import com.glancemap.glancemapcompanionapp.library.libraryTestMapState
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsContent
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneTerrainThemeSettingsUiTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun hikingThemeAppearsOnlyWhile3dIsEnabled() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val state = mutableStateOf(libraryTestMapState(context))
        val actions = libraryTestMapActions(state)
        val label = context.getString(R.string.map_tools_maps_3d_hiking_theme)
        composeRule.setContent {
            MaterialTheme {
                MapToolFeatureSettingsContent(MapTool.MAPS, MapToolFeatureSettingsSection.MAP_3D, state.value, actions)
            }
        }
        composeRule.onNodeWithText(label).assertDoesNotExist()
        composeRule.runOnIdle {
            state.value = state.value.copy(layer = state.value.layer.copy(terrain3dEnabled = true))
        }
        composeRule.onNodeWithText(label).assertExists()
        composeRule.runOnIdle {
            state.value = state.value.copy(layer = state.value.layer.copy(terrain3dEnabled = false))
        }
        composeRule.onNodeWithText(label).assertDoesNotExist()
    }
}
