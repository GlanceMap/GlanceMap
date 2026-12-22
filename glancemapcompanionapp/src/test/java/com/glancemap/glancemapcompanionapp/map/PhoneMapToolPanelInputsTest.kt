package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSettings
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneSensorCapabilities
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxCustomizationState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxUiState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleFailure
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleUiState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.source.PhoneRoutingFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationState
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapToolPanelInputsTest {
    @Test
    fun panelShowsCurrentMapAvailabilityAndVisibility() {
        val map = PhoneOfflineMap(File("fixture.map"), "fixture")
        val storageReads = mutableListOf<String>()
        val inputs = inputs(map, storageReads)

        val panel = phoneMapToolPanelState(inputs)

        assertTrue(panel.maps.isLoading)
        assertTrue(panel.maps.offlineDataDownloadBusy)
        assertTrue(requireNotNull(panel.maps.offlineMapAvailability[map.displayName]).hasElevationData)
        assertEquals(5L, panel.maps.offlineDataVersion)
        assertFalse(panel.gpx.globalVisible)
        assertFalse(panel.poi.globalVisible)
        assertTrue(panel.layer.terrain3dEnabled)
        assertEquals(listOf("location", "external", "migration"), storageReads)

        val ready =
            phoneMapToolPanelState(
                inputs.copy(
                    offlineMapDiscoveryFinished = true,
                    bundleUiState = PhoneOfflineBundleUiState(),
                    terrainPreviewActive = false,
                ),
            )
        assertFalse(ready.maps.isLoading)
        assertFalse(ready.maps.offlineDataDownloadBusy)
        assertFalse(ready.layer.terrain3dEnabled)
    }

    private fun inputs(
        map: PhoneOfflineMap,
        storageReads: MutableList<String>,
    ): PhoneMapToolPanelInputs {
        val ui = PhoneMapUiState()
        return PhoneMapToolPanelInputs(
            mapUiState = ui.copy(contentVisibility = ui.contentVisibility.copy(gpxTracks = false, pois = false)),
            mapSettings = PhoneMapSettings(),
            selectedOnlineSource = PhoneOnlineMapSource.OPEN_TOPO,
            offlineMaps = listOf(map),
            offlineMapDiscoveryFinished = false,
            offlineMapLoadingCount = 0,
            hasElevationData = true,
            bundleUiState =
                PhoneOfflineBundleUiState(
                    download = PhoneOfflineBundleDownloadState.Failed(PhoneOfflineBundleFailure.NETWORK),
                ),
            mapSourcePreference = PhoneMapSourcePreference(),
            hasSelectedMapFolder = false,
            hasSelectedElevationFolder = false,
            elevationFolderSync = PhoneElevationFolderSyncResult(),
            hasSelectedRoutingFolder = false,
            routingFolderSync = PhoneRoutingFolderSyncResult(),
            terrainDataVersion = 2L,
            routingDataVersion = 3L,
            offlineThemeConfig = PhoneOfflineThemeCatalog.defaultConfig,
            compassSettings = PhoneCompassSettings(),
            compassState = PhoneCompassState(),
            mapCamera = { defaultPhoneMapCamera },
            gpxUiState = PhoneMapGpxUiState(),
            gpxSettings = PhoneMapGpxSettings(),
            gpxSourceCount = 0,
            hasSelectedGpxFolder = false,
            gpxFolderScan = PhoneGpxFolderScanResult(),
            gpxCustomization = PhoneGpxCustomizationState(),
            gpxSourcesReady = false,
            poiSources = emptyList(),
            poiSettings = PhoneMapPoiSettings(),
            effectiveBaseThemeConfig = PhoneOfflineThemeCatalog.defaultConfig,
            comparisonThemeConfig = PhoneOfflineThemeCatalog.defaultConfig,
            terrainPreviewActive = true,
            generalSettings = PhoneGeneralSettings(),
            sensorCapabilities =
                PhoneSensorCapabilities(false, false, false, false, false, false, false, false, false, false),
            storageLocation = {
                storageReads.add("location")
                PhoneOfflineStorageLocation.INTERNAL
            },
            externalStorageAvailable = {
                storageReads.add("external")
                false
            },
            storageNeedsCanonicalMigration = {
                storageReads.add("migration")
                false
            },
            storageMigration = PhoneOfflineStorageMigrationState(),
        )
    }
}
