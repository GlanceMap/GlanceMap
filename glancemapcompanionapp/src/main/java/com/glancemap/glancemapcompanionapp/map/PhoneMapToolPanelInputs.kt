package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSettings
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleUiState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.source.PhoneRoutingFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationState
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGeneralState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsGpxState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPoiState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.map.tools.phoneOfflineMapAvailability

internal data class PhoneMapToolPanelInputs(
    val mapUiState: PhoneMapUiState,
    val mapSettings: PhoneMapSettings,
    val selectedOnlineSource: PhoneOnlineMapSource,
    val offlineMaps: List<PhoneOfflineMap>,
    val offlineMapDiscoveryFinished: Boolean,
    val offlineMapLoadingCount: Int,
    val hasElevationData: Boolean,
    val bundleUiState: PhoneOfflineBundleUiState,
    val mapSourcePreference: PhoneMapSourcePreference,
    val hasSelectedMapFolder: Boolean,
    val hasSelectedElevationFolder: Boolean,
    val elevationFolderSync: PhoneElevationFolderSyncResult,
    val hasSelectedRoutingFolder: Boolean,
    val routingFolderSync: PhoneRoutingFolderSyncResult,
    val terrainDataVersion: Long,
    val routingDataVersion: Long,
    val offlineThemeConfig: PhoneOfflineThemeConfig,
    val compassSettings: PhoneCompassSettings,
    val compassState: PhoneCompassState,
    val mapCamera: () -> PhoneMapCameraSnapshot,
    val gpxUiState: PhoneMapGpxUiState,
    val gpxSettings: PhoneMapGpxSettings,
    val gpxSourceCount: Int,
    val hasSelectedGpxFolder: Boolean,
    val gpxFolderScan: PhoneGpxFolderScanResult,
    val gpxCustomization: PhoneGpxCustomizationState,
    val gpxSourcesReady: Boolean,
    val poiSources: List<PhoneMapPoiSource>,
    val poiSettings: PhoneMapPoiSettings,
    val effectiveBaseThemeConfig: PhoneOfflineThemeConfig,
    val comparisonThemeConfig: PhoneOfflineThemeConfig,
    val terrainPreviewActive: Boolean,
    val generalSettings: PhoneGeneralSettings,
    val sensorCapabilities: PhoneSensorCapabilities,
    val storageLocation: () -> PhoneOfflineStorageLocation,
    val externalStorageAvailable: () -> Boolean,
    val storageNeedsCanonicalMigration: () -> Boolean,
    val storageMigration: PhoneOfflineStorageMigrationState,
)

internal fun phoneMapToolPanelState(inputs: PhoneMapToolPanelInputs): MapToolsPanelState =
    MapToolsPanelState(
        maps = phoneMapToolsMapsState(inputs),
        gpx = phoneMapToolsGpxState(inputs),
        poi = phoneMapToolsPoiState(inputs),
        layer = phoneMapToolsLayerState(inputs),
        general = phoneMapToolsGeneralState(inputs),
    )

