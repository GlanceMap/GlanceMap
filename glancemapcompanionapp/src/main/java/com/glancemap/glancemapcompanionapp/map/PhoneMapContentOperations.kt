package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.diagnostics.timedPhoneAction
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderFile
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxFolderScanResult
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleViewModel
import com.glancemap.glancemapcompanionapp.map.offline.refreshOfflineMapSelections
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreferences
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class PhoneMapContentOperationSlots(
    val ui: MutableState<PhoneMapUiState>,
    val preference: MutableState<PhoneMapSourcePreference>,
    val maps: MutableState<List<PhoneOfflineMap>>,
    val gpxScan: MutableState<PhoneGpxFolderScanResult>,
)

internal data class PhoneMapContentOperationDependencies(
    val renameMap: (PhoneOfflineMap, String) -> PhoneOfflineMap,
    val deleteMap: (PhoneOfflineMap) -> Unit,
    val discoverMaps: () -> List<PhoneOfflineMap>,
    val replaceBundleFile: (String, String, Boolean) -> Unit,
    val replaceMapPreference: (String, String) -> PhoneMapSourcePreference,
    val forgetMapPreference: (String) -> PhoneMapSourcePreference,
    val selectOffline: (PhoneOfflineMap) -> Unit,
    val selectOnline: () -> Unit,
    val refreshBundles: () -> Unit,
    val renameGpxFile: (PhoneGpxFolderFile, String) -> Unit,
    val deleteGpxFile: (PhoneGpxFolderFile) -> Unit,
    val hideGpxFile: (PhoneGpxFolderFile) -> Unit,
    val scanGpxFolder: () -> PhoneGpxFolderScanResult,
    val renameRoute: suspend (String, String) -> Unit,
    val deleteRoute: suspend (String) -> Unit,
    val renamePoi: suspend (String, String) -> String,
    val deletePoi: suspend (String) -> Unit,
)

internal data class PhoneMapContentOperationCallbacks(
    val selectOffline: (PhoneOfflineMap) -> Unit,
    val selectOnline: () -> Unit,
    val renameRoute: suspend (String, String) -> Unit,
    val deleteRoute: suspend (String) -> Unit,
    val renamePoi: suspend (String, String) -> String,
    val deletePoi: suspend (String) -> Unit,
)

internal fun phoneMapContentOperationDependencies(
    services: PhoneMapFileServices,
    preferences: PhoneMapSourcePreferences,
    bundles: PhoneOfflineBundleViewModel,
    callbacks: PhoneMapContentOperationCallbacks,
): PhoneMapContentOperationDependencies =
    PhoneMapContentOperationDependencies(
        renameMap = services.offlineMaps::rename,
        deleteMap = services.offlineMaps::delete,
        discoverMaps = services.offlineMaps::discover,
        replaceBundleFile = services.data.bundles::replaceManagedFileName,
        replaceMapPreference = preferences::replaceOfflineMapName,
        forgetMapPreference = preferences::forgetOfflineMapName,
        selectOffline = callbacks.selectOffline,
        selectOnline = callbacks.selectOnline,
        refreshBundles = bundles::refreshInstalledBundles,
        renameGpxFile = services.gpxFolder::rename,
        deleteGpxFile = services.gpxFolder::delete,
        hideGpxFile = services.gpxFolder.hiddenFiles::hide,
        scanGpxFolder = services.gpxFolder::scanSelectedFolder,
        renameRoute = callbacks.renameRoute,
        deleteRoute = callbacks.deleteRoute,
        renamePoi = callbacks.renamePoi,
        deletePoi = callbacks.deletePoi,
    )

