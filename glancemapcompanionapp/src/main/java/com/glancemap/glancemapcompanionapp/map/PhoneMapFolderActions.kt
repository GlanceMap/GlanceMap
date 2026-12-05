package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxFolderActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineFolderActions
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineFolderDependencies
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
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
                scan = { withContext(Dispatchers.IO) { services.gpxFolder.scanSelectedFolder() } },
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
