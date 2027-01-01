package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelActions
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelDependencies
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolFeatureSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.MapToolSettingsPage
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapToolPanelActionInputsTest {
    @Test
    fun panelActionsUseCurrentUiAndRouteContentToTheCorrectOperations() =
        runBlocking {
            val f = Fixture(this)
            val item = PhoneMapGpxItem("route", "route.gpx", PhoneMapGpxTrack("route", emptyList()), true)
            f.actions.onRenameGpxItem(item)
            assertEquals(PhoneMapManagedContent.Gpx(item), f.dialogs.renameTarget)
            f.actions.onDeleteGpxItem(item)
            assertEquals(PhoneMapManagedContent.Gpx(item), f.dialogs.deleteTarget)
            f.actions.onDeleteGpxItemNow(item)
            assertEquals(listOf(PhoneMapManagedContent.Gpx(item)), f.deleted)
            f.ui.value = f.ui.value.copy(toolLauncherExpanded = true)
            val expected = f.ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
            f.actions.onOpenTool(MapTool.HIKE)
            assertEquals(expected, f.ui.value)
            f.actions.onFeatureSettings(MapTool.POI)
            assertEquals(MapTool.POI, f.ui.value.toolPanel.settingsTool)
        }

    @Test
    fun rescanKeepsFilesHiddenAndShowHiddenBringsThemBack() =
        runBlocking {
            val f = Fixture(this)
            f.actions.onRescanGpxFolder()
            f.actions.onShowHiddenGpxFiles()
            assertEquals(listOf("rescan-gpx:false", "rescan-gpx:true"), f.events)
        }

    @Test
    fun settingsPageUsesExternalNavigationAndDoesNotMutatePanel() =
        runBlocking {
            val f = Fixture(this, settingsPage = true)
            val before = f.ui.value
            f.actions.onFeatureSettings(MapTool.POI)
            assertEquals(listOf(MapTool.POI), f.openedSettings)
            assertEquals(before, f.ui.value)
            f.actions.onGpxVisibilityChanged(false)
            assertTrue(f.events.contains("clear-analysis"))
        }

    @Test
    fun aSearchResultOpensItsPageAndTellsTheHostOnlyForContentSettings() =
        runBlocking {
            val display = MapToolSettingsPage(MapTool.MAPS, MapToolFeatureSettingsSection.MAP_DISPLAY)
            val gps = MapToolSettingsPage(MapTool.SETTINGS, MapToolFeatureSettingsSection.GENERAL_GPS)
            val page = Fixture(this, settingsPage = true)
            listOf(gps, display).forEach { result ->
                page.actions.onSettingsSearchResult(result)
                assertEquals(result.section, page.ui.value.toolPanel.featureSettingsSection)
            }
            assertEquals(listOf(MapTool.MAPS), page.openedSettings)

            val panel = Fixture(this)
            panel.actions.onSettingsSearchResult(display)
            assertEquals(MapTool.MAPS, panel.ui.value.toolPanel.settingsTool)
            assertTrue(panel.openedSettings.isEmpty())
        }

    private class Fixture(
        scope: CoroutineScope,
        settingsPage: Boolean = false,
    ) {
        val ui = mutableStateOf(PhoneMapUiState())
        val dialogs = PhoneMapContentDialogState()
        val deleted = mutableListOf<PhoneMapManagedContent>()
        val openedSettings = mutableListOf<MapTool>()
        val events = mutableListOf<String>()
        val gpx =
            PhoneMapGpxPanelActions(
                PhoneMapGpxPanelDependencies(
                    ui = ui,
                    settings = mutableStateOf(PhoneMapGpxSettings()),
                    items = { emptyList() },
                    analysis = { null },
                    clearAnalysis = { events.add("clear-analysis") },
                    invalidateAnalysis = {},
                    toggleItem = {},
                    saveSettings = { it },
                    applyAppearanceToAll = { _, next -> next },
                ),
            )
        val poi =
            PhoneMapPoiPanelActions(
                PhoneMapPoiPanelDependencies(
                    ui = ui,
                    selectedPoi = mutableStateOf(null),
                    settings = mutableStateOf(PhoneMapPoiSettings()),
                    currentCamera = { defaultPhoneMapCamera },
                    saveSettings = { it },
                ),
            )
        val layer =
            PhoneMapLayerPanelActions(
                scope,
                PhoneMapLayerPanelDependencies(
                    ui = ui,
                    comparisonTheme = mutableStateOf(PhoneOfflineThemeCatalog.defaultConfig),
                    saveComparisonTheme = { it },
                    validateOffline = { null },
                    currentOfflineMaps = { emptyList() },
                    onValidationError = {},
                    selectOnline = {},
                    selectOffline = {},
                ),
            )
        val terrain =
            PhoneMapTerrainPanelActions(
                PhoneMapTerrainPanelSlots(
                    mutableStateOf(null),
                    mutableStateOf(false),
                    arrayOfNulls(1),
                    doubleArrayOf(0.0),
                ),
                PhoneMapTerrainPanelDependencies(
                    currentUi = { ui.value },
                    currentCamera = { defaultPhoneMapCamera },
                    baseOfflineMap = { null },
                    onlineProvider = { PhoneMapRendererCatalog.mainOnlineRasterProvider },
                    currentSettings = { PhoneMapSettings() },
                    currentTheme = { PhoneOfflineThemeCatalog.defaultConfig },
                    terrainDataVersion = { 0L },
                ),
            )
        val maps =
            MapToolsMapsActions(
                onSelectOnline = {},
                onSwitchToOnline = {},
                onSelectOffline = {},
                onRenameOfflineMap = {},
                onDeleteOfflineMap = {},
                onDownloadElevationForBundleArea = {},
                onImportMap = {},
                onImportElevation = {},
                onSelectElevationFolder = {},
                onRescanElevationFolder = {},
                onClearElevationFolder = {},
                onSelectRoutingFolder = {},
                onRescanRoutingFolder = {},
                onClearRoutingFolder = {},
                onSelectFolder = {},
                onRescanFolder = {},
                onClearFolder = {},
                onOpenSettingsSection = {},
                onSettingsChanged = {},
                onCompassSettingsChanged = {},
                onCalibrateCompass = {},
            )
        val actions =
            phoneMapToolPanelActions(
                PhoneMapToolPanelActionInputs(
                    ui = ui,
                    maps = maps,
                    gpx = gpx,
                    poi = poi,
                    layer = layer,
                    terrain = terrain,
                    dialogs = dialogs,
                    deleteContent = { deleted.add(it) },
                    onAddPoi = {},
                    saveGpxCustomization = {},
                    selectGpxFolder = {},
                    rescanGpxFolder = { showHidden -> events.add("rescan-gpx:$showHidden") },
                    clearGpxFolder = {},
                    onPoiSourceVisibilityChanged = { _, _ -> },
                    changeBaseTheme = {},
                    saveMapSettings = { it },
                    mapSettings = mutableStateOf(PhoneMapSettings()),
                    settingsPage = settingsPage,
                    navigation = MapNavigationActions(onOpenSettings = { openedSettings.add(it) }),
                    saveGeneralSettings = { it },
                    generalSettings = mutableStateOf(PhoneGeneralSettings()),
                    openBundleDownload = {},
                    onStorageChangeRequested = {},
                    onStorageMigrationCancelled = {},
                ),
            )
    }
}
