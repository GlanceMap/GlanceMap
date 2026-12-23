package com.glancemap.glancemapcompanionapp.map.tools

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMap2DComparisonOverlay
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMap2DComparisonOverlayInputs
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonBlendInput
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonBlendOverlay
import com.glancemap.glancemapcompanionapp.map.layers.MapToolsLayerPanel
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerOverlay
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerPreferencesHolder
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerPreferencesState
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerShortcut
import com.glancemap.glancemapcompanionapp.map.layers.recentMapKey
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MapLayerPanelTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val offlineMap = PhoneOfflineMap(File("Long offline map name for the comparison row.map"))
    private val offlineLayer = PhoneMapComparisonLayer.Offline(offlineMap)
    private val onlineLayer = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)
    private val state =
        mutableStateOf(
            MapToolsLayerState(
                base = PhoneMapSource.Online,
                baseOnlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                offlineMaps = listOf(offlineMap),
                onlineSources = PhoneMapRendererCatalog.availableComparisonOnlineSources(),
                comparison = PhoneMapComparisonState(),
                hasElevationData = true,
                mapSettings = PhoneMapSettings(),
                // Every tile, so each can be tested; the default panel has its own test.
                layerPreferences =
                    PhoneLayerPreferencesState(
                        visibleShortcuts = PhoneLayerShortcut.entries,
                        visibleOverlays = PhoneLayerOverlay.entries,
                    ),
            ),
        )
    private val progress = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Test
    fun mbtilesDoesNotOfferAMapsforgeThemeButKeepsTheSlopeShortcut() {
        val mbtiles = PhoneOfflineMap(File("Alps.mbtiles"))
        state.value = state.value.copy(base = PhoneMapSource.Offline(mbtiles), offlineMaps = listOf(mbtiles))
        setContent()
        composeRule.onNodeWithTag("layer-base-theme-link").assertDoesNotExist()
        // MapLibre draws MBTiles, so slope comes from online elevation there.
        shortcut(PhoneLayerShortcut.SLOPE).assertExists()
        composeRule.onNodeWithTag("layer-base-slot").assertTextContains("Alps", substring = true)
    }

    @Test
    fun mapComparisonKeepsRecentMapsWhenRouteBuilderHidesTheBlendBar() {
        val ui = mutableStateOf(PhoneMapUiState().selectComparisonLayer(onlineLayer))
        val builderVisible = mutableStateOf(true)
        val theme = mutableStateOf(PhoneOfflineThemeCatalog.defaultConfig)
        val preferences = PhoneLayerPreferencesHolder.get(composeRule.activity)
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 400.dp)) {
                    PhoneMap2DComparisonOverlay(
                        ui = ui,
                        comparisonTheme = theme,
                        inputs =
                            PhoneMap2DComparisonOverlayInputs(
                                selectedOnlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                                baseTheme = PhoneOfflineThemeCatalog.defaultConfig,
                                toolbarVisible = false,
                                routeBuilderVisible = builderVisible.value,
                            ),
                    )
                }
            }
        }
        composeRule.onNodeWithTag("layer-comparison-mix").assertDoesNotExist()
        composeRule.runOnIdle {
            val base = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_TOPO)
            assertEquals(
                listOf(base.recentMapKey(), onlineLayer.recentMapKey()),
                preferences.state.recentMapKeys.take(2),
            )
            builderVisible.value = false
        }
        composeRule.onNodeWithTag("layer-comparison-mix").assertIsDisplayed()
        composeRule.onNodeWithTag("layer-mix-swap").performTouchInput { click() }
        composeRule.runOnIdle { assertTrue(ui.value.comparison.swapRequested) }
        composeRule.onNodeWithTag("layer-mix-close").performTouchInput { click() }
        composeRule.runOnIdle { assertEquals(null, ui.value.comparison.layer) }
    }

    @Test
    fun shortcutsOmitPoiAndGreyNightOnAnOnlineBaseAndSwitchSlope() {
        setContent()
        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.map_tools_poi_global_visibility))
            .assertDoesNotExist()
        val night = composeRule.activity.getString(R.string.map_tools_maps_night_mode)
        composeRule
            .onNodeWithContentDescription(night)
            .performScrollTo()
            .assertIsNotEnabled()
            .performClick()
        composeRule.onNodeWithTag("layer-shortcut-reason").assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(6_000)
        composeRule.onNodeWithTag("layer-shortcut-reason").assertDoesNotExist()
        composeRule.runOnIdle { assertFalse(state.value.mapSettings.nightModeEnabled) }
        composeRule.runOnIdle {
            state.value = state.value.copy(base = PhoneMapSource.Offline(offlineMap), hasElevationData = true)
        }
        composeRule.onNodeWithContentDescription(night).assertIsDisplayed().assertIsEnabled()
        shortcut(PhoneLayerShortcut.SLOPE).performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(state.value.mapSettings.reliefOverlayEnabled) }
    }

    @Test
    fun measureShortcutStaysWhile3dTerrainIsOn() {
        setContent()
        shortcut(PhoneLayerShortcut.MEASURE).assertIsDisplayed()

        composeRule.runOnIdle { state.value = state.value.copy(terrain3dEnabled = true) }
        shortcut(PhoneLayerShortcut.MEASURE).assertIsDisplayed().assertIsEnabled()
    }

    @Test
    fun buildingsOverlayIsGreyWithoutOpenFreeMapOnEitherSide() {
        val freeMap = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_FREE_MAP)
        setContent()
        overlay(PhoneLayerOverlay.BUILDINGS_3D).performScrollTo().assertIsNotEnabled()

        composeRule.runOnIdle { state.value = state.value.copy(comparison = PhoneMapComparisonState(freeMap)) }
        overlay(PhoneLayerOverlay.BUILDINGS_3D).performScrollTo().assertIsEnabled()

        composeRule.runOnIdle {
            state.value =
                state.value.copy(
                    baseOnlineSource = PhoneOnlineMapSource.OPEN_FREE_MAP,
                    comparison = PhoneMapComparisonState(),
                )
        }
        overlay(PhoneLayerOverlay.BUILDINGS_3D).performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(state.value.mapSettings.tiltedViewEnabled) }
    }

    @Test
    fun shortcutsSitAboveTheMapSlotAndThemeSettingsStayHidden() {
        state.value = state.value.copy(base = PhoneMapSource.Offline(offlineMap))
        setContent()

        val shortcutsBottom =
            shortcut(PhoneLayerShortcut.ELEVATION)
                .fetchSemanticsNode()
                .boundsInRoot.bottom
        val mapsTop =
            composeRule
                .onNodeWithTag("layer-base-slot")
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue(shortcutsBottom < mapsTop)
        composeRule.onNodeWithTag("layer-base-theme-sheet").assertDoesNotExist()

        composeRule.onNodeWithTag("layer-base-theme-link").performClick()
        composeRule.onNodeWithTag("layer-base-theme-sheet").assertExists()
        composeRule.onNodeWithTag("offline-theme-overlay-group-base-poi").assertDoesNotExist()
    }

    @Test
    fun longPressEditsShortcutsAndHidingSavesTheOrder() {
        setContent()
        shortcut(PhoneLayerShortcut.MEASURE).performTouchInput { longClick() }
        composeRule.onNodeWithTag("layer-shortcuts-editor").assertIsDisplayed()

        shortcut(PhoneLayerShortcut.MEASURE).performClick()
        composeRule.runOnIdle {
            assertFalse(PhoneLayerShortcut.MEASURE in state.value.layerPreferences.visibleShortcuts)
        }
        composeRule.onNodeWithTag("layer-shortcuts-done").performClick()
        shortcut(PhoneLayerShortcut.MEASURE).assertDoesNotExist()

        shortcut(PhoneLayerShortcut.ELEVATION).performTouchInput { longClick() }
        shortcut(PhoneLayerShortcut.MEASURE).performClick()
        composeRule.runOnIdle {
            val visible = state.value.layerPreferences.visibleShortcuts
            assertEquals(PhoneLayerShortcut.MEASURE, visible.last())
        }
    }

    @Test
    fun theOverlaysArrowOpensAGridThatIsRemembered() {
        setContent()
        composeRule.onNodeWithTag("layer-overlays-more").performScrollTo().performClick()
        composeRule.runOnIdle { assertTrue(state.value.layerPreferences.overlaysExpanded) }
        composeRule.onNodeWithTag("layer-overlays-less").performScrollTo().performClick()
        composeRule.runOnIdle { assertFalse(state.value.layerPreferences.overlaysExpanded) }
        composeRule.onNodeWithTag("layer-overlays-more").assertExists()
    }

    @Test
    fun hidingATileOffersUndoAndTheHiddenTileStaysInTheEditorsGrid() {
        setContent()
        val order = state.value.layerPreferences.visibleShortcuts
        shortcut(PhoneLayerShortcut.MEASURE).performTouchInput { longClick() }
        shortcut(PhoneLayerShortcut.MEASURE).performClick()
        shortcut(PhoneLayerShortcut.MEASURE).assertExists()
        composeRule.onNodeWithTag("layer-tile-hidden-undo").performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(order, state.value.layerPreferences.visibleShortcuts) }
        composeRule.onNodeWithTag("layer-tile-hidden-message").assertDoesNotExist()
    }

    @Test
    fun aHiddenShortcutThatIsOnShowsUntilItIsSwitchedOff() {
        state.value =
            state.value.copy(
                base = PhoneMapSource.Offline(offlineMap),
                mapSettings = PhoneMapSettings(nightModeEnabled = true),
                layerPreferences = PhoneLayerPreferencesState(),
            )
        setContent()
        shortcut(PhoneLayerShortcut.CONTOURS).assertDoesNotExist()
        shortcut(PhoneLayerShortcut.NIGHT).performClick()
        composeRule.runOnIdle { assertFalse(state.value.mapSettings.nightModeEnabled) }
        shortcut(PhoneLayerShortcut.NIGHT).assertDoesNotExist()
    }

    @Test
    fun aNewPanelSaysOnceThatMoreTilesExistAndResetReturnsToIt() {
        state.value = state.value.copy(layerPreferences = PhoneLayerPreferencesState())
        setContent()
        overlay(PhoneLayerOverlay.PARKS).assertDoesNotExist()
        composeRule.onNodeWithTag("layer-hidden-tiles-hint-seen").performScrollTo().performClick()
        composeRule.onNodeWithTag("layer-hidden-tiles-hint").assertDoesNotExist()

        shortcut(PhoneLayerShortcut.MEASURE).performScrollTo().performTouchInput { longClick() }
        composeRule.onNodeWithTag("layer-shortcuts-reset").assertDoesNotExist()
        shortcut(PhoneLayerShortcut.CONTOURS).performScrollTo().performClick()
        composeRule.onNodeWithTag("layer-shortcuts-reset").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(PhoneLayerPreferencesState().visibleShortcuts, state.value.layerPreferences.visibleShortcuts)
        }
    }

    @Test
    fun layersSettingsOpenBothEditors() {
        state.value = state.value.copy(tileEditRequested = true)
        setContent()
        composeRule.onNodeWithTag("layer-shortcuts-editor").assertExists()
        composeRule.onNodeWithTag("layer-overlays-editor").assertExists()
        composeRule.runOnIdle { assertFalse(state.value.tileEditRequested) }
    }

    @Test
    fun longPressEditsOverlaysWithTheSameEditorAsShortcuts() {
        setContent()
        overlay(PhoneLayerOverlay.NAMES).performScrollTo().performTouchInput { longClick() }
        composeRule.onNodeWithTag("layer-overlays-editor").assertExists()
        composeRule.onNodeWithTag("layer-shortcuts-editor").assertDoesNotExist()
        composeRule.onNodeWithTag("layer-overlays-done").performScrollTo().performClick()
        val hiking = composeRule.activity.getString(R.string.map_layer_overlay_hiking_routes)
        overlay(PhoneLayerOverlay.HIKING_ROUTES).assert(hasContentDescription(hiking))
        overlay(PhoneLayerOverlay.NAMES).performScrollTo().performTouchInput { longClick() }

        overlay(PhoneLayerOverlay.HIKING_ROUTES).performScrollTo().performClick()
        composeRule.runOnIdle {
            assertFalse(PhoneLayerOverlay.HIKING_ROUTES in state.value.layerPreferences.visibleOverlays)
        }
        composeRule.onNodeWithTag("layer-overlays-done").performScrollTo().performClick()
        overlay(PhoneLayerOverlay.HIKING_ROUTES).assertDoesNotExist()
        overlay(PhoneLayerOverlay.NAMES).assertExists()

        overlay(PhoneLayerOverlay.NAMES).performScrollTo().performTouchInput { longClick() }
        overlay(PhoneLayerOverlay.HIKING_ROUTES).performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(
                PhoneLayerOverlay.HIKING_ROUTES,
                state.value.layerPreferences.visibleOverlays
                    .last(),
            )
        }
    }

    @Test
    fun hillshadeShortcutTogglesHillShadingAndIsGreyOnMbtiles() {
        setContent()
        shortcut(PhoneLayerShortcut.HILLSHADE).assertIsDisplayed().performClick()
        composeRule.runOnIdle { assertTrue(state.value.mapSettings.hillShadingEnabled) }

        val mbtiles = PhoneOfflineMap(File("Alps.mbtiles"))
        composeRule.runOnIdle { state.value = state.value.copy(base = PhoneMapSource.Offline(mbtiles)) }
        shortcut(PhoneLayerShortcut.HILLSHADE).assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun tilesMakeRoomWhileAShortcutIsHeldAndTheDropKeepsThatOrder() {
        setContent()
        shortcut(PhoneLayerShortcut.MEASURE).performTouchInput { longClick() }
        val order = state.value.layerPreferences.visibleShortcuts
        val (first, second) = order
        val start = shortcut(first).getUnclippedBoundsInRoot()
        val next = shortcut(second).getUnclippedBoundsInRoot()

        shortcut(first).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset((next.left - start.left).toPx() / 9, 0f)) }
        }
        composeRule.waitForIdle()
        assertEquals(start.left.value, shortcut(second).getUnclippedBoundsInRoot().left.value, 1f)
        composeRule.runOnIdle { assertEquals(order, state.value.layerPreferences.visibleShortcuts) }

        shortcut(first).performTouchInput { up() }
        composeRule.runOnIdle {
            val dropped = state.value.layerPreferences.visibleShortcuts
            assertEquals(listOf(second, first) + order.drop(2), dropped)
        }
        assertEquals(start.left.value, shortcut(second).getUnclippedBoundsInRoot().left.value, 1f)
    }

    @Test
    fun mapSlotOpensAPickerWithOfflineAndOnlineTabs() {
        setContent()
        composeRule.onNodeWithTag("layer-base-slot").assertTextContains("OpenTopoMap", substring = true)
        composeRule.onNodeWithTag("layer-base-slot").performClick()
        composeRule.onNodeWithTag("layer-map-picker").assertExists()
        // The base is online, so the picker opens on the Online tab.
        composeRule.onNodeWithTag("layer-picker-${onlineLayer.recentMapKey()}").assertExists()
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").assertDoesNotExist()

        composeRule.onNodeWithTag("layer-picker-tab-offline").performClick()
        composeRule.onNodeWithTag("layer-picker-${onlineLayer.recentMapKey()}").assertDoesNotExist()
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").performClick()
        composeRule.runOnIdle { assertEquals(PhoneMapSource.Offline(offlineMap), state.value.base) }
        composeRule.onNodeWithTag("layer-map-picker").assertDoesNotExist()
        composeRule.onNodeWithTag("layer-base-slot").assertTextContains("Long offline map name", substring = true)
    }

    @Test
    fun onlineTabSearchFiltersTheList() {
        setContent()
        composeRule.onNodeWithTag("layer-base-slot").performClick()
        composeRule.onNodeWithTag("layer-picker-search").performTextInput("street")
        composeRule.onNodeWithTag("layer-picker-${onlineLayer.recentMapKey()}").assertExists()
        composeRule
            .onNodeWithTag("layer-picker-${PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_FREE_MAP).recentMapKey()}")
            .assertDoesNotExist()
    }

    @Test
    fun searchLooksInOfflineAndOnlineMapsAndCanBeCleared() {
        setContent()
        composeRule.onNodeWithTag("layer-base-slot").performClick()
        // The picker opens on the Online tab, yet the search also finds offline maps.
        composeRule.onNodeWithTag("layer-picker-search").performTextInput("map")
        composeRule.onNodeWithTag("layer-picker-tab-online").assertDoesNotExist()
        composeRule.onNodeWithTag("layer-picker-group-offline").assertExists()
        composeRule.onNodeWithTag("layer-picker-group-online").assertExists()
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").assertExists()
        composeRule.onNodeWithTag("layer-picker-${onlineLayer.recentMapKey()}").assertExists()

        composeRule.onNodeWithTag("layer-picker-search-clear").performClick()
        composeRule.onNodeWithTag("layer-picker-tab-online").assertExists()
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").assertDoesNotExist()
    }

    @Test
    fun offlineTabSearchFiltersTheList() {
        setContent()
        composeRule.onNodeWithTag("layer-base-slot").performClick()
        composeRule.onNodeWithTag("layer-picker-tab-offline").performClick()
        composeRule.onNodeWithTag("layer-picker-search").performTextInput("long offline")
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").assertExists()
        composeRule.onNodeWithTag("layer-picker-search").performTextReplacement("no such map")
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").assertDoesNotExist()
        composeRule.onNodeWithTag("layer-picker-empty").assertExists()
    }

    @Test
    fun compareOnOfflineBaseStartsOnTheSameMapWithAnotherTheme() {
        state.value = state.value.copy(base = PhoneMapSource.Offline(offlineMap))
        setContent()
        composeRule.onNodeWithTag("layer-compare-start").performClick()
        composeRule.runOnIdle {
            assertEquals(offlineLayer, state.value.comparison.layer)
            assertNotEquals(state.value.baseThemeConfig, state.value.comparisonThemeConfig)
        }
        composeRule.onNodeWithTag("layer-comparison-slot").performClick()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_layer_same_map_theme)).assertExists()
        composeRule.onNodeWithTag("layer-picker-${offlineLayer.recentMapKey()}").performClick()

        val originalComparison = state.value.comparisonThemeConfig
        composeRule.onNodeWithTag("layer-base-theme-link").performClick()
        composeRule
            .onNodeWithTag("layer-base-theme-${PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID}")
            .performScrollTo()
            .performClick()
        composeRule.runOnIdle {
            assertEquals(PhoneOfflineThemeCatalog.MAPSFORGE_THEME_ID, state.value.baseThemeConfig.themeId)
            assertEquals(originalComparison, state.value.comparisonThemeConfig)
        }
    }

    @Test
    fun compareRowSwitchesBAndClearKeepsTheMix() {
        state.value =
            state.value.copy(
                layerPreferences = PhoneLayerPreferencesState(recentMapKeys = listOf(onlineLayer.recentMapKey())),
            )
        setContent()
        composeRule.onNodeWithTag("layer-compare-start").performClick()
        composeRule.onNodeWithTag("layer-compare-section").assertExists()
        composeRule.onNodeWithTag("layer-comparison-slot").performClick()
        composeRule.onNodeWithTag("layer-picker-tab-online").performClick()
        composeRule.onNodeWithTag("layer-picker-${onlineLayer.recentMapKey()}").performScrollTo().performClick()
        composeRule.runOnIdle {
            assertEquals(onlineLayer, state.value.comparison.layer)
            state.value = state.value.copy(comparison = state.value.comparison.withTransparency(75f))
        }
        composeRule.onNodeWithTag("layer-clear-comparison").performClick()
        composeRule.runOnIdle {
            assertEquals(null, state.value.comparison.layer)
            assertEquals(75f, state.value.comparison.transparencyPercent, 0f)
        }
        composeRule.onNodeWithTag("layer-compare-section").assertDoesNotExist()
    }

    @Test
    fun blendBarOnTheMapReachesEitherMapAndSwapsOrCloses() {
        var transparency = 50f
        var swaps = 0
        var closes = 0
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 400.dp)) {
                    PhoneMapComparisonBlendOverlay(
                        PhoneMapComparisonBlendInput(
                            base = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_TOPO),
                            comparison = PhoneMapComparisonState(onlineLayer).withTransparency(transparency),
                            baseTheme = PhoneOfflineThemeCatalog.defaultConfig,
                            comparisonTheme = PhoneOfflineThemeCatalog.defaultConfig,
                        ),
                        toolbarVisible = false,
                        onComparisonChange = { change ->
                            val updated = PhoneMapComparisonState(onlineLayer).withTransparency(transparency).change()
                            transparency = updated.transparencyPercent
                            if (updated.layer == null) closes += 1
                            if (updated.swapRequested) swaps += 1
                        },
                    )
                }
            }
        }
        composeRule.onNodeWithTag("layer-comparison-mix").assertIsDisplayed()
        composeRule.onNode(progress).performSemanticsAction(SemanticsActions.SetProgress) { it(25f) }
        composeRule.runOnIdle { assertEquals(75f, transparency, 0f) }
        composeRule.onNode(progress).performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.runOnIdle { assertEquals(100f, transparency, 0f) }
        composeRule.onNode(progress).performSemanticsAction(SemanticsActions.SetProgress) { it(100f) }
        composeRule.runOnIdle { assertEquals(0f, transparency, 0f) }
        composeRule.onNodeWithTag("layer-mix-swap").performTouchInput { click() }
        composeRule.onNodeWithTag("layer-mix-close").performTouchInput { click() }
        composeRule.runOnIdle {
            assertEquals(1, swaps)
            assertEquals(1, closes)
        }
    }

    @Test
    fun blendBarIsSymmetricWithStylesBelowTheSliderAndFloatingActions() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(320.dp, 400.dp).testTag("blend-bar-root")) {
                    PhoneMapComparisonBlendOverlay(
                        PhoneMapComparisonBlendInput(
                            base = offlineLayer,
                            comparison = PhoneMapComparisonState(offlineLayer),
                            baseTheme = PhoneOfflineThemeCatalog.defaultConfig,
                            comparisonTheme = PhoneOfflineThemeConfig(PhoneOfflineThemeCatalog.OPENHIKING_THEME_ID, "topo"),
                        ),
                        toolbarVisible = false,
                        onComparisonChange = {},
                    )
                }
            }
        }

        val card = composeRule.onNodeWithTag("layer-comparison-mix").fetchSemanticsNode().boundsInRoot
        val swap = composeRule.onNodeWithTag("layer-mix-swap").fetchSemanticsNode().boundsInRoot
        val close = composeRule.onNodeWithTag("layer-mix-close").fetchSemanticsNode().boundsInRoot
        val slider = composeRule.onNode(progress).fetchSemanticsNode().boundsInRoot
        val root = composeRule.onNodeWithTag("blend-bar-root").fetchSemanticsNode().boundsInRoot
        assertEquals(root.center.x, card.center.x, 1f)
        assertEquals(card.center.x, slider.center.x, 1f)
        assertEquals(card.center.y, slider.center.y, 1f)
        val alignmentTolerance = with(composeRule.density) { 1.dp.toPx() }
        assertEquals(card.center.y, swap.center.y, alignmentTolerance)
        assertEquals(card.center.y, close.center.y, alignmentTolerance)
        assertTrue(swap.right <= card.left)
        assertTrue(close.left >= card.right)
        assertEquals(card.left - swap.left, close.right - card.right, alignmentTolerance * 2)
        assertTrue(card.height < with(composeRule.density) { 72.dp.toPx() })
        val hiking = composeRule.activity.getString(R.string.map_theme_style_hiking)
        val theme = composeRule.onNodeWithText("Elevate").fetchSemanticsNode().boundsInRoot
        val style = composeRule.onNodeWithText(hiking).fetchSemanticsNode().boundsInRoot
        assertTrue(theme.bottom <= slider.top)
        assertTrue(style.top >= slider.bottom)
        assertEquals(theme.left, style.left, 1f)
        composeRule.onNodeWithText("OpenHiking layers").assertIsDisplayed()
    }

    @Test
    fun blendBarShowsTheThemeOrOnlineUnderTwoDifferentMaps() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 400.dp)) {
                    PhoneMapComparisonBlendOverlay(
                        PhoneMapComparisonBlendInput(
                            base = offlineLayer,
                            comparison = PhoneMapComparisonState(onlineLayer),
                            baseTheme = PhoneOfflineThemeCatalog.defaultConfig,
                            comparisonTheme = PhoneOfflineThemeCatalog.defaultConfig,
                        ),
                        toolbarVisible = false,
                        onComparisonChange = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Elevate").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_layer_online)).assertIsDisplayed()
    }

    @Test
    fun blendBarIsAbsentWithoutAComparison() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 400.dp)) {
                    PhoneMapComparisonBlendOverlay(
                        PhoneMapComparisonBlendInput(
                            base = offlineLayer,
                            comparison = PhoneMapComparisonState(),
                            baseTheme = PhoneOfflineThemeCatalog.defaultConfig,
                            comparisonTheme = PhoneOfflineThemeCatalog.defaultConfig,
                        ),
                        toolbarVisible = false,
                        onComparisonChange = {},
                    )
                }
            }
        }
        composeRule.onNodeWithTag("layer-comparison-mix").assertDoesNotExist()
    }

    private fun shortcut(shortcut: PhoneLayerShortcut) = composeRule.onNodeWithTag("layer-shortcut-${shortcut.name}")

    private fun overlay(overlay: PhoneLayerOverlay) = composeRule.onNodeWithTag("layer-overlay-${overlay.id}")

    private fun setContent() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.size(360.dp, 660.dp)) {
                    val panel = MapToolPanelState().select(MapTool.LAYER).expand()
                    MapToolScaffold(
                        presentation = MapToolScaffoldState(panel),
                        actions =
                            MapToolScaffoldActions(
                                onToolSelected = {},
                                onToggleLauncher = {},
                                onAddPoi = {},
                                onOpenRecording = {},
                                onOpenGpxTools = {},
                                onCycleSize = {},
                                onResize = {},
                                onResizeFinished = {},
                                onBack = {},
                                onClose = {},
                                onFeatureSettings = {},
                            ),
                        mapContent = { Box(Modifier.fillMaxSize()) },
                        panelContent = { _, _, _ -> MapToolsLayerPanel(state.value, layerActions()) },
                    )
                }
            }
        }
    }

    private fun layerActions() =
        MapToolsLayerActions(
            onLayerChanged = {
                state.value = state.value.copy(comparison = state.value.comparison.copy(layer = it))
            },
            onTransparencyChanged = {
                state.value = state.value.copy(comparison = state.value.comparison.withTransparency(it))
            },
            onMapSettingsChanged = { state.value = state.value.copy(mapSettings = it) },
            onBaseMapChanged = { layer ->
                state.value =
                    when (layer) {
                        is PhoneMapComparisonLayer.Online ->
                            state.value.copy(base = PhoneMapSource.Online, baseOnlineSource = layer.source)
                        is PhoneMapComparisonLayer.Offline ->
                            state.value.copy(base = PhoneMapSource.Offline(layer.map))
                    }
            },
            onBaseThemeChanged = { state.value = state.value.copy(baseThemeConfig = it) },
            onComparisonThemeChanged = { state.value = state.value.copy(comparisonThemeConfig = it) },
            onLayerPreferencesChanged = { state.value = state.value.copy(layerPreferences = it) },
            onTileEditOpened = { state.value = state.value.copy(tileEditRequested = false) },
        )
}
