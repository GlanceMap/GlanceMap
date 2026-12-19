package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonRequestActions
import com.glancemap.glancemapcompanionapp.map.comparison.requestPhoneMapComparisonSelection
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.openSettingsSearchResult
import kotlinx.coroutines.CoroutineScope

internal data class PhoneMapToolPanelActionInputs(
    val ui: MutableState<PhoneMapUiState>,
    val maps: MapToolsMapsActions,
    val gpx: PhoneMapGpxPanelActions,
    val poi: PhoneMapPoiPanelActions,
    val layer: PhoneMapLayerPanelActions,
    val terrain: PhoneMapTerrainPanelActions,
    val dialogs: PhoneMapContentDialogState,
    val deleteContent: suspend (PhoneMapManagedContent) -> Unit,
    val onAddPoi: () -> Unit,
    val saveGpxCustomization: (PhoneGpxCustomizationState) -> Unit,
    val selectGpxFolder: () -> Unit,
    val rescanGpxFolder: (showHidden: Boolean) -> Unit,
    val clearGpxFolder: () -> Unit,
    val onPoiSourceVisibilityChanged: (String, Boolean) -> Unit,
    val changeBaseTheme: (PhoneOfflineThemeConfig) -> Unit,
    val saveMapSettings: (PhoneMapSettings) -> PhoneMapSettings,
    val mapSettings: MutableState<PhoneMapSettings>,
    val settingsPage: Boolean,
    val navigation: MapNavigationActions,
    val saveGeneralSettings: (PhoneGeneralSettings) -> PhoneGeneralSettings,
    val generalSettings: MutableState<PhoneGeneralSettings>,
    val openBundleDownload: () -> Unit,
    val onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    val onStorageMigrationCancelled: () -> Unit,
)

internal fun phoneMapToolPanelActions(inputs: PhoneMapToolPanelActionInputs): MapToolsPanelActions =
    MapToolsPanelActions(
        maps = inputs.maps,
        onAddPoi = inputs.onAddPoi,
        onOpenTool = { tool -> inputs.ui.value = inputs.ui.value.openToolPage(tool, featureSettings = false) },
        onGpxVisibilityChanged = inputs.gpx::setVisibility,
        onGpxItemToggled = inputs.gpx::toggleItem,
        onRenameGpxItem = { item -> inputs.dialogs.openRename(PhoneMapManagedContent.Gpx(item)) },
        onDeleteGpxItem = { item -> inputs.dialogs.openDelete(PhoneMapManagedContent.Gpx(item)) },
        onDeleteGpxItemNow = { item -> inputs.deleteContent(PhoneMapManagedContent.Gpx(item)) },
        onGpxSettingsChanged = inputs.gpx::updateSettings,
        onGpxCustomizationChanged = inputs.saveGpxCustomization,
        onGpxAppearanceAppliedToAll = inputs.gpx::applyAppearanceToAll,
        onSelectGpxFolder = inputs.selectGpxFolder,
        onRescanGpxFolder = { inputs.rescanGpxFolder(false) },
        onShowHiddenGpxFiles = { inputs.rescanGpxFolder(true) },
        onClearGpxFolder = inputs.clearGpxFolder,
        onPoiVisibilityChanged = inputs.poi::setVisibility,
        onPoiSourceVisibilityChanged = inputs.onPoiSourceVisibilityChanged,
        onShowPoi = inputs.poi::showPoi,
        onRenamePoiSource = { source -> inputs.dialogs.openRename(PhoneMapManagedContent.Poi(source)) },
        onDeletePoiSource = { source -> inputs.dialogs.openDelete(PhoneMapManagedContent.Poi(source)) },
        onDeletePoiSourceNow = { source -> inputs.deleteContent(PhoneMapManagedContent.Poi(source)) },
        onPoiSettingsChanged = inputs.poi::updateSettings,
        onLayerBaseMapChanged = inputs.layer::selectBase,
        onLayerNoMapSelected = inputs.layer::selectNoMap,
        onBaseThemeChanged = inputs.changeBaseTheme,
        onComparisonThemeChanged = inputs.layer::changeComparisonTheme,
        onSwapComparison = inputs.layer::requestSwap,
        onComparisonLayerChanged = inputs.layer::selectComparison,
        onComparisonTransparencyChanged = inputs.layer::setTransparency,
        onOpenTerrainPreview = inputs.terrain::togglePreview,
        onLayerMapSettingsChanged = { settings -> inputs.mapSettings.value = inputs.saveMapSettings(settings) },
        onFeatureSettings = { tool ->
            if (inputs.settingsPage) {
                inputs.navigation.onOpenSettings(tool)
            } else {
                inputs.ui.value = inputs.ui.value.openContentSettings(tool)
            }
        },
        onFeatureSettingsSection = { section ->
            inputs.ui.value =
                inputs.ui.value.copy(
                    toolPanel =
                        inputs.ui.value.toolPanel
                            .showFeatureSettingsSection(section),
                )
        },
        onSettingsSearchResult = { page ->
            inputs.ui.value = inputs.ui.value.openSettingsSearchResult(page)
            if (inputs.settingsPage && page.tool != MapTool.SETTINGS) inputs.navigation.onOpenSettings(page.tool)
        },
        onGeneralSettingsChanged = { settings -> inputs.generalSettings.value = inputs.saveGeneralSettings(settings) },
        onOpenBundleDownload = inputs.openBundleDownload,
        onOpenLegendGuide = inputs.navigation.onOpenLegendGuide,
        onStorageChangeRequested = inputs.onStorageChangeRequested,
        onStorageMigrationCancelled = inputs.onStorageMigrationCancelled,
    )

