package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.libraryTestMapState
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLegendPanel
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLegendView
import com.glancemap.glancemapcompanionapp.map.layers.phoneMapLegendViews
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneMapToolHeaderTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun legendButtonOpensTheLegendInThePanel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var opened = 0
        composeRule.setContent {
            PhoneMapToolHeader(
                tool = MapTool.LAYER,
                state = libraryTestMapState(context),
                contentMode = MapToolContentMode.MAIN,
                actions =
                    PhoneMapToolHeaderActions(
                        onGeneralSettingsChanged = {},
                        hikeHeaderAction = {},
                        libraryHeaderContent = {},
                        onMapLegend = { opened++ },
                        onRouteToolSettings = {},
                    ),
            )
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.map_legend_title)).performClick()
        composeRule.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun layersSettingsHideTheLegendAndFullscreenButtons() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        composeRule.setContent {
            PhoneMapToolHeader(
                tool = MapTool.LAYER,
                state = libraryTestMapState(context),
                contentMode = MapToolContentMode.FEATURE_SETTINGS,
                actions =
                    PhoneMapToolHeaderActions(
                        onGeneralSettingsChanged = {},
                        hikeHeaderAction = {},
                        libraryHeaderContent = {},
                        onMapLegend = {},
                        onRouteToolSettings = {},
                    ),
            )
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.map_legend_title)).assertDoesNotExist()
        composeRule.onNodeWithTag("map-fullscreen-header").assertDoesNotExist()
    }

    @Test
    fun legendPanelGuideIconOpensTheLegendGuide() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var opened = 0
        composeRule.setContent { PhoneMapLegendPanel(libraryTestMapState(context).layer) { opened++ } }

        composeRule
            .onNodeWithContentDescription(context.getString(R.string.common_quick_guide_content_description))
            .performClick()
        composeRule.runOnIdle { assertEquals(1, opened) }
    }

    @Test
    fun legendIncludesOnlineBaseAndOfflineComparisonTheme() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val initial = libraryTestMapState(context)
        val offlineMap = PhoneOfflineMap(File("hiking.map"), "fixture")
        val layer =
            initial.layer.copy(
                comparison = PhoneMapComparisonState(layer = PhoneMapComparisonLayer.Offline(offlineMap)),
            )
        var views: List<PhoneMapLegendView> = emptyList()
        composeRule.setContent { views = phoneMapLegendViews(layer) }

        composeRule.runOnIdle {
            assertEquals(2, views.size)
            assertEquals(context.getString(R.string.map_layer_base_source), views[0].label)
            assertNull(views[0].themeId)
            assertTrue(views[0].sourceLabel.isNotBlank())
            assertEquals(context.getString(R.string.map_layer_comparison), views[1].label)
            assertEquals(layer.comparisonThemeConfig.themeId, views[1].themeId)
            assertTrue(views[1].sourceLabel.isNotBlank())
        }
    }
}
