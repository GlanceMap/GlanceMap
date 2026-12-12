package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.map.comparison.closed
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.layers.comparisonLayerOptions
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.trailcore.map.MapContentVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MapToolPanelStateTest {
    @Test
    fun libraryAndHikeOpenAtRememberedSizeAndBackCollapseThenCloseThem() {
        val previousPanels =
            listOf(
                MapToolPanelState(),
                MapToolPanelState().select(MapTool.GPX).expand(),
                MapToolPanelState().select(MapTool.MAPS).resize(0.8f).showFeatureSettings(),
                MapToolPanelState().select(MapTool.LAYER).resize(1f).close(),
            )
        listOf(MapTool.LIBRARY, MapTool.HIKE).forEach { tool ->
            previousPanels.forEach { panel ->
                val before = PhoneMapUiState(toolPanel = panel)
                val opened = before.selectTool(tool)
                assertEquals(tool, opened.toolPanel.activeTool)
                val expectedMode =
                    if (panel.mode == MapToolPanelMode.EXPANDED) MapToolPanelMode.EXPANDED else MapToolPanelMode.SPLIT
                assertEquals(expectedMode, opened.toolPanel.mode)
                assertEquals(panel.splitFraction, opened.toolPanel.splitFraction)
                assertEquals(MapToolContentMode.MAIN, opened.toolPanel.contentMode)
                assertEquals(before.source, opened.source)
                assertEquals(before.comparison, opened.comparison)
                assertEquals(before.contentVisibility, opened.contentVisibility)
                if (tool == MapTool.LIBRARY) assertEquals(opened, opened.showFeatureSettings())
                assertEquals(MapToolPanelMode.EXPANDED, opened.expandTool().toolPanel.mode)
                val split = if (expectedMode == MapToolPanelMode.EXPANDED) opened.onMapBack() else opened
                assertEquals(MapToolPanelMode.SPLIT, split.toolPanel.mode)
                assertEquals(split, split.expandTool().onMapBack())
                assertEquals(MapToolPanelMode.CLOSED, split.onMapBack().toolPanel.mode)
                assertEquals(MapToolPanelMode.CLOSED, opened.selectTool(tool).toolPanel.mode)
            }
        }
    }

    @Test
    fun contentSettingsOpenFullScreenWithoutChangingMapContentAndOpeningAgainDoesNotCloseThem() {
        val before = PhoneMapUiState().selectTool(MapTool.LAYER).toggleToolLauncher()
        listOf(MapTool.POI, MapTool.GPX, MapTool.MAPS).forEach { tool ->
            val opened = before.openToolPage(tool, featureSettings = true)
            assertEquals(MapToolPanelMode.EXPANDED, opened.toolPanel.mode)
            assertEquals(MapToolContentMode.FEATURE_SETTINGS, opened.toolPanel.contentMode)
            assertEquals(MapToolFeatureSettingsSection.ROOT, opened.toolPanel.featureSettingsSection)
            assertEquals(tool, opened.toolPanel.activeTool)
            assertFalse(opened.toolLauncherExpanded)
            assertEquals(before.source, opened.source)
            assertEquals(before.comparison, opened.comparison)
            assertEquals(before.contentVisibility, opened.contentVisibility)
            assertEquals(opened, opened.openToolPage(tool, featureSettings = true))
        }
        val general = before.openToolPage(MapTool.SETTINGS, featureSettings = false)
        assertEquals(MapToolPanelMode.EXPANDED, general.toolPanel.mode)
        assertEquals(MapToolContentMode.MAIN, general.toolPanel.contentMode)
    }

    @Test
    fun backFromContentSettingsReopensGeneralSettingsWithoutAClosedPanel() {
        val general = PhoneMapUiState().openToolPage(MapTool.SETTINGS, featureSettings = false)
        listOf(MapTool.POI, MapTool.GPX, MapTool.MAPS).forEach { tool ->
            val content = general.openToolPage(tool, featureSettings = true)

            val back = content.leaveSettingsPage(returnsToGeneral = true)

            assertEquals(MapTool.SETTINGS, back.toolPanel.activeTool)
            assertEquals(MapToolPanelMode.EXPANDED, back.toolPanel.mode)
            assertEquals(MapToolContentMode.MAIN, back.toolPanel.contentMode)
            // The host's later sync to General settings must not change anything again.
            assertEquals(back, back.openToolPage(MapTool.SETTINGS, featureSettings = false))
        }
    }

    @Test
    fun backFromGeneralSettingsStillClosesThePanel() {
        val general = PhoneMapUiState().openToolPage(MapTool.SETTINGS, featureSettings = false)

        val back = general.leaveSettingsPage(returnsToGeneral = false)

        assertNull(back.toolPanel.activeTool)
        assertEquals(MapToolPanelMode.CLOSED, back.toolPanel.mode)
    }

    @Test
    fun gpxToolsOpenAsASharedPanelWithRememberedSizeAndNormalBackBehavior() {
        val before =
            PhoneMapUiState(
                toolPanel = MapToolPanelState().select(MapTool.LAYER).resize(0.61f).expand(),
            )
        val opened = before.openToolPage(MapTool.GPX_TOOLS, featureSettings = false)
        assertEquals(MapTool.GPX_TOOLS, opened.toolPanel.activeTool)
        assertEquals(MapToolPanelMode.SPLIT, opened.toolPanel.mode)
        assertEquals(0.61f, opened.toolPanel.splitFraction, 0f)
        assertEquals(before.source, opened.source)
        assertEquals(before.contentVisibility, opened.contentVisibility)
        assertEquals(opened, opened.expandTool().onMapBack())
        assertEquals(MapToolPanelMode.CLOSED, opened.onMapBack().toolPanel.mode)
    }

    @Test
    fun toolSelectionAndBackFollowClosedSplitExpandedOrder() {
        val split = MapToolPanelState().select(MapTool.GPX)
        val expanded = split.expand()

        assertEquals(MapToolPanelMode.SPLIT, split.mode)
        assertEquals(MapToolPanelMode.EXPANDED, expanded.mode)
        assertEquals(MapToolPanelMode.SPLIT, expanded.back().mode)
        assertEquals(MapToolPanelMode.CLOSED, expanded.back().back().mode)
    }

    @Test
    fun switchingToolsInSplitKeepsThePanelOpenWithoutResettingTheActiveTool() {
        val switched = MapToolPanelState().select(MapTool.POI).select(MapTool.MAPS)

        assertEquals(MapTool.MAPS, switched.activeTool)
        assertEquals(MapToolPanelMode.SPLIT, switched.mode)
    }

    @Test
    fun layerLegendOpensInsideTheLayersPanelAndBackReturnsToLayers() {
        val layers = PhoneMapUiState().selectTool(MapTool.LAYER)
        val legend = layers.showMapLegend()
        assertEquals(MapTool.LAYER, legend.toolPanel.activeTool)
        assertEquals(layers.toolPanel.mode, legend.toolPanel.mode)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, legend.toolPanel.contentMode)
        assertEquals(MapToolFeatureSettingsSection.MAP_LEGEND, legend.toolPanel.featureSettingsSection)
        assertEquals(layers.toolPanel, legend.toolPanel.back())
        // Only Layers owns the legend.
        val maps = PhoneMapUiState().selectTool(MapTool.MAPS)
        assertEquals(maps, maps.showMapLegend())
    }

    @Test
    fun switchingToolsFromAFullPanelKeepsItFull() {
        val full = MapToolPanelState().select(MapTool.MAPS).expand()

        listOf(MapTool.LIBRARY, MapTool.HIKE, MapTool.LAYER).forEach { tool ->
            val switched = full.select(tool)
            assertEquals(tool, switched.activeTool)
            assertEquals(MapToolPanelMode.EXPANDED, switched.mode)
            assertEquals(MapToolContentMode.MAIN, switched.contentMode)
        }
        assertEquals(MapToolPanelMode.SPLIT, MapToolPanelState().select(MapTool.LIBRARY).mode)
    }

    @Test
    fun dragClosingRestoresTheSizingFromBeforeTheDrag() {
        val beforeDrag = MapToolPanelState().select(MapTool.LIBRARY).resize(0.6f)
        val draggedDown = PhoneMapUiState(toolPanel = beforeDrag.resize(0.1f))

        val closed = draggedDown.closeToolAfterDrag(beforeDrag).toolPanel

        assertEquals(MapToolPanelMode.CLOSED, closed.mode)
        assertEquals(null, closed.activeTool)
        assertEquals(beforeDrag.splitFraction, closed.splitFraction)
    }

    @Test
    fun selectingTheActiveToolClosesThePanelFromEitherOpenMode() {
        val split = MapToolPanelState().select(MapTool.GPX)
        val expanded = split.expand()

        assertEquals(MapToolPanelState(), split.select(MapTool.GPX))
        assertEquals(MapToolPanelState(), expanded.select(MapTool.GPX))
    }

    @Test
    fun libraryShortcutsKeepExistingContentPanels() {
        assertEquals(listOf(MapTool.POI, MapTool.GPX, MapTool.MAPS), libraryMapTools)
    }

    @Test
    fun backDismissesLauncherWithoutChangingTheUnderlyingPanelOrMap() {
        val state = PhoneMapUiState().selectTool(MapTool.LAYER).expandTool().toggleToolLauncher()
        val dismissed = state.onMapBack()

        assertFalse(dismissed.toolLauncherExpanded)
        assertEquals(state.toolPanel, dismissed.toolPanel)
        assertEquals(state.source, dismissed.source)
        assertEquals(state.contentVisibility, dismissed.contentVisibility)
    }

    @Test
    fun toolsLauncherCollapsesIndependentlyFromTheSelectedSettingsPanel() {
        val selected =
            PhoneMapUiState()
                .toggleToolLauncher()
                .selectTool(MapTool.SETTINGS)

        assertTrue(selected.toolLauncherExpanded)
        assertEquals(MapTool.SETTINGS, selected.toolPanel.activeTool)
        assertEquals(MapToolPanelMode.SPLIT, selected.toolPanel.mode)
        assertFalse(libraryMapTools.contains(selected.toolPanel.activeTool))

        val collapsed = selected.toggleToolLauncher()

        assertFalse(collapsed.toolLauncherExpanded)
        assertEquals(selected.toolPanel, collapsed.toolPanel)
    }

    @Test
    fun backReturnsFeatureSettingsToItsMainPanelBeforeCollapsingThePanel() {
        val settings = PhoneMapUiState().selectTool(MapTool.GPX).expandTool().showFeatureSettings()

        assertEquals(MapToolContentMode.FEATURE_SETTINGS, settings.toolPanel.contentMode)
        val main = settings.onMapBack()
        assertEquals(MapToolContentMode.MAIN, main.toolPanel.contentMode)
        assertEquals(MapToolPanelMode.EXPANDED, main.toolPanel.mode)
        val split = main.onMapBack()
        assertEquals(MapToolPanelMode.SPLIT, split.toolPanel.mode)
        assertEquals(
            MapToolPanelMode.CLOSED,
            split.onMapBack().toolPanel.mode,
        )
    }

    @Test
    fun settingsOpenedFromOutsideTheirPanelReturnToTheMap() {
        val settings = PhoneMapUiState().selectTool(MapTool.LAYER).openFeatureSettings(MapTool.GPX)
        assertEquals(MapTool.GPX, settings.toolPanel.activeTool)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, settings.toolPanel.contentMode)

        val section =
            settings.copy(
                toolPanel = settings.toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_APPEARANCE),
            )
        assertEquals(settings, section.onMapBack())
        assertEquals(MapToolPanelMode.CLOSED, settings.onMapBack().toolPanel.mode)
        val expanded = settings.expandTool()
        assertEquals(MapToolPanelMode.CLOSED, expanded.onMapBack().toolPanel.mode)
        assertFalse(settings.selectTool(MapTool.LIBRARY).toolPanel.openedOnSettings)
    }

    @Test
    fun gpxCreationOpenedFromTheRouteBuilderReturnsToTheMap() {
        val creation = PhoneMapUiState().openFeatureSettings(MapTool.GPX, MapToolFeatureSettingsSection.GPX_TOOLS)
        assertEquals(MapToolFeatureSettingsSection.GPX_TOOLS, creation.toolPanel.featureSettingsSection)
        assertEquals(MapToolPanelMode.SPLIT, creation.toolPanel.mode)

        // Its own folder goes back to it, and Back from it closes the panel instead of showing GPX settings.
        val advanced =
            creation.copy(
                toolPanel =
                    creation.toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED),
            )
        assertEquals(creation, advanced.onMapBack())
        assertEquals(MapToolPanelMode.CLOSED, creation.onMapBack().toolPanel.mode)
    }

    @Test
    fun explicitExpandAndCollapsePreserveTheSplitMode() {
        val split = MapToolPanelState().select(MapTool.MAPS)
        val expanded = split.expand()

        assertEquals(MapToolPanelMode.EXPANDED, expanded.mode)
        assertEquals(MapToolPanelMode.SPLIT, expanded.collapse().mode)
    }

    @Test
    fun onlyFeatureSettingsExposeTheVisibleSubpageBackAction() {
        val featureSettings = MapToolPanelState().select(MapTool.POI).showFeatureSettings()
        val main = featureSettings.back()

        assertTrue(featureSettings.hasFeatureSettingsBack)
        assertEquals(MapToolContentMode.MAIN, main.contentMode)
        assertFalse(main.hasFeatureSettingsBack)
        assertFalse(MapToolPanelState().select(MapTool.POI).hasFeatureSettingsBack)
    }

    @Test
    fun featureSettingsSectionsReturnToRootBeforeTheToolPanel() {
        val root = MapToolPanelState().select(MapTool.MAPS).showFeatureSettings()
        val display = root.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_DISPLAY)

        assertEquals(MapToolFeatureSettingsSection.MAP_DISPLAY, display.featureSettingsSection)
        assertEquals(MapToolFeatureSettingsSection.ROOT, display.back().featureSettingsSection)
        assertEquals(MapToolContentMode.MAIN, display.back().back().contentMode)
    }

    @Test
    fun hikeSettingsReturnToTheSameHikePanel() {
        val hike = MapToolPanelState().select(MapTool.HIKE).resize(0.6f)
        val settings = hike.showFeatureSettings()

        assertEquals(MapTool.HIKE, settings.activeTool)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, settings.contentMode)
        assertEquals(hike, settings.back())
    }

    @Test
    fun layerDisplaySettingsReturnDirectlyToLayers() {
        val layers = MapToolPanelState().select(MapTool.LAYER)
        val display = layers.showFeatureSettings()

        assertEquals(MapToolContentMode.FEATURE_SETTINGS, display.contentMode)
        assertEquals(MapToolFeatureSettingsSection.MAP_DISPLAY, display.featureSettingsSection)
        assertEquals(layers, display.back())
        assertEquals(layers, layers.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_3D))
    }

    @Test
    fun onlineMapSettingsOpenFromMapsAndReturnToTheSettingsRoot() {
        val root = MapToolPanelState().select(MapTool.MAPS).showFeatureSettings()
        val online = root.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_ONLINE)

        assertEquals(MapToolFeatureSettingsSection.MAP_ONLINE, online.featureSettingsSection)
        assertEquals(root, online.back())
    }

    @Test
    fun threeDSettingsOpenOnlyFromMapsAndReturnToTheSettingsRoot() {
        val root = MapToolPanelState().select(MapTool.MAPS).showFeatureSettings()
        val terrain3d = root.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_3D)

        assertEquals(MapToolFeatureSettingsSection.MAP_3D, terrain3d.featureSettingsSection)
        assertEquals(root, terrain3d.back())
        val poiSettings = MapToolPanelState().select(MapTool.POI).showFeatureSettings()
        assertEquals(poiSettings, poiSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_3D))
    }

    @Test
    fun featureSettingsRejectSectionsBelongingToAnotherTool() {
        val poiSettings = MapToolPanelState().select(MapTool.POI).showFeatureSettings()

        assertEquals(
            poiSettings,
            poiSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_TERRAIN),
        )
    }

    @Test
    fun featureSettingsDoNotChangeMapSourceOrOverlayVisibility() {
        val initial =
            PhoneMapUiState(
                source = PhoneMapSource.Offline(PhoneOfflineMap(File("alps.map"))),
                contentVisibility = MapContentVisibility(gpxTracks = true, pois = false),
            )

        val returnedToMain =
            initial
                .selectTool(MapTool.MAPS)
                .showFeatureSettings()
                .onMapBack()

        assertEquals(initial.source, returnedToMain.source)
        assertEquals(initial.contentVisibility, returnedToMain.contentVisibility)
        assertEquals(MapToolContentMode.MAIN, returnedToMain.toolPanel.contentMode)
    }

    @Test
    fun generalSettingsSubpagesUseTheSameSubpageBackStackAsFeatureSettings() {
        val root = MapToolPanelState().select(MapTool.SETTINGS)
        listOf(
            MapToolFeatureSettingsSection.GENERAL_ACTIVITY,
            MapToolFeatureSettingsSection.GENERAL_RECORDING,
            MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN,
            MapToolFeatureSettingsSection.GENERAL_GPS,
            MapToolFeatureSettingsSection.GENERAL_COMPASS,
            MapToolFeatureSettingsSection.GENERAL_ADVANCED,
        ).forEach { section ->
            val page = root.showFeatureSettingsSection(section)

            assertEquals(MapToolContentMode.FEATURE_SETTINGS, page.contentMode)
            assertEquals(section, page.featureSettingsSection)
            // Back lands on the same main page the user left, so its saved scroll state is restored.
            assertEquals(root, page.back())
        }
    }

    @Test
    fun librarySettingsOpenInsideTheLibraryAndBackReturnsToIt() {
        val library = PhoneMapUiState().selectTool(MapTool.LIBRARY)
        val gpxSettings = library.openContentSettings(MapTool.GPX).toolPanel

        assertEquals(MapTool.LIBRARY, gpxSettings.activeTool)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, gpxSettings.contentMode)
        assertEquals(MapTool.GPX, gpxSettings.settingsTool)

        val gpxTools = gpxSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_TOOLS)
        assertEquals(MapToolFeatureSettingsSection.GPX_TOOLS, gpxTools.featureSettingsSection)
        assertEquals(gpxSettings, gpxTools.back())
        assertEquals(library.toolPanel, gpxSettings.back())
        assertEquals(
            gpxSettings,
            gpxSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.MAP_3D),
        )
    }

    @Test
    fun contentSettingsOutsideTheLibraryStillOpenTheirOwnTool() {
        val opened = PhoneMapUiState().selectTool(MapTool.LAYER).openContentSettings(MapTool.POI).toolPanel

        assertEquals(MapTool.POI, opened.activeTool)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, opened.contentMode)
        assertEquals(null, opened.librarySettingsTool)
    }

    @Test
    fun advancedFoldersBackReturnsToThePageThatOpenedThem() {
        val settings = MapToolPanelState().select(MapTool.SETTINGS)
        val storage = settings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GENERAL_DATA)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_ADVANCED, storage.back().featureSettingsSection)

        val guidance = settings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GUIDANCE_ADVANCED)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN, guidance.back().featureSettingsSection)

        val hikeSettings = MapToolPanelState().select(MapTool.HIKE).showFeatureSettings()
        val hikeAdvanced = hikeSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GUIDANCE_ADVANCED)
        assertEquals(MapToolFeatureSettingsSection.GUIDANCE_ADVANCED, hikeAdvanced.featureSettingsSection)
        assertEquals(hikeSettings, hikeAdvanced.back())

        val weather = settings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GENERAL_WEATHER)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_WEATHER, weather.featureSettingsSection)
        assertEquals(settings, weather.back())

        // Best start opens from the Activity gear and from General's TBT settings; Back returns to each.
        val hikeBestStart = hikeSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.HIKE_BEST_START)
        assertEquals(MapToolFeatureSettingsSection.HIKE_BEST_START, hikeBestStart.featureSettingsSection)
        assertEquals(hikeSettings, hikeBestStart.back())
        val generalBestStart = settings.showFeatureSettingsSection(MapToolFeatureSettingsSection.HIKE_BEST_START)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_TURN_BY_TURN, generalBestStart.back().featureSettingsSection)

        val gpxSettings = MapToolPanelState().select(MapTool.GPX).showFeatureSettings()
        val creation = gpxSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_TOOLS)
        val routing = creation.showFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_ROUTING_ADVANCED)
        assertEquals(creation, routing.back())
        val filter = gpxSettings.showFeatureSettingsSection(MapToolFeatureSettingsSection.GPX_ELEVATION_FILTER)
        assertEquals(gpxSettings, filter.back())
    }

    @Test
    fun recordingFoldersBackReturnsToRecordingSettings() {
        val root = MapToolPanelState().select(MapTool.SETTINGS)
        listOf(
            MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD,
            MapToolFeatureSettingsSection.GENERAL_RECORDING_SOURCE,
            MapToolFeatureSettingsSection.GENERAL_RECORDING_ADVANCED,
        ).forEach { section ->
            val page = root.showFeatureSettingsSection(section)
            assertEquals(section, page.featureSettingsSection)
            assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, page.back().featureSettingsSection)
            assertEquals(root, page.back().back())
        }
    }

    @Test
    fun mapModeToggleAndRecenterKeepOrientationAndFollowAsSeparateState() {
        val northUp = PhoneMapMode()
        val headingUp = northUp.toggleOrientation()
        val northUpAgain = headingUp.toggleOrientation()
        val detachedNorthUp = northUp.detachFromLocation()
        val detachedHeadingUp = headingUp.detachFromLocation()

        assertEquals(PhoneMapOrientation.NORTH_UP, northUp.orientation)
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, northUp.follow)
        assertEquals(PhoneMapOrientation.HEADING_UP, headingUp.orientation)
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, headingUp.follow)
        assertEquals(PhoneMapOrientation.NORTH_UP, northUpAgain.orientation)
        assertTrue(detachedNorthUp.isDetachedFromLocation)
        assertEquals(PhoneMapOrientation.NORTH_UP, detachedNorthUp.orientation)
        assertTrue(detachedHeadingUp.isDetachedFromLocation)
        assertEquals(PhoneMapOrientation.HEADING_UP, detachedHeadingUp.orientation)
        assertEquals(northUp, detachedNorthUp.recenterOnLocation())
        assertEquals(headingUp, detachedHeadingUp.recenterOnLocation())
        assertFalse(detachedHeadingUp.recenterOnLocation().isDetachedFromLocation)
    }

    @Test
    fun zoomCommandsAreRendererNeutralAndConsumedOnce() {
        val requested = PhoneMapUiState().requestZoom(1)
        val command = requireNotNull(requested.cameraCommand)

        assertEquals(1L, command.id)
        assertEquals(1, command.zoomDelta)
        assertNull(requested.consumeCommand(command.id).cameraCommand)
    }

    @Test
    fun searchTargetsDetachFollowAndOldCompletionCannotConsumeNewerCommands() {
        val target = PhoneMapCoordinate(48.85, 2.35)
        val first = PhoneMapUiState().requestZoom(1)
        val searched = first.requestSearchTarget(target)
        val command = requireNotNull(searched.cameraCommand)
        assertEquals(target, command.target)
        assertEquals(0, command.zoomDelta)
        assertEquals(2L, command.id)
        assertTrue(searched.mapMode.isDetachedFromLocation)
        assertEquals(command, searched.consumeCommand(1L).cameraCommand)
        assertNull(searched.consumeCommand(command.id).cameraCommand)
        assertEquals(1, requireNotNull(searched.requestZoom(1).cameraCommand).zoomDelta)
    }

    @Test
    fun visibleCenterTargetsCarryTheBarInsetAndCanKeepTheZoom() {
        val target = PhoneMapCoordinate(48.85, 2.35)
        val following = PhoneMapUiState().requestVisibleCenterTarget(target, bottomInsetPx = 96, keepZoom = true)
        val command = requireNotNull(following.cameraCommand)

        assertEquals(target, command.target)
        assertEquals(96, command.visibleCenterBottomInsetPx)
        assertTrue(command.keepZoom)
        assertTrue(following.mapMode.isDetachedFromLocation)
        val negativeInset = requireNotNull(following.requestVisibleCenterTarget(target, -4, false).cameraCommand)
        assertEquals(0, negativeInset.visibleCenterBottomInsetPx)
        // Plain search targets keep the anchor placement.
        val search = requireNotNull(PhoneMapUiState().requestSearchTarget(target).cameraCommand)
        assertNull(search.visibleCenterBottomInsetPx)
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidSearchCoordinatesCannotReachARenderer() {
        PhoneMapUiState().requestSearchTarget(PhoneMapCoordinate(Double.NaN, 2.35))
    }

    @Test
    fun zoomCommandIdsRemainMonotonicAfterConsumption() {
        val first = PhoneMapUiState().requestZoom(1)
        val second = first.consumeCommand(requireNotNull(first.cameraCommand).id).requestZoom(-1)

        assertEquals(1L, requireNotNull(first.cameraCommand).id)
        assertEquals(2L, requireNotNull(second.cameraCommand).id)
    }

    @Test
    fun panelTransitionsPreserveMapSourceAndSemanticVisibility() {
        val initial =
            PhoneMapUiState(
                source = PhoneMapSource.Offline(PhoneOfflineMap(File("alps.map"))),
                contentVisibility = MapContentVisibility(gpxTracks = false, pois = true),
            )

        val changed =
            initial
                .selectTool(MapTool.MAPS)
                .expandTool()
                .collapseTool()
                .onMapBack()

        assertEquals(initial.source, changed.source)
        assertEquals(initial.contentVisibility, changed.contentVisibility)
        assertEquals(MapToolPanelMode.CLOSED, changed.toolPanel.mode)
    }

    @Test
    fun panelTransitionsAndToolSwitchesLeaveRendererInputsUnchanged() {
        val initial =
            PhoneMapUiState(
                source = PhoneMapSource.Offline(PhoneOfflineMap(File("alps.map"))),
                contentVisibility = MapContentVisibility(gpxTracks = true, pois = false),
            ).requestZoom(1)

        val changed =
            initial
                .selectTool(MapTool.MAPS)
                .selectTool(MapTool.GPX)
                .expandTool()
                .collapseTool()
                .closeTool()

        assertEquals(initial.source, changed.source)
        assertEquals(initial.contentVisibility, changed.contentVisibility)
        assertEquals(initial.cameraCommand, changed.cameraCommand)
    }

    @Test
    fun rendererSwitchingRetainsGlobalOverlayVisibility() {
        val visibility = MapContentVisibility(gpxTracks = true, pois = true)
        val offlineMap = PhoneOfflineMap(File("alps.map"))
        val onlineAgain =
            PhoneMapUiState(contentVisibility = visibility)
                .copy(source = PhoneMapSource.Offline(offlineMap))
                .copy(source = PhoneMapSource.Online)

        assertEquals(visibility, onlineAgain.contentVisibility)
    }

    @Test
    fun comparisonAcceptsInstalledOfflineMapsAboveEitherBase() {
        val offlineMap = PhoneOfflineMap(File("alps.map"))
        val onlineWithOfflineLayer =
            PhoneMapUiState()
                .selectComparisonLayer(PhoneMapComparisonLayer.Offline(offlineMap))

        assertTrue(onlineWithOfflineLayer.comparison.isAvailableFor(PhoneMapSource.Online, listOf(offlineMap)))
        assertTrue(
            onlineWithOfflineLayer.comparison.isAvailableFor(
                PhoneMapSource.Offline(offlineMap),
                listOf(offlineMap),
            ),
        )
        assertEquals(
            PhoneMapComparisonLayer.Offline(offlineMap),
            onlineWithOfflineLayer
                .copy(source = PhoneMapSource.Offline(offlineMap))
                .clearUnavailableComparison(listOf(offlineMap))
                .comparison.layer,
        )
    }

    @Test
    fun onlineComparisonSourceCanRemainSelectedAcrossRendererModes() {
        val offlineMap = PhoneOfflineMap(File("alps.map"))
        val onlineLayer = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)
        val state = PhoneMapUiState().selectComparisonLayer(onlineLayer)

        assertTrue(state.comparison.isAvailableFor(PhoneMapSource.Online, listOf(offlineMap)))
        assertTrue(state.comparison.isAvailableFor(PhoneMapSource.Offline(offlineMap), listOf(offlineMap)))
    }

    @Test
    fun comparisonOptionsExcludeTheActiveOnlineSourceByIdentity() {
        val options =
            comparisonLayerOptions(
                base = PhoneMapSource.Online,
                baseOnlineSource = PhoneOnlineMapSource.CYCLOSM,
                offlineMaps = emptyList(),
                onlineSources =
                    listOf(
                        PhoneOnlineMapSource.CYCLOSM,
                        PhoneOnlineMapSource.TRACESTRACK_TOPO,
                        PhoneOnlineMapSource.SATELLITE,
                    ),
            )

        assertFalse(options.contains(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM)))
        assertTrue(options.contains(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.TRACESTRACK_TOPO)))
        assertTrue(options.contains(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.SATELLITE)))
    }

    @Test
    fun panelSettingsPagesShowTheGeneralSettingsShortcut() {
        val layers = PhoneMapUiState().selectTool(MapTool.LAYER)
        val hike = PhoneMapUiState().selectTool(MapTool.HIKE)

        assertFalse(layers.toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
        assertTrue(layers.showFeatureSettings().toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
        assertTrue(hike.showFeatureSettings().toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
        assertFalse(layers.showMapLegend().toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))

        val general = hike.showFeatureSettings().openToolPage(MapTool.SETTINGS, featureSettings = false)
        assertEquals(MapTool.SETTINGS, general.toolPanel.activeTool)
        val generalSection =
            general.copy(
                toolPanel =
                    general.toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.HIKE_BEST_START),
            )
        assertFalse(generalSection.toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
    }

    @Test
    fun settingsPagesFromTheLeftMenuHideTheGeneralSettingsShortcut() {
        val general = PhoneMapUiState().openToolPage(MapTool.SETTINGS, featureSettings = false)
        listOf(MapTool.MAPS, MapTool.GPX, MapTool.POI).forEach { tool ->
            val page = general.openToolPage(tool, featureSettings = true).toolPanel
            assertFalse(tool.name, page.showsGeneralSettingsShortcut(fullScreenPage = true))
        }
    }

    @Test
    fun generalSettingsShortcutKeepsThePanelHeight() {
        val split =
            PhoneMapUiState(toolPanel = MapToolPanelState().select(MapTool.GPX).resize(0.61f))
                .showFeatureSettings()
        val fromSplit = split.openGeneralSettingsAtCurrentSize()
        assertEquals(MapTool.SETTINGS, fromSplit.toolPanel.activeTool)
        assertEquals(MapToolContentMode.MAIN, fromSplit.toolPanel.contentMode)
        assertEquals(MapToolPanelMode.SPLIT, fromSplit.toolPanel.mode)
        assertEquals(0.61f, fromSplit.toolPanel.splitFraction, 0f)
        assertEquals(MapToolPanelMode.EXPANDED, fromSplit.expandTool().toolPanel.mode)

        val fromFull = split.expandTool().openGeneralSettingsAtCurrentSize()
        assertEquals(MapTool.SETTINGS, fromFull.toolPanel.activeTool)
        assertEquals(MapToolPanelMode.EXPANDED, fromFull.toolPanel.mode)
    }

    @Test
    fun recordingGearOpensRecSettingsAtThePanelHeightAndBackReachesGeneral() {
        val rec = PhoneMapUiState(toolPanel = MapToolPanelState().select(MapTool.REC).resize(0.61f))
        assertTrue(rec.toolPanel.showsRecordingPanel())
        assertFalse(rec.closeTool().toolPanel.showsRecordingPanel())

        val settings = rec.openRecordingSettingsAtCurrentSize()
        assertFalse(settings.toolPanel.showsRecordingPanel())
        assertEquals(MapTool.SETTINGS, settings.toolPanel.activeTool)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, settings.toolPanel.contentMode)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, settings.toolPanel.featureSettingsSection)
        assertEquals(MapToolPanelMode.SPLIT, settings.toolPanel.mode)
        assertEquals(0.61f, settings.toolPanel.splitFraction, 0f)

        val back = settings.toolPanel.back()
        assertEquals(MapTool.SETTINGS, back.activeTool)
        assertEquals(MapToolContentMode.MAIN, back.contentMode)
    }
}