internal class PhoneMapContentOperations(
    private val slots: PhoneMapContentOperationSlots,
    private val dependencies: PhoneMapContentOperationDependencies,
) {
    suspend fun rename(
        target: PhoneMapManagedContent,
        newName: String,
    ) = timedPhoneAction("rename_${target.actionKind()}") { renameUntimed(target, newName) }

    private suspend fun renameUntimed(
        target: PhoneMapManagedContent,
        newName: String,
    ) {
        when (target) {
            is PhoneMapManagedContent.OfflineMap -> renameMap(target.map, newName)
            is PhoneMapManagedContent.Gpx -> renameGpx(target.item, newName)
            is PhoneMapManagedContent.Poi -> {
                val renamed = dependencies.renamePoi(target.source.fileName, newName)
                dependencies.replaceBundleFile(target.source.fileName, renamed, false)
                dependencies.refreshBundles()
            }
        }
    }

    suspend fun delete(target: PhoneMapManagedContent) {
        val action = if (target is PhoneMapManagedContent.Gpx && target.keepsFile) "hide" else "delete"
        timedPhoneAction("${action}_${target.actionKind()}") { deleteUntimed(target) }
    }

    private suspend fun deleteUntimed(target: PhoneMapManagedContent) {
        when (target) {
            is PhoneMapManagedContent.OfflineMap -> deleteMap(target.map)
            is PhoneMapManagedContent.Gpx -> deleteGpx(target.item, target.keepsFile)
            is PhoneMapManagedContent.Poi -> {
                dependencies.deletePoi(target.source.fileName)
                dependencies.refreshBundles()
            }
        }
    }

    private suspend fun renameMap(
        map: PhoneOfflineMap,
        newName: String,
    ) {
        val renamed = withContext(Dispatchers.IO) { dependencies.renameMap(map, newName) }
        dependencies.replaceBundleFile(map.displayName, renamed.displayName, true)
        slots.preference.value = dependencies.replaceMapPreference(map.displayName, renamed.displayName)
        slots.maps.value = withContext(Dispatchers.IO) { dependencies.discoverMaps() }
        val comparison = slots.ui.value.comparison.layer
        if (
            comparison is PhoneMapComparisonLayer.Offline &&
            comparison.map.selectionIdentity == map.selectionIdentity
        ) {
            slots.ui.value = slots.ui.value.selectComparisonLayer(PhoneMapComparisonLayer.Offline(renamed))
        }
        val selectedIdentity = (slots.ui.value.source as? PhoneMapSource.Offline)?.map?.selectionIdentity
        if (selectedIdentity == map.selectionIdentity) dependencies.selectOffline(renamed)
        dependencies.refreshBundles()
    }

    private suspend fun deleteMap(map: PhoneOfflineMap) {
        val selectedIdentity = (slots.ui.value.source as? PhoneMapSource.Offline)?.map?.selectionIdentity
        if (selectedIdentity == map.selectionIdentity) dependencies.selectOnline()
        withContext(Dispatchers.IO) { dependencies.deleteMap(map) }
        slots.preference.value = dependencies.forgetMapPreference(map.displayName)
        slots.maps.value = withContext(Dispatchers.IO) { dependencies.discoverMaps() }
        slots.ui.value = slots.ui.value.refreshOfflineMapSelections(slots.maps.value)
        dependencies.refreshBundles()
    }

    private suspend fun renameGpx(
        item: PhoneMapGpxItem,
        newName: String,
    ) {
        val file =
            slots.gpxScan.value.files
                .firstOrNull { it.id == item.id }
        if (file != null) {
            withContext(Dispatchers.IO) { dependencies.renameGpxFile(file, newName) }
            slots.gpxScan.value = withContext(Dispatchers.IO) { dependencies.scanGpxFolder() }
        } else {
            dependencies.renameRoute(item.id, newName)
        }
    }

    private suspend fun deleteGpx(
        item: PhoneMapGpxItem,
        keepsFile: Boolean,
    ) {
        val file =
            slots.gpxScan.value.files
                .firstOrNull { it.id == item.id }
        if (file != null) {
            withContext(Dispatchers.IO) {
                if (keepsFile) dependencies.hideGpxFile(file) else dependencies.deleteGpxFile(file)
            }
            slots.gpxScan.value = withContext(Dispatchers.IO) { dependencies.scanGpxFolder() }
        } else if (!keepsFile) {
            dependencies.deleteRoute(item.id)
        }
    }
}

/** Fixed token for action timing lines; never the content's name. */
private fun PhoneMapManagedContent.actionKind(): String =
    when (this) {
        is PhoneMapManagedContent.OfflineMap -> "map"
        is PhoneMapManagedContent.Gpx -> "gpx"
        is PhoneMapManagedContent.Poi -> "poi"
    }
