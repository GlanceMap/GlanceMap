package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.libraryTestMapState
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
    fun legendIncludesOnlineBaseAndOfflineComparisonTheme() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val initial = libraryTestMapState(context)
        val offlineMap = PhoneOfflineMap(File("hiking.map"), "fixture")
        val state =
            initial.copy(
                layer =
                    initial.layer.copy(
                        comparison = PhoneMapComparisonState(layer = PhoneMapComparisonLayer.Offline(offlineMap)),
                    ),
            )
        var shown: List<PhoneMapLegendView>? = null
        composeRule.setContent {
            PhoneMapToolHeader(
                tool = MapTool.LAYER,
                state = state,
                contentMode = MapToolContentMode.MAIN,
                resources = context.resources,
                actions =
                    PhoneMapToolHeaderActions(
                        onGeneralSettingsChanged = {},
                        hikeHeaderAction = {},
                        libraryHeaderContent = {},
                        onMapLegend = { shown = it },
                        onRouteToolSettings = {},
                    ),
            )
        }

        composeRule.onNodeWithContentDescription(context.getString(R.string.map_legend_title)).performClick()
        composeRule.runOnIdle {
            val views = requireNotNull(shown)
            assertEquals(2, views.size)
            assertEquals(context.getString(R.string.map_layer_base_source), views[0].label)
            assertNull(views[0].themeId)
            assertTrue(views[0].sourceLabel.isNotBlank())
            assertEquals(context.getString(R.string.map_layer_comparison), views[1].label)
            assertEquals(state.layer.comparisonThemeConfig.themeId, views[1].themeId)
            assertTrue(views[1].sourceLabel.isNotBlank())
        }
    }
}
