package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxPanelActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiPanelActions
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState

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
    val rescanGpxFolder: () -> Unit,
    val clearGpxFolder: () -> Unit,
    val onPoiSourceVisibilityChanged: (String, Boolean) -> Unit,
    val changeBaseTheme: (PhoneOfflineThemeConfig) -> Unit,
    val saveMapSettings: (PhoneMapSettings) -> PhoneMapSettings,
    val mapSettings: MutableState<PhoneMapSettings>,
    val settingsPage: Boolean,
    val onOpenSettings: (MapTool) -> Unit,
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
        onRescanGpxFolder = inputs.rescanGpxFolder,
        onClearGpxFolder = inputs.clearGpxFolder,
        onPoiVisibilityChanged = inputs.poi::setVisibility,
        onPoiSourceVisibilityChanged = inputs.onPoiSourceVisibilityChanged,
        onShowPoi = inputs.poi::showPoi,
        onRenamePoiSource = { source -> inputs.dialogs.openRename(PhoneMapManagedContent.Poi(source)) },
        onDeletePoiSource = { source -> inputs.dialogs.openDelete(PhoneMapManagedContent.Poi(source)) },
        onDeletePoiSourceNow = { source -> inputs.deleteContent(PhoneMapManagedContent.Poi(source)) },
        onPoiSettingsChanged = inputs.poi::updateSettings,
        onLayerBaseMapChanged = inputs.layer::selectBase,
        onBaseThemeChanged = inputs.changeBaseTheme,
        onComparisonThemeChanged = inputs.layer::changeComparisonTheme,
        onSwapComparison = inputs.layer::requestSwap,
        onComparisonLayerChanged = inputs.layer::selectComparison,
        onComparisonTransparencyChanged = inputs.layer::setTransparency,
        onOpenTerrainPreview = inputs.terrain::togglePreview,
        onLayerMapSettingsChanged = { settings -> inputs.mapSettings.value = inputs.saveMapSettings(settings) },
        onFeatureSettings = { tool ->
            if (inputs.settingsPage) {
                inputs.onOpenSettings(tool)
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
        onGeneralSettingsChanged = { settings -> inputs.generalSettings.value = inputs.saveGeneralSettings(settings) },
        onOpenBundleDownload = inputs.openBundleDownload,
        onStorageChangeRequested = inputs.onStorageChangeRequested,
        onStorageMigrationCancelled = inputs.onStorageMigrationCancelled,
    )
