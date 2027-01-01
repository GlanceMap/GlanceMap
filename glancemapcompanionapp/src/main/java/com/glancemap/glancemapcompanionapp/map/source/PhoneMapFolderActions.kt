package com.glancemap.glancemapcompanionapp.map.source

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderError
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapFolderSyncResult
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapImportResult
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderError
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PhoneMapFolderActions(
    val gpx: PhoneMapGpxFolderActions,
    val elevation: PhoneMapElevationFolderActions,
    val routing: PhoneMapRoutingFolderActions,
    val offline: PhoneMapOfflineFolderActions,
)

internal data class PhoneMapOfflineFolderUi(
    val maps: MutableState<List<PhoneOfflineMap>>,
    val error: MutableState<PhoneOfflineMapError?>,
    val withLoading: suspend (suspend () -> Unit) -> Unit,
    val switchToOffline: (PhoneOfflineMap) -> Unit,
)

internal fun phoneMapFolderActions(
    services: PhoneMapFileServices,
    state: PhoneMapFolderState,
    hasElevationData: MutableState<Boolean>,
    terrainVersion: MutableState<Long>,
    offlineUi: PhoneMapOfflineFolderUi,
): PhoneMapFolderActions =
    PhoneMapFolderActions(
        gpx =
            PhoneMapGpxFolderActions(
                scan = { showHidden ->
                    withContext(Dispatchers.IO) {
                        if (showHidden) services.gpxFolder.hiddenFiles.showAll()
                        services.gpxFolder.scanSelectedFolder(forceRescan = true)
                    }
                },
                hasSelected = services.gpxFolder::hasSelectedFolder,
                setScan = { state.gpxScan.value = it },
                setHasSelected = { state.gpxSelected.value = it },
                clearFolder = services.gpxFolder::clearSelectedFolder,
            ),
        elevation =
            PhoneMapElevationFolderActions(
                PhoneMapElevationFolderDependencies(
                    sync = { withContext(Dispatchers.IO) { services.elevationFolder.syncSelectedFolder() } },
                    hasSelected = services.elevationFolder::hasSelectedFolder,
                    hasData = { withContext(Dispatchers.IO) { services.elevation.hasData() } },
                    setSync = { state.elevationSync.value = it },
                    setHasSelected = { state.elevationSelected.value = it },
                    setHasData = { hasElevationData.value = it },
                    advanceTerrainVersion = { terrainVersion.value += 1L },
                    invalidateElevation = services.data.elevationRepository::invalidate,
                    clearFolder = services.elevationFolder::clearSelectedFolder,
                ),
            ),
        routing =
            PhoneMapRoutingFolderActions(
                PhoneMapRoutingFolderDependencies(
                    sync = { withContext(Dispatchers.IO) { services.routingFolder.syncSelectedFolder() } },
                    hasSelected = services.routingFolder::hasSelectedFolder,
                    setSync = { state.routingSync.value = it },
                    setHasSelected = { state.routingSelected.value = it },
                    advanceRoutingVersion = { state.routingVersion.value += 1L },
                    clearFolder = services.routingFolder::clearSelectedFolder,
                ),
            ),
        offline =
            PhoneMapOfflineFolderActions(
                PhoneMapOfflineFolderDependencies(
                    withLoading = offlineUi.withLoading,
                    sync = { withContext(Dispatchers.IO) { services.mapFolder.syncSelectedFolder() } },
                    discover = { withContext(Dispatchers.IO) { services.offlineMaps.discover() } },
                    hasSelected = services.mapFolder::hasSelectedFolder,
                    setMaps = { offlineUi.maps.value = it },
                    setHasSelected = { state.mapSelected.value = it },
                    setError = { offlineUi.error.value = it },
                    switchToOffline = offlineUi.switchToOffline,
                    clearFolder = services.mapFolder::clearSelectedFolder,
                ),
            ),
    )

internal data class PhoneMapElevationFolderDependencies(
    val sync: suspend () -> PhoneElevationFolderSyncResult,
    val hasSelected: () -> Boolean,
    val hasData: suspend () -> Boolean,
    val setSync: (PhoneElevationFolderSyncResult) -> Unit,
    val setHasSelected: (Boolean) -> Unit,
    val setHasData: (Boolean) -> Unit,
    val advanceTerrainVersion: () -> Unit,
    val invalidateElevation: () -> Unit,
    val clearFolder: () -> Unit,
)

