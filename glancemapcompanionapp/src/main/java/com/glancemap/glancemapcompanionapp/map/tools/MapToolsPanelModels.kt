package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.PhoneMapDataRequest
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSettings
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderError
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerPreferencesState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneInstalledBundle
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleHealth
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.source.PhoneRoutingFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationState
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult
import java.io.File
import java.util.Locale

internal data class MapToolsMapsState(
    val source: PhoneMapSource,
    val onlineSources: List<PhoneOnlineMapSource>,
    val selectedOnlineSource: PhoneOnlineMapSource,
    val offlineMaps: List<PhoneOfflineMap>,
    val isLoading: Boolean = false,
    val offlineMapAvailability: Map<String, PhoneOfflineMapAvailability> = emptyMap(),
    val preferredOfflineMapName: String? = null,
    val hasSelectedFolder: Boolean,
    val hasElevationData: Boolean = false,
    val hasSelectedElevationFolder: Boolean = false,
    val elevationFolderSync: PhoneElevationFolderSyncResult = PhoneElevationFolderSyncResult(),
    val hasSelectedRoutingFolder: Boolean = false,
    val routingFolderSync: PhoneRoutingFolderSyncResult = PhoneRoutingFolderSyncResult(),
    val offlineDataVersion: Long = 0L,
    val offlineDataDownloadBusy: Boolean = false,
    val themeConfig: PhoneOfflineThemeConfig,
    val settings: PhoneMapSettings = PhoneMapSettings(),
    val compassSettings: PhoneCompassSettings = PhoneCompassSettings(),
    val compassState: PhoneCompassState = PhoneCompassState(),
    /** Centre of the map camera, used for the Library's online map previews. */
    val previewCenter: () -> PhoneMapCameraSnapshot = { defaultPhoneMapCamera },
)

internal data class PhoneOfflineMapAvailability(
    val hasElevationData: Boolean = false,
    val hasRoutingData: Boolean = false,
    val bundleAreaId: String? = null,
)

internal fun phoneOfflineMapAvailability(
    map: PhoneOfflineMap,
    fallbackHasElevationData: Boolean,
    bundles: List<PhoneInstalledBundle>,
    healthByAreaId: Map<String, PhoneOfflineBundleHealth>,
): PhoneOfflineMapAvailability {
    val bundle =
        bundles.firstOrNull { it.mapFileName == map.displayName }
            ?: return PhoneOfflineMapAvailability(
                hasElevationData = fallbackHasElevationData,
            )
    val health = healthByAreaId[bundle.areaId]
    val available = health?.availableFileNames?.toSet()
    val hasElevationData =
        bundle.demTileIds.isNotEmpty() &&
            bundle.demTileIds.all { tileId ->
                available?.contains(tileId.uppercase(Locale.ROOT))
                    ?: bundle.downloadedDemTileIds.any { downloaded ->
                        downloaded.equals(tileId, ignoreCase = true)
                    }
            }
    val hasRoutingData =
        bundle.routingFileNames.isNotEmpty() &&
            bundle.routingFileNames.all { fileName ->
                val safeName = File(fileName).name
                available?.contains(safeName)
                    ?: bundle.downloadedRoutingFileNames.any { downloaded -> File(downloaded).name == safeName }
            }
    return PhoneOfflineMapAvailability(
        hasElevationData = hasElevationData,
        hasRoutingData = hasRoutingData,
        bundleAreaId = bundle.areaId,
    )
}

internal data class MapToolsGpxState(
    val items: List<PhoneMapGpxItem>,
    val isLoading: Boolean,
    val globalVisible: Boolean,
    val settings: PhoneMapGpxSettings,
    val routeLibrarySourceCount: Int,
    val hasSelectedFolder: Boolean,
    val selectedFolderName: String?,
    val folderError: PhoneGpxFolderError?,
    val customization: PhoneGpxCustomizationState = PhoneGpxCustomizationState(),
    val sourcesReady: Boolean = true,
    val hiddenFolderFileCount: Int = 0,
)

internal data class MapToolsPoiState(
    val sources: List<PhoneMapPoiSource>,
    val globalVisible: Boolean,
    val settings: PhoneMapPoiSettings = PhoneMapPoiSettings(),
)

internal data class MapToolsGeneralState(
    val settings: PhoneGeneralSettings = PhoneGeneralSettings(),
    val sensorCapabilities: PhoneSensorCapabilities,
    val storageLocation: PhoneOfflineStorageLocation = PhoneOfflineStorageLocation.INTERNAL,
    val externalStorageAvailable: Boolean = false,
    val storageNeedsCanonicalMigration: Boolean = false,
    val storageMigration: PhoneOfflineStorageMigrationState = PhoneOfflineStorageMigrationState(),
)

internal data class MapToolsLayerState(
    val base: PhoneMapSource,
    val baseOnlineSource: PhoneOnlineMapSource,
    val offlineMaps: List<PhoneOfflineMap>,
    val onlineSources: List<PhoneOnlineMapSource>,
    val comparison: PhoneMapComparisonState,
    val hasElevationData: Boolean,
    val mapSettings: PhoneMapSettings,
    val baseThemeConfig: PhoneOfflineThemeConfig = PhoneOfflineThemeCatalog.defaultConfig,
    val comparisonThemeConfig: PhoneOfflineThemeConfig = PhoneOfflineThemeCatalog.defaultConfig,
    val terrain3dEnabled: Boolean = false,
    val layerPreferences: PhoneLayerPreferencesState = PhoneLayerPreferencesState(),
    /** Layers settings asked to open both tile editors. */
    val tileEditRequested: Boolean = false,
    /** Changes when elevation files are added or removed. */
    val terrainDataVersion: Long = 0L,
)

