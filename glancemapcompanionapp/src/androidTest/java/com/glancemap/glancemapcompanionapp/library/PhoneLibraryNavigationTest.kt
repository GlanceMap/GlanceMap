package com.glancemap.glancemapcompanionapp.library

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolContentMode
import com.glancemap.glancemapcompanionapp.map.tools.titleResource
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteLibrarySummary
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneLibraryNavigationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun categorySettingsAndAddActionsKeepTheirSpecificDestinations() {
        val filter = mutableStateOf(PhoneLibraryFilter.GPX)
        val settings = mutableListOf<MapTool>()
        val additions = mutableListOf<MapLibraryAction>()
        composeRule.setContent {
            MaterialTheme {
                val actions = actions({ settings += it }, { additions += it })
                Column {
                    PhoneLibraryHeader(
                        filter.value,
                        actions = PhoneLibraryHeaderActions(onSettings = { settings += it }),
                    ) {}
                    LibraryCategoryAddAction(filter.value, false, actions)
                }
            }
        }
        // Routes and POIs add from their list menu; only Maps and bundles keep a bottom add button.
        composeRule.onNodeWithText(label(R.string.library_add_gpx)).assertDoesNotExist()
        listOf(PhoneLibraryFilter.GPX, PhoneLibraryFilter.POIS, PhoneLibraryFilter.MAPS).forEach { category ->
            composeRule.runOnIdle { filter.value = category }
            val tool = requireNotNull(category.tool)
            composeRule.onNodeWithContentDescription(label(tool.titleResource(MapToolContentMode.FEATURE_SETTINGS))).performClick()
        }
        assertEquals(listOf(MapTool.GPX, MapTool.POI, MapTool.MAPS), settings)
        composeRule.runOnIdle { filter.value = PhoneLibraryFilter.POIS }
        composeRule.onNodeWithText(label(R.string.map_tool_shortcut_add_poi)).assertDoesNotExist()
        composeRule.runOnIdle { filter.value = PhoneLibraryFilter.MAPS }
        composeRule.onNodeWithText(label(R.string.library_import_map)).performClick()
        composeRule.runOnIdle { filter.value = PhoneLibraryFilter.BUNDLES }
        composeRule.onNodeWithText(label(R.string.map_bundle_action_download)).performClick()
        assertEquals(
            listOf(MapLibraryAction.IMPORT_MAP, MapLibraryAction.DOWNLOAD_BUNDLE),
            additions,
        )
    }

    @Test
    fun pickerSearchSelectsTheLibraryGpxByIdentity() {
        var selected: String? = null
        composeRule.setContent {
            MaterialTheme {
                PhoneLibraryGpxPicker(
                    RouteLibraryUiState(
                        routes = listOf(route("one", "Forest loop"), route("two", "Alpine ridge")),
                        isLoading = false,
                    ),
                    gpxItems = emptyList(),
                    onPick = { selected = (it as? PhoneLibraryItem.Gpx)?.route?.id },
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText(label(R.string.library_search)).performTextInput("RIDGE")
        composeRule.onNodeWithText("Forest loop").assertDoesNotExist()
        composeRule.onNodeWithText("Alpine ridge").performClick()
        assertEquals("two", selected)
    }

    @Test
    fun narrowHeaderKeepsSearchAndSettingsBesideScrollingTabs() {
        var searchToggles = 0
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.width(200.dp)) {
                    PhoneLibraryHeader(
                        PhoneLibraryFilter.GPX,
                        actions = PhoneLibraryHeaderActions(onToggleSearch = { searchToggles++ }),
                    ) {}
                }
            }
        }
        composeRule.onNodeWithTag("library-search-toggle").assertIsDisplayed().performClick()
        assertEquals(1, searchToggles)
        composeRule.onNodeWithTag("library-settings").assertIsDisplayed()
        composeRule.onNodeWithTag("library-controls-menu").assertDoesNotExist()
    }

    @Test
    fun tabsKeepTheirPlaceWhenTheListMenuArrivesAfterTheHeader() {
        val menu = PhoneLibraryHeaderMenuSlot()
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    PhoneLibraryHeader(PhoneLibraryFilter.GPX, actions = PhoneLibraryHeaderActions(menu = menu)) {}
                }
            }
        }
        val before = composeRule.onNodeWithTag("library-tabs").getUnclippedBoundsInRoot()
        composeRule.runOnIdle { menu.content = { Box(Modifier.size(40.dp).testTag("list-menu")) } }
        composeRule.onNodeWithTag("list-menu").assertIsDisplayed()
        assertEquals(before, composeRule.onNodeWithTag("library-tabs").getUnclippedBoundsInRoot())
    }

    private fun label(id: Int): String = composeRule.activity.getString(id)

    private fun actions(
        onSettings: (MapTool) -> Unit,
        onAdd: (MapLibraryAction) -> Unit,
    ) = PhoneLibraryActions(
        onRefresh = {},
        onImportGpx = { _, _, _ -> },
        onOpenMapTools = {},
        onOpenSettings = onSettings,
        onMapAction = onAdd,
        onSendGpx = {},
        onFilterChanged = {},
    )

    private fun route(
        id: String,
        title: String,
    ) = RouteLibraryRoute(
        id,
        title,
        "$id.gpx",
        1L,
        RouteLibrarySummary(1000.0, 100.0, 80.0, 1000.0, 0, 1000.0, 100.0),
    )
}