private fun phoneMapToolsMapsState(inputs: PhoneMapToolPanelInputs): MapToolsMapsState =
    MapToolsMapsState(
        source = inputs.mapUiState.source,
        onlineSources =
            PhoneMapRendererCatalog.availableOnlineSources(
                inputs.mapSettings.hiddenOnlineSources,
                inputs.mapSettings.onlineSourceOrder,
            ),
        selectedOnlineSource = inputs.selectedOnlineSource,
        offlineMaps = inputs.offlineMaps,
        isLoading = !inputs.offlineMapDiscoveryFinished || inputs.offlineMapLoadingCount > 0,
        offlineMapAvailability =
            inputs.offlineMaps.associate { map ->
                map.displayName to
                    phoneOfflineMapAvailability(
                        map = map,
                        fallbackHasElevationData = inputs.hasElevationData,
                        bundles = inputs.bundleUiState.installedBundles,
                        healthByAreaId = inputs.bundleUiState.statusByAreaId,
                    )
            },
        preferredOfflineMapName = inputs.mapSourcePreference.offlineMapName,
        hasSelectedFolder = inputs.hasSelectedMapFolder,
        hasElevationData = inputs.hasElevationData,
        hasSelectedElevationFolder = inputs.hasSelectedElevationFolder,
        elevationFolderSync = inputs.elevationFolderSync,
        hasSelectedRoutingFolder = inputs.hasSelectedRoutingFolder,
        routingFolderSync = inputs.routingFolderSync,
        offlineDataVersion = inputs.terrainDataVersion + inputs.routingDataVersion,
        offlineDataDownloadBusy =
            when (inputs.bundleUiState.download) {
                is PhoneOfflineBundleDownloadState.Downloading,
                is PhoneOfflineBundleDownloadState.Paused,
                is PhoneOfflineBundleDownloadState.Stopped,
                is PhoneOfflineBundleDownloadState.Failed,
                -> true
                else -> false
            },
        themeConfig = inputs.offlineThemeConfig,
        settings = inputs.mapSettings,
        compassSettings = inputs.compassSettings,
        compassState = inputs.compassState,
        previewCenter = inputs.mapCamera,
    )

private fun phoneMapToolsGpxState(inputs: PhoneMapToolPanelInputs): MapToolsGpxState =
    MapToolsGpxState(
        items = inputs.gpxUiState.items,
        isLoading = inputs.gpxUiState.isLoading,
        globalVisible = inputs.mapUiState.contentVisibility.gpxTracks,
        settings = inputs.gpxSettings,
        routeLibrarySourceCount = inputs.gpxSourceCount,
        hasSelectedFolder = inputs.hasSelectedGpxFolder,
        selectedFolderName = inputs.gpxFolderScan.folderName,
        folderError = inputs.gpxFolderScan.error,
        hiddenFolderFileCount = inputs.gpxFolderScan.hiddenCount,
        customization = inputs.gpxCustomization,
        sourcesReady = inputs.gpxSourcesReady,
    )

private fun phoneMapToolsPoiState(inputs: PhoneMapToolPanelInputs): MapToolsPoiState =
    MapToolsPoiState(
        sources = inputs.poiSources,
        globalVisible = inputs.mapUiState.contentVisibility.pois,
        settings = inputs.poiSettings,
    )

private fun phoneMapToolsLayerState(inputs: PhoneMapToolPanelInputs): MapToolsLayerState =
    MapToolsLayerState(
        base = inputs.mapUiState.source,
        baseOnlineSource = inputs.selectedOnlineSource,
        offlineMaps = inputs.offlineMaps,
        onlineSources =
            PhoneMapRendererCatalog.availableComparisonOnlineSources(
                inputs.mapSettings.hiddenOnlineSources,
                inputs.mapSettings.onlineSourceOrder,
            ),
        comparison = inputs.mapUiState.comparison,
        baseThemeConfig = inputs.effectiveBaseThemeConfig,
        comparisonThemeConfig = inputs.comparisonThemeConfig,
        hasElevationData = inputs.hasElevationData,
        mapSettings = inputs.mapSettings,
        terrain3dEnabled = inputs.terrainPreviewActive,
        terrainDataVersion = inputs.terrainDataVersion,
    )

private fun phoneMapToolsGeneralState(inputs: PhoneMapToolPanelInputs): MapToolsGeneralState =
    MapToolsGeneralState(
        settings = inputs.generalSettings,
        sensorCapabilities = inputs.sensorCapabilities,
        storageLocation = inputs.storageLocation(),
        externalStorageAvailable = inputs.externalStorageAvailable(),
        storageNeedsCanonicalMigration = inputs.storageNeedsCanonicalMigration(),
        storageMigration = inputs.storageMigration,
    )