internal data class PhoneMapLayerPanelDependencies(
    val ui: MutableState<PhoneMapUiState>,
    val comparisonTheme: MutableState<PhoneOfflineThemeConfig>,
    val saveComparisonTheme: (PhoneOfflineThemeConfig) -> PhoneOfflineThemeConfig,
    val validateOffline: suspend (PhoneOfflineMap) -> PhoneOfflineMapError?,
    val currentOfflineMaps: () -> List<PhoneOfflineMap>,
    val onValidationError: (PhoneOfflineMapError) -> Unit,
    val selectOnline: (PhoneOnlineMapSource) -> Unit,
    val selectOffline: (PhoneOfflineMap) -> Unit,
    val selectNoMap: () -> Unit = {},
)

internal class PhoneMapLayerPanelActions(
    private val scope: CoroutineScope,
    private val dependencies: PhoneMapLayerPanelDependencies,
) {
    fun selectBase(layer: PhoneMapComparisonLayer) {
        when (layer) {
            is PhoneMapComparisonLayer.Online -> dependencies.selectOnline(layer.source)
            is PhoneMapComparisonLayer.Offline -> dependencies.selectOffline(layer.map)
        }
    }

    fun selectNoMap() {
        dependencies.selectNoMap()
    }

    fun changeComparisonTheme(config: PhoneOfflineThemeConfig) {
        dependencies.comparisonTheme.value = dependencies.saveComparisonTheme(config)
    }

    fun requestSwap() {
        dependencies.ui.value =
            dependencies.ui.value.copy(
                comparison =
                    dependencies.ui.value.comparison
                        .copy(swapRequested = true),
            )
    }

    fun selectComparison(layer: PhoneMapComparisonLayer?) {
        requestPhoneMapComparisonSelection(
            scope = scope,
            layer = layer,
            actions =
                PhoneMapComparisonRequestActions(
                    currentState = { dependencies.ui.value },
                    setState = { dependencies.ui.value = it },
                    persistOfflineTheme = {
                        dependencies.comparisonTheme.value =
                            dependencies.saveComparisonTheme(dependencies.comparisonTheme.value)
                    },
                    validateOffline = dependencies.validateOffline,
                    currentOfflineMaps = dependencies.currentOfflineMaps,
                    onValidationError = dependencies.onValidationError,
                ),
        )
    }

    fun setTransparency(percent: Float) {
        dependencies.ui.value = dependencies.ui.value.setComparisonTransparency(percent)
    }
}

internal data class PhoneMapGpxPanelDependencies(
    val ui: MutableState<PhoneMapUiState>,
    val settings: MutableState<PhoneMapGpxSettings>,
    val items: () -> List<PhoneMapGpxItem>,
    val analysis: () -> PhoneMapRouteAnalysis?,
    val clearAnalysis: () -> Unit,
    val invalidateAnalysis: () -> Unit,
    val toggleItem: (String) -> Unit,
    val saveSettings: (PhoneMapGpxSettings) -> PhoneMapGpxSettings,
    val applyAppearanceToAll: (PhoneMapGpxSettings, PhoneMapGpxSettings) -> PhoneMapGpxSettings,
)

internal class PhoneMapGpxPanelActions(
    private val dependencies: PhoneMapGpxPanelDependencies,
) {
    fun setVisibility(visible: Boolean) {
        if (!visible) dependencies.clearAnalysis()
        dependencies.ui.value =
            dependencies.ui.value.copy(
                contentVisibility =
                    dependencies.ui.value.contentVisibility
                        .copy(gpxTracks = visible),
            )
    }

    fun toggleItem(id: String) {
        val disablesRouteSource =
            dependencies.analysis()?.trackId == id &&
                dependencies.items().firstOrNull { item -> item.id == id }?.enabled == true
        if (disablesRouteSource) {
            dependencies.clearAnalysis()
        } else {
            dependencies.invalidateAnalysis()
        }
        dependencies.toggleItem(id)
    }

    fun updateSettings(settings: PhoneMapGpxSettings) {
        if (!settings.inspectionEnabled) dependencies.clearAnalysis() else dependencies.invalidateAnalysis()
        dependencies.settings.value = dependencies.saveSettings(settings)
    }

    fun applyAppearanceToAll(settings: PhoneMapGpxSettings) {
        dependencies.settings.value = dependencies.applyAppearanceToAll(dependencies.settings.value, settings)
    }
}

internal data class PhoneMapPoiPanelDependencies(
    val ui: MutableState<PhoneMapUiState>,
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val settings: MutableState<PhoneMapPoiSettings>,
    val currentCamera: () -> PhoneMapCameraSnapshot,
    val saveSettings: (PhoneMapPoiSettings) -> PhoneMapPoiSettings,
)

internal class PhoneMapPoiPanelActions(
    private val dependencies: PhoneMapPoiPanelDependencies,
) {
    fun setVisibility(visible: Boolean) {
        dependencies.ui.value =
            dependencies.ui.value.copy(
                contentVisibility =
                    dependencies.ui.value.contentVisibility
                        .copy(pois = visible),
            )
    }

    fun showPoi(poi: PhoneMapPoi) {
        dependencies.selectedPoi.value = poi
        val target = PhoneMapCoordinate(poi.location.latitude, poi.location.longitude)
        dependencies.ui.value =
            dependencies.ui.value.requestSearchTarget(target, dependencies.currentCamera().bearingDegrees)
    }

    fun updateSettings(settings: PhoneMapPoiSettings) {
        dependencies.settings.value = dependencies.saveSettings(settings)
    }
}