internal class PhoneMapElevationFolderActions(
    private val dependencies: PhoneMapElevationFolderDependencies,
) {
    suspend fun select(selectFolder: suspend () -> PhoneElevationFolderError?) {
        val error = selectFolder()
        if (error != null) {
            dependencies.setSync(PhoneElevationFolderSyncResult(error = error))
            return
        }
        rescan()
    }

    suspend fun rescan() {
        dependencies.setSync(dependencies.sync())
        dependencies.setHasSelected(dependencies.hasSelected())
        refreshData()
    }

    suspend fun refreshData() {
        dependencies.setHasData(dependencies.hasData())
        dependencies.advanceTerrainVersion()
        dependencies.invalidateElevation()
    }

    fun imported(count: Int) {
        if (count > 0) {
            dependencies.setHasData(true)
            dependencies.advanceTerrainVersion()
            dependencies.invalidateElevation()
        }
    }

    fun clear() {
        dependencies.clearFolder()
        dependencies.setHasSelected(false)
        dependencies.setSync(PhoneElevationFolderSyncResult())
    }
}

internal data class PhoneMapRoutingFolderDependencies(
    val sync: suspend () -> PhoneRoutingFolderSyncResult,
    val hasSelected: () -> Boolean,
    val setSync: (PhoneRoutingFolderSyncResult) -> Unit,
    val setHasSelected: (Boolean) -> Unit,
    val advanceRoutingVersion: () -> Unit,
    val clearFolder: () -> Unit,
)

internal class PhoneMapRoutingFolderActions(
    private val dependencies: PhoneMapRoutingFolderDependencies,
) {
    suspend fun select(selectFolder: suspend () -> PhoneRoutingFolderError?) {
        val error = selectFolder()
        if (error != null) {
            dependencies.setSync(PhoneRoutingFolderSyncResult(error = error))
            return
        }
        rescan()
    }

    suspend fun rescan() {
        dependencies.setSync(dependencies.sync())
        dependencies.advanceRoutingVersion()
        dependencies.setHasSelected(dependencies.hasSelected())
    }

    fun clear() {
        dependencies.clearFolder()
        dependencies.setHasSelected(false)
        dependencies.setSync(PhoneRoutingFolderSyncResult())
    }
}

internal class PhoneMapGpxFolderActions(
    private val scan: suspend (showHidden: Boolean) -> PhoneGpxFolderScanResult,
    private val hasSelected: () -> Boolean,
    private val setScan: (PhoneGpxFolderScanResult) -> Unit,
    private val setHasSelected: (Boolean) -> Unit,
    private val clearFolder: () -> Unit,
) {
    suspend fun select(selectFolder: suspend () -> PhoneGpxFolderError?) {
        val error = selectFolder()
        if (error != null) {
            setScan(PhoneGpxFolderScanResult(error = error))
            return
        }
        rescan()
    }

    /** [showHidden] also brings back the files the user removed from the Library. */
    suspend fun rescan(showHidden: Boolean = false) {
        setScan(scan(showHidden))
        setHasSelected(hasSelected())
    }

    fun clear() {
        clearFolder()
        setHasSelected(false)
        setScan(PhoneGpxFolderScanResult())
    }
}

internal data class PhoneMapOfflineFolderDependencies(
    val withLoading: suspend (suspend () -> Unit) -> Unit,
    val sync: suspend () -> PhoneOfflineMapFolderSyncResult,
    val discover: suspend () -> List<PhoneOfflineMap>,
    val hasSelected: () -> Boolean,
    val setMaps: (List<PhoneOfflineMap>) -> Unit,
    val setHasSelected: (Boolean) -> Unit,
    val setError: (PhoneOfflineMapError?) -> Unit,
    val switchToOffline: (PhoneOfflineMap) -> Unit,
    val clearFolder: () -> Unit,
)

internal class PhoneMapOfflineFolderActions(
    private val dependencies: PhoneMapOfflineFolderDependencies,
) {
    suspend fun selectMap(
        map: PhoneOfflineMap,
        validate: suspend () -> PhoneOfflineMapError?,
    ) {
        val error = validate()
        if (error == null) {
            dependencies.switchToOffline(map)
        } else {
            dependencies.setError(error)
        }
    }

    suspend fun importMap(performImport: suspend () -> PhoneOfflineMapImportResult) {
        dependencies.withLoading {
            when (val result = performImport()) {
                is PhoneOfflineMapImportResult.Success -> {
                    dependencies.setMaps(dependencies.discover())
                    dependencies.switchToOffline(result.map)
                }
                is PhoneOfflineMapImportResult.Failure -> dependencies.setError(result.error)
            }
        }
    }

    suspend fun select(selectFolder: suspend () -> PhoneOfflineMapError?) {
        dependencies.withLoading {
            val error = selectFolder()
            if (error != null) {
                dependencies.setError(error)
                return@withLoading
            }
            syncFolder()
        }
    }

    suspend fun rescan() {
        dependencies.withLoading { syncFolder() }
    }

    fun clear() {
        dependencies.clearFolder()
        dependencies.setHasSelected(false)
    }

    private suspend fun syncFolder() {
        val result = dependencies.sync()
        dependencies.setMaps(dependencies.discover())
        dependencies.setHasSelected(dependencies.hasSelected())
        dependencies.setError(result.error)
    }
}