internal data class MapToolsPanelState(
    val maps: MapToolsMapsState,
    val gpx: MapToolsGpxState,
    val poi: MapToolsPoiState,
    val layer: MapToolsLayerState,
    val general: MapToolsGeneralState,
)

internal data class MapToolsMapsActions(
    val onSelectOnline: (PhoneOnlineMapSource) -> Unit,
    val onSwitchToOnline: () -> Unit,
    val onSelectOffline: (PhoneOfflineMap) -> Unit,
    val onRenameOfflineMap: (PhoneOfflineMap) -> Unit,
    val onDeleteOfflineMap: (PhoneOfflineMap) -> Unit,
    val onDownloadElevationForBundleArea: (String) -> Unit,
    val onImportMap: () -> Unit,
    val onImportElevation: () -> Unit,
    val onSelectElevationFolder: () -> Unit,
    val onRescanElevationFolder: () -> Unit,
    val onClearElevationFolder: () -> Unit,
    val onSelectRoutingFolder: () -> Unit,
    val onRescanRoutingFolder: () -> Unit,
    val onClearRoutingFolder: () -> Unit,
    val onSelectFolder: () -> Unit,
    val onRescanFolder: () -> Unit,
    val onClearFolder: () -> Unit,
    val onOpenSettingsSection: (MapToolFeatureSettingsSection) -> Unit,
    val onSettingsChanged: (PhoneMapSettings) -> Unit,
    val onCompassSettingsChanged: (PhoneCompassSettings) -> Unit,
    val onCalibrateCompass: () -> Unit,
    val onOfflineDataChanged: () -> Unit = {},
    val onDownloadMapData: (PhoneOfflineMap, PhoneMapDataRequest) -> Boolean = { _, _ -> false },
)

internal data class MapToolsLayerActions(
    val onLayerChanged: (PhoneMapComparisonLayer?) -> Unit,
    val onTransparencyChanged: (Float) -> Unit,
    val onMapSettingsChanged: (PhoneMapSettings) -> Unit,
    val onBaseMapChanged: (PhoneMapComparisonLayer) -> Unit = {},
    /** The base map becomes No map; only the base slot (A) offers it. */
    val onNoMapSelected: () -> Unit = {},
    val onSwap: () -> Unit = {},
    val onBaseThemeChanged: (PhoneOfflineThemeConfig) -> Unit = {},
    val onComparisonThemeChanged: (PhoneOfflineThemeConfig) -> Unit = {},
    val onOpenTerrainPreview: (() -> Unit)? = null,
    val onLayerPreferencesChanged: (PhoneLayerPreferencesState) -> Unit = {},
    val onTileEditOpened: () -> Unit = {},
)

internal data class MapToolsPanelActions(
    val maps: MapToolsMapsActions,
    val onGpxVisibilityChanged: (Boolean) -> Unit,
    val onGpxItemToggled: (String) -> Unit,
    val onRenameGpxItem: (PhoneMapGpxItem) -> Unit,
    val onDeleteGpxItem: (PhoneMapGpxItem) -> Unit,
    val onGpxSettingsChanged: (PhoneMapGpxSettings) -> Unit,
    val onSelectGpxFolder: () -> Unit,
    val onRescanGpxFolder: () -> Unit,
    val onClearGpxFolder: () -> Unit,
    val onPoiVisibilityChanged: (Boolean) -> Unit,
    val onPoiSourceVisibilityChanged: (String, Boolean) -> Unit,
    val onRenamePoiSource: (PhoneMapPoiSource) -> Unit,
    val onDeletePoiSource: (PhoneMapPoiSource) -> Unit,
    val onPoiSettingsChanged: (PhoneMapPoiSettings) -> Unit,
    val onComparisonLayerChanged: (PhoneMapComparisonLayer?) -> Unit,
    val onComparisonTransparencyChanged: (Float) -> Unit,
    val onLayerMapSettingsChanged: (PhoneMapSettings) -> Unit,
    val onFeatureSettings: (MapTool) -> Unit,
    val onFeatureSettingsSection: (MapToolFeatureSettingsSection) -> Unit,
    val onGeneralSettingsChanged: (PhoneGeneralSettings) -> Unit,
    val onOpenBundleDownload: () -> Unit,
    val onLayerBaseMapChanged: (PhoneMapComparisonLayer) -> Unit = {},
    val onLayerNoMapSelected: () -> Unit = {},
    val onSwapComparison: () -> Unit = {},
    val onBaseThemeChanged: (PhoneOfflineThemeConfig) -> Unit = {},
    val onComparisonThemeChanged: (PhoneOfflineThemeConfig) -> Unit = {},
    val onOpenTerrainPreview: (() -> Unit)? = null,
    val onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    val onStorageMigrationCancelled: () -> Unit,
    val onAddPoi: () -> Unit = {},
    val onOpenTool: (MapTool) -> Unit = {},
    val onOpenLegendGuide: () -> Unit = {},
    val onSettingsSearchResult: (MapToolSettingsPage) -> Unit = {},
    val onGpxCustomizationChanged: (PhoneGpxCustomizationState) -> Unit = {},
    val onGpxAppearanceAppliedToAll: (PhoneMapGpxSettings) -> Unit = {},
    val onShowHiddenGpxFiles: () -> Unit = {},
    val onDeleteGpxItemNow: suspend (PhoneMapGpxItem) -> Unit = {},
    val onDeletePoiSourceNow: suspend (PhoneMapPoiSource) -> Unit = {},
    val onShowPoi: (PhoneMapPoi) -> Unit = {},
)
