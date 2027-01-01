package com.glancemap.glancemapcompanionapp.map.tools

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.layout.CompanionLayoutContext
import com.glancemap.glancemapcompanionapp.layout.CompanionWidthClass
import com.glancemap.glancemapcompanionapp.layout.LocalCompanionLayoutContext
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryHeader
import com.glancemap.glancemapcompanionapp.map.MapNewRouteActions
import com.glancemap.glancemapcompanionapp.map.camera.LocalPhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapSideInsets
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingUiState
import com.glancemap.trailcore.recording.RecordingSessionLifecycleState
import com.glancemap.trailcore.recording.RecordingSessionPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapToolLauncherTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val ui = mutableStateOf(PhoneMapUiState())
    private val opened = mutableListOf<String>()
    private var newRoute: MapNewRouteActions? = null
    private var mapTaps = 0
    private var visibleArea: PhoneMapVisibleArea? = null
    private var barEndCover: Dp = 0.dp
    private val originalRecording = PhoneRecordingSessionStore.state.value
    private val toolbarVisible = mutableStateOf(true)
    private val libraryFilter = mutableStateOf(PhoneLibraryFilter.GPX)

    @After
    fun restoreRecording() = PhoneRecordingSessionStore.publish(originalRecording)

    @Test
    fun bothGripsStayVisibleWhenThePanelOpensAndCloses() {
        setContent()
        composeRule.onNodeWithTag("map-tool-grip-start").assertIsDisplayed()
        composeRule.onNodeWithTag("map-tool-grip-end").assertIsDisplayed()
        click(R.string.library_title)
        composeRule.onNodeWithTag("map-tool-grip-start").assertIsDisplayed()
        composeRule.onNodeWithTag("map-tool-grip-end").assertIsDisplayed()
        composeRule.onNodeWithTag("map-tool-resize-handle").assertExists()
        click(R.string.library_title)
        composeRule.onNodeWithTag("map-tool-grip-start").assertIsDisplayed()
        composeRule.onNodeWithTag("map-tool-grip-end").assertIsDisplayed()
    }

    @Test
    fun theEndGripClosesThePanelAndThenOpensItAgain() {
        setContent()
        click(R.string.library_title)
        composeRule.onNodeWithTag("map-tool-grip-end").performClick()
        composeRule.onNodeWithText("Library content").assertDoesNotExist()
        composeRule.onNodeWithTag("map-tool-grip-end").performClick()
        composeRule.onNodeWithText("Library content").assertIsDisplayed()
    }

    @Test
    fun libraryOpensItsOwnSplitPanelAndNewStaysSeparate() {
        setContent()
        click(R.string.library_title)
        composeRule.onNodeWithText("Library content").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(MapTool.LIBRARY, ui.value.toolPanel.activeTool)
            assertEquals(MapToolPanelMode.SPLIT, ui.value.toolPanel.mode)
            assertFalse(ui.value.toolLauncherExpanded)
            assertTrue(opened.isEmpty())
        }
        composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
        click(R.string.library_title)
        composeRule.runOnIdle { assertEquals(MapToolPanelMode.CLOSED, ui.value.toolPanel.mode) }
        click(R.string.map_tool_launcher_label)
        composeRule.onNodeWithText(label(R.string.map_tool_settings_title)).assertDoesNotExist()
        click(R.string.map_tool_shortcut_poi)
        assertEquals(listOf("add-poi"), opened)
    }

    @Test
    fun theNewStripIsCentredOnTheNewButton() {
        setContent()
        click(R.string.map_tool_launcher_label)
        val button = composeRule.onNodeWithTag("map-new-button").getUnclippedBoundsInRoot()
        val strip = composeRule.onNodeWithTag("map-new-strip").getUnclippedBoundsInRoot()
        val offset = (button.left + button.right) / 2 - (strip.left + strip.right) / 2
        assertEquals(0f, offset.value, 1f)
    }

    @Test
    fun touchingTheMapOrAPanelOnlyClosesTheNewStrip() {
        setContent()
        click(R.string.map_tool_launcher_label)
        composeRule.onNodeWithTag("map-new-strip").assertIsDisplayed()
        composeRule.onNodeWithTag("map-new-dismiss").performTouchInput { click(topCenter) }
        composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, mapTaps) }
        composeRule.onNodeWithTag("map").performTouchInput { click(topCenter) }
        composeRule.runOnIdle { assertEquals(1, mapTaps) }

        click(R.string.library_title)
        click(R.string.map_tool_launcher_label)
        composeRule.onNodeWithTag("map-new-dismiss").performTouchInput { click(bottomCenter) }
        composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
        composeRule.onNodeWithText("Library content").assertIsDisplayed()
        click(R.string.map_tool_launcher_label)
        pressBack()
        composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
        composeRule.onNodeWithText("Library content").assertIsDisplayed()
    }

    @Test
    fun newStripStacksItsTilesOnTheRightAndOpensBelowTheBarWhenTheMapIsShort() {
        setContent()
        click(R.string.map_tool_launcher_label)
        val bar = composeRule.onNodeWithTag("map-tool-toolbar").fetchSemanticsNode().boundsInRoot
        val strip = composeRule.onNodeWithTag("map-new-strip").fetchSemanticsNode().boundsInRoot
        assertTrue(strip.bottom <= bar.top)
        assertTrue(strip.left > bar.center.x && strip.right <= bar.right)
        val tiles =
            listOf(R.string.map_tool_shortcut_rec, R.string.map_tool_shortcut_poi, R.string.map_tool_shortcut_route)
                .map {
                    composeRule
                        .onNodeWithText(label(it))
                        .assertIsDisplayed()
                        .fetchSemanticsNode()
                        .boundsInRoot
                }
        assertTrue(tiles[0].bottom <= tiles[1].top && tiles[1].bottom <= tiles[2].top)
        click(R.string.map_tool_launcher_label)

        composeRule.runOnIdle { ui.value = ui.value.copy(toolPanel = MapToolPanelState(splitFraction = 0.9f)) }
        click(R.string.library_title)
        click(R.string.map_tool_launcher_label)
        val shortBar = composeRule.onNodeWithTag("map-tool-toolbar").fetchSemanticsNode().boundsInRoot
        val below = composeRule.onNodeWithTag("map-new-strip").fetchSemanticsNode().boundsInRoot
        assertTrue(below.top >= shortBar.bottom)
        composeRule.onNodeWithText(label(R.string.map_tool_shortcut_route)).assertIsDisplayed()
    }

    @Test
    fun recordTileOpensTheRecordingWhileOneIsActive() {
        PhoneRecordingSessionStore.publish(
            PhoneRecordingUiState(session = RecordingSessionLifecycleState(phase = RecordingSessionPhase.PAUSED)),
        )
        setContent()
        click(R.string.map_tool_launcher_label)
        composeRule.onNodeWithText(label(R.string.map_tool_shortcut_rec)).assertDoesNotExist()
        click(R.string.phone_rec_status_paused)
        composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
        assertEquals(listOf("rec"), opened)
        composeRule.runOnIdle {
            ui.value = ui.value.copy(toolPanel = MapToolPanelState().select(MapTool.REC))
        }
        click(R.string.map_tool_launcher_label)
        click(R.string.phone_rec_status_paused)
        composeRule.runOnIdle {
            assertEquals(listOf("rec"), opened)
            assertEquals(MapTool.REC, ui.value.toolPanel.activeTool)
        }
    }

    @Test
    fun hikeReplacesWatchOpensSplitAndKeepsTheMapWhenExpandedAndClosed() {
        setContent()
        composeRule.onNodeWithText(label(R.string.map_navigation_watch)).assertDoesNotExist()
        click(R.string.map_navigation_layers)
        click(R.string.map_navigation_hike)
        composeRule.onNodeWithText("Hike content").assertIsDisplayed()
        composeRule.runOnIdle {
            assertEquals(MapTool.HIKE, ui.value.toolPanel.activeTool)
            assertEquals(MapToolPanelMode.SPLIT, ui.value.toolPanel.mode)
            assertEquals(DEFAULT_MAP_TOOL_PANEL_FRACTION, ui.value.toolPanel.splitFraction)
            assertTrue(opened.isEmpty())
        }
        val mapBounds = composeRule.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
        val panelBounds = composeRule.onNodeWithTag("panel").fetchSemanticsNode().boundsInRoot
        assertTrue(panelBounds.top >= mapBounds.bottom)
        val expandDescription =
            label(R.string.map_tool_action_expand_content_description) + ". " + label(R.string.map_tool_resize_hint)
        composeRule.onNodeWithContentDescription(expandDescription).performClick()
        composeRule.runOnIdle { assertEquals(MapToolPanelMode.EXPANDED, ui.value.toolPanel.mode) }
        pressBack()
        composeRule.runOnIdle { assertEquals(MapToolPanelMode.SPLIT, ui.value.toolPanel.mode) }
        click(R.string.map_tool_launcher_label)
        click(R.string.map_navigation_hike)
        composeRule.runOnIdle {
            assertFalse(ui.value.toolLauncherExpanded)
            assertEquals(MapToolPanelMode.CLOSED, ui.value.toolPanel.mode)
        }
        click(R.string.map_navigation_hike)
        pressBack()
        composeRule.onNodeWithText("Hike content").assertDoesNotExist()
        composeRule.onNodeWithTag("map").assertIsDisplayed()
    }

    @Test
    fun newRouteOffersThreeWaysInAPopUp() {
        newRoute =
            MapNewRouteActions(
                onCreate = { opened += "create" },
                onImport = {},
                onOpenLibrary = { opened += "library" },
            )
        setContent()
        val popUp = composeRule.onNodeWithTag("map-new-route")
        val openPopUp = {
            click(R.string.map_tool_launcher_label)
            click(R.string.map_tool_shortcut_route)
            composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
            popUp.assertIsDisplayed()
        }
        openPopUp()
        val rows =
            listOf(
                R.string.hike_empty_create_route,
                R.string.library_import_from_storage,
                R.string.hike_empty_open_route,
            ).map { composeRule.onNodeWithText(label(it)).assertIsDisplayed().getUnclippedBoundsInRoot() }
        assertEquals("every row has the same width", 1, rows.map { it.left to it.right }.distinct().size)
        assertEquals("the rows keep their order", rows.map { it.top }.sorted(), rows.map { it.top })
        composeRule.onNodeWithContentDescription(label(R.string.common_action_close)).performClick()
        popUp.assertDoesNotExist()
        composeRule.runOnIdle { assertTrue(opened.isEmpty()) }

        openPopUp()
        click(R.string.hike_empty_create_route)
        popUp.assertDoesNotExist()
        openPopUp()
        click(R.string.hike_empty_open_route)
        popUp.assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(listOf("create", "library"), opened) }
    }

    @Test
    fun newRouteOpensTheResizablePanelAndBackReturnsToTheMap() {
        setContent()
        composeRule.runOnIdle {
            ui.value = ui.value.copy(toolPanel = MapToolPanelState(splitFraction = 0.61f))
        }
        click(R.string.map_tool_launcher_label)
        click(R.string.map_tool_shortcut_route)
        composeRule.onNodeWithText("GPX tools content").assertIsDisplayed()
        composeRule.runOnIdle {
            assertFalse(ui.value.toolLauncherExpanded)
            assertEquals(MapTool.GPX_TOOLS, ui.value.toolPanel.activeTool)
            assertEquals(MapToolPanelMode.SPLIT, ui.value.toolPanel.mode)
            assertEquals(0.61f, ui.value.toolPanel.splitFraction, 0f)
        }
        val mapBounds = composeRule.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
        val panelBounds = composeRule.onNodeWithTag("panel").fetchSemanticsNode().boundsInRoot
        assertTrue(panelBounds.top >= mapBounds.bottom)
        pressBack()
        composeRule.onNodeWithText("GPX tools content").assertDoesNotExist()
        composeRule.onNodeWithTag("map").assertIsDisplayed()
    }

    @Test
    fun libraryCategoriesReplaceTheTitleAndKeepResizeAndCloseOnTheSameRow() {
        setContent(Modifier.width(320.dp))
        click(R.string.library_title)
        val header = composeRule.onNodeWithTag("map-tool-panel-header").fetchSemanticsNode().boundsInRoot
        composeRule
            .onNode(
                hasText(label(R.string.library_title)) and hasAnyAncestor(hasTestTag("map-tool-panel-header")),
            ).assertDoesNotExist()
        PhoneLibraryFilter.entries.filterNot { it == PhoneLibraryFilter.BUNDLES }.forEach { category ->
            val tab = composeRule.onNodeWithTag("library-tab-${category.name}")
            tab.assertIsDisplayed().performClick().assertIsSelected()
            composeRule.runOnIdle { assertEquals(category, libraryFilter.value) }
            val bounds = tab.fetchSemanticsNode().boundsInRoot
            assertTrue(bounds.left >= header.left && bounds.right <= header.right)
            assertEquals(header.center.y, bounds.center.y, 1f)
        }
        val expand =
            label(R.string.map_tool_action_expand_content_description) + ". " + label(R.string.map_tool_resize_hint)
        composeRule.onNodeWithContentDescription(expand).performClick()
        composeRule.runOnIdle { assertEquals(MapToolPanelMode.EXPANDED, ui.value.toolPanel.mode) }
        composeRule.onNodeWithTag("library-tab-MAPS").assertIsSelected()
        composeRule.onNodeWithContentDescription(label(R.string.common_action_close)).performClick()
        composeRule.runOnIdle { assertEquals(MapToolPanelMode.CLOSED, ui.value.toolPanel.mode) }
        click(R.string.library_title)
        composeRule.onNodeWithTag("library-tab-MAPS").assertIsSelected()
    }

    @Test
    fun hidingAndRestoringToolbarPreservesTheMapAndOpenPanel() {
        setContent()
        click(R.string.map_navigation_layers)
        val mapBounds = composeRule.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
        val panelBounds = composeRule.onNodeWithTag("panel").fetchSemanticsNode().boundsInRoot
        composeRule.runOnIdle { toolbarVisible.value = false }
        composeRule.onNodeWithTag("map-tool-toolbar").assertDoesNotExist()
        composeRule.onNodeWithTag("map").assertIsDisplayed()
        assertEquals(mapBounds, composeRule.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot)
        assertEquals(panelBounds, composeRule.onNodeWithTag("panel").fetchSemanticsNode().boundsInRoot)
        composeRule.runOnIdle {
            assertEquals(MapTool.LAYER, ui.value.toolPanel.activeTool)
            toolbarVisible.value = true
        }
        composeRule.onNodeWithTag("map-tool-toolbar").assertIsDisplayed()
        assertEquals(panelBounds, composeRule.onNodeWithTag("panel").fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun wideWindowsKeepTheBarAndPanelInTheEndHalfAndTheMapBesideAFullPanel() {
        setContent(wide = true)
        val window = bounds("map")
        val bar = bounds("map-tool-toolbar")
        assertEquals(window.width / 2, bar.width, 1f)
        assertEquals(window.right, bar.right, 1f)
        assertEquals(window.bottom, bar.bottom, 1f)
        composeRule.runOnIdle { assertEquals(PhoneMapSideInsets.NONE, visibleArea?.sideInsets) }
        // With no panel the bottom-centre controls move beside the bar, into the start half.
        // The wide window halves the density, like setContent does.
        val density = composeRule.density.density / 2f
        composeRule.runOnIdle { assertEquals(bar.width, barEndCover.value * density, 1f) }

        click(R.string.library_title)
        // The map keeps its size; the panel rises under the bar in the end half, as in portrait.
        assertEquals(window, bounds("map"))
        // The renderers centre in the start half the panel leaves, and nothing covers their bottom.
        composeRule.runOnIdle {
            assertEquals(bar.width, visibleArea?.sideInsets?.rightPx?.toFloat() ?: 0f, 1f)
            assertEquals(0, visibleArea?.sideInsets?.leftPx)
            assertEquals(0, visibleArea?.bottomInsetPx)
            assertEquals(0.dp, barEndCover)
        }
        val panel = bounds("panel")
        assertEquals(bar.left, panel.left, 1f)
        assertEquals(window.right, panel.right, 1f)
        assertEquals(window.bottom, panel.bottom, 1f)
        assertEquals(bounds("map-tool-toolbar").bottom, bounds("map-tool-panel-header").top, 1f)

        composeRule.runOnIdle { ui.value = ui.value.copy(toolPanel = ui.value.toolPanel.expand()) }
        // A full panel goes to the very top of its half, with the bar above it.
        assertEquals(window.top, bounds("map-tool-toolbar").top, 1f)
        assertEquals(bar.left, bounds("panel").left, 1f)
        // Beside a full panel the map, and every overlay on it, stops at the panel's edge.
        val besidePanel = bounds("map")
        assertEquals(window.left, besidePanel.left, 1f)
        assertEquals(bar.left, besidePanel.right, 1f)
        assertEquals(window.height, besidePanel.height, 1f)
        composeRule.runOnIdle { assertEquals(PhoneMapSideInsets.NONE, visibleArea?.sideInsets) }
        click(R.string.map_navigation_hike)
        composeRule.onNodeWithText("Hike content").assertIsDisplayed()
        composeRule.runOnIdle { ui.value = ui.value.closeTool() }
        composeRule.runOnIdle { assertEquals(PhoneMapSideInsets.NONE, visibleArea?.sideInsets) }
        assertEquals(window, bounds("map"))
        composeRule.runOnIdle { assertEquals(bar.width, barEndCover.value * density, 1f) }
    }

    @Test
    fun wideWindowsOpenTheNewActionsAboveTheBarInTheEndHalf() {
        setContent(wide = true)
        val bar = bounds("map-tool-toolbar")
        click(R.string.map_tool_launcher_label)
        val strip = bounds("map-new-strip")
        assertTrue(strip.left >= bar.left && strip.right <= bar.right)
        assertTrue(strip.bottom <= bounds("map-tool-toolbar").top + 1f)
        composeRule.onNodeWithTag("map-new-dismiss").performTouchInput { click(centerLeft) }
        composeRule.onNodeWithTag("map-new-strip").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals(0, mapTaps) }
        click(R.string.map_tool_launcher_label)
        click(R.string.map_tool_shortcut_poi)
        assertEquals(listOf("add-poi"), opened)
    }

    private fun bounds(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** Waits for the last tap to be drawn first: until then the panel does not take Back, and Back leaves the screen. */
    private fun pressBack() {
        composeRule.waitForIdle()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun label(resource: Int): String = composeRule.activity.getString(resource)

    private fun click(resource: Int) {
        if (resource == R.string.library_title) {
            composeRule
                .onNode(hasText(label(resource)) and hasAnyAncestor(hasTestTag("map-tool-toolbar")))
                .performClick()
        } else {
            composeRule.onNodeWithText(label(resource)).performClick()
        }
    }

    private fun setContent(
        modifier: Modifier = Modifier,
        wide: Boolean = false,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            val widthClass = if (wide) CompanionWidthClass.MEDIUM else CompanionWidthClass.COMPACT
            CompositionLocalProvider(
                LocalCompanionLayoutContext provides CompanionLayoutContext.Default.copy(widthClass = widthClass),
                LocalDensity provides if (wide) Density(density.density / 2f, density.fontScale) else density,
            ) { ScaffoldContent(modifier) }
        }
    }

    @Composable
    private fun ScaffoldContent(modifier: Modifier) {
        BackHandler(enabled = ui.value.toolLauncherExpanded || ui.value.toolPanel.mode != MapToolPanelMode.CLOSED) {
            ui.value = ui.value.onMapBack()
        }
        MaterialTheme {
            Box(modifier.fillMaxSize()) {
                MapToolScaffold(
                    headerContent = { tool ->
                        if (tool == MapTool.LIBRARY) {
                            PhoneLibraryHeader(libraryFilter.value) { libraryFilter.value = it }
                        }
                    },
                    presentation =
                        MapToolScaffoldState(
                            panel = ui.value.toolPanel,
                            launcherExpanded = ui.value.toolLauncherExpanded,
                            toolbarVisible = toolbarVisible.value,
                        ),
                    actions =
                        MapToolScaffoldActions(
                            onToolSelected = { ui.value = ui.value.selectTool(it) },
                            onToggleLauncher = { ui.value = ui.value.toggleToolLauncher() },
                            onAddPoi = { opened += "add-poi" },
                            onOpenRecording = { opened += "rec" },
                            onOpenGpxTools = {
                                opened += "gpx"
                                ui.value = ui.value.openToolPage(MapTool.GPX_TOOLS, featureSettings = false)
                            },
                            onCycleSize = { ui.value = ui.value.copy(toolPanel = ui.value.toolPanel.cycleSize()) },
                            onResize = {},
                            onResizeFinished = {},
                            onBack = { ui.value = ui.value.onMapBack() },
                            onClose = { ui.value = ui.value.closeTool() },
                            onReopen = { ui.value = ui.value.reopenLastTool() },
                            onFeatureSettings = {},
                            newRoute = newRoute,
                        ),
                    mapContent = {
                        visibleArea = LocalPhoneMapVisibleArea.current
                        barEndCover = LocalMapToolBarEndCover.current
                        Box(
                            Modifier
                                .fillMaxSize()
                                .testTag("map")
                                .pointerInput(Unit) { detectTapGestures { mapTaps++ } },
                        )
                    },
                    panelContent = { tool, _, _ ->
                        Box(Modifier.fillMaxSize().testTag("panel")) {
                            if (tool == MapTool.GPX_TOOLS) Text("GPX tools content")
                            if (tool == MapTool.HIKE) Text("Hike content")
                            if (tool == MapTool.LIBRARY) Text("Library content")
                        }
                    },
                )
            }
        }
    }
}
