package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSensorSource
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassSettings
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleViewModel
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapPreferences
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFilePickerHandlers
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFilePickers
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFolderActions
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsMapsActions
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the file and folder pickers do with the documents the user chose. */
internal fun phoneMapFilePickerHandlers(
    context: Context,
    scope: CoroutineScope,
    services: PhoneMapFileServices,
    folders: PhoneMapFolderActions,
): PhoneMapFilePickerHandlers =
    PhoneMapFilePickerHandlers(
        map = { uri ->
            scope.launch {
                folders.offline.importMap {
                    withContext(Dispatchers.IO) { services.offlineMaps.import(context.contentResolver, uri) }
                }
            }
        },
        elevationFiles = { uris ->
            scope.launch {
                val imported =
                    withContext(Dispatchers.IO) {
                        services.elevation.import(context.contentResolver, uris)
                    }
                folders.elevation.imported(imported)
            }
        },
        elevationFolder = { treeUri ->
            scope.launch {
                folders.elevation.select {
                    withContext(Dispatchers.IO) { services.elevationFolder.selectFolder(treeUri) }
                }
            }
        },
        routingFolder = { treeUri ->
            scope.launch {
                folders.routing.select {
                    withContext(Dispatchers.IO) { services.routingFolder.selectFolder(treeUri) }
                }
            }
        },
        mapFolder = { treeUri ->
            scope.launch {
                folders.offline.select {
                    withContext(Dispatchers.IO) { services.mapFolder.selectFolder(treeUri) }
                }
            }
        },
        gpxFolder = { treeUri ->
            scope.launch {
                folders.gpx.select {
                    withContext(Dispatchers.IO) { services.gpxFolder.selectFolder(treeUri) }
                }
            }
        },
    )

/** The map screen state the Maps panel changes. */
internal data class PhoneMapMapsPanelSlots(
    val ui: MutableState<PhoneMapUiState>,
    val mapSettings: MutableState<PhoneMapSettings>,
    val compassSettings: MutableState<PhoneCompassSettings>,
    val terrainVersion: MutableState<Long>,
    val hasElevationData: MutableState<Boolean>,
    val showBundleDownload: MutableState<Boolean>,
    val bundleAreaId: MutableState<String?>,
    val showThemeSelector: MutableState<Boolean>,
)

/** Everything the Maps panel's actions use besides [PhoneMapMapsPanelSlots]. */
internal data class PhoneMapMapsPanelInputs(
    val scope: CoroutineScope,
    val services: PhoneMapFileServices,
    val preferences: PhoneMapPreferences,
    val slots: PhoneMapMapsPanelSlots,
    val folders: PhoneMapFolderActions,
    val pickers: PhoneMapFilePickers,
    val bundles: PhoneOfflineBundleViewModel,
    val dialogs: PhoneMapContentDialogState,
    val compass: PhoneCompassSensorSource,
    val selectOnline: (PhoneOnlineMapSource) -> Unit,
    val switchToOnline: () -> Unit,
)

internal fun phoneMapToolsMapsActions(inputs: PhoneMapMapsPanelInputs): MapToolsMapsActions {
    val scope = inputs.scope
    val folders = inputs.folders
    val pickers = inputs.pickers
    val slots = inputs.slots
    return MapToolsMapsActions(
        onSelectOnline = inputs.selectOnline,
        onSwitchToOnline = inputs.switchToOnline,
        onSelectOffline = { selectedMap ->
            scope.launch {
                folders.offline.selectMap(selectedMap) {
                    withContext(Dispatchers.IO) { inputs.services.offlineMaps.validate(selectedMap) }
                }
            }
        },
        onRenameOfflineMap = { map -> inputs.dialogs.openRename(PhoneMapManagedContent.OfflineMap(map)) },
        onDeleteOfflineMap = { map -> inputs.dialogs.openDelete(PhoneMapManagedContent.OfflineMap(map)) },
        onDownloadMapData = inputs::startMapDownload,
        onDownloadElevationForBundleArea = { areaId ->
            slots.bundleAreaId.value = areaId
            slots.showBundleDownload.value = true
        },
        onImportMap = { pickers.map.launch(arrayOf("application/octet-stream")) },
        onImportElevation = {
            pickers.elevationFiles.launch(arrayOf("application/octet-stream", "application/gzip", "application/zip"))
        },
        onOfflineDataChanged = { scope.launch { folders.elevation.refreshData() } },
        onSelectElevationFolder = { pickers.elevationFolder.launch(null) },
        onRescanElevationFolder = { scope.launch { folders.elevation.rescan() } },
        onClearElevationFolder = folders.elevation::clear,
        onSelectRoutingFolder = { pickers.routingFolder.launch(null) },
        onRescanRoutingFolder = { scope.launch { folders.routing.rescan() } },
        onClearRoutingFolder = folders.routing::clear,
        onSelectFolder = { pickers.mapFolder.launch(null) },
        onRescanFolder = { scope.launch { folders.offline.rescan() } },
        onClearFolder = folders.offline::clear,
        onOpenTheme = { slots.showThemeSelector.value = true },
        onOpenSettingsSection = { section ->
            slots.ui.value =
                slots.ui.value.copy(
                    toolPanel =
                        slots.ui.value.toolPanel
                            .showFeatureSettingsSection(section),
                )
        },
        onSettingsChanged = inputs::changeMapSettings,
        onCompassSettingsChanged = { settings ->
            slots.compassSettings.value = inputs.preferences.compass.save(settings)
        },
        onCalibrateCompass = inputs.compass::recalibrate,
    )
}

private fun PhoneMapMapsPanelInputs.startMapDownload(
    map: PhoneOfflineMap,
    elevation: Boolean,
    routing: Boolean,
): Boolean {
    val started = bundles.startForMap(map, elevation, routing, slots.mapSettings.value.demSource)
    if (started) slots.showBundleDownload.value = true
    return started
}

/** A new elevation source makes the terrain data stale, so it is reloaded. */
private fun PhoneMapMapsPanelInputs.changeMapSettings(settings: PhoneMapSettings) {
    val previousDemSource = slots.mapSettings.value.demSource
    slots.mapSettings.value = preferences.map.save(settings)
    if (previousDemSource != slots.mapSettings.value.demSource) {
        slots.terrainVersion.value += 1L
        services.data.elevationRepository.invalidate()
        slots.hasElevationData.value = services.elevation.hasData()
    }
}
