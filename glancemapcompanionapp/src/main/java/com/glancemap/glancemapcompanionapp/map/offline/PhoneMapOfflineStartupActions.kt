package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSourcePreference
import com.glancemap.glancemapcompanionapp.map.settings.resolvePhoneMapOfflineStartupSelection
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import java.io.IOException

internal data class PhoneMapOfflineStartupActions(
    val currentPreference: () -> PhoneMapSourcePreference,
    val currentState: () -> PhoneMapUiState,
    val setState: (PhoneMapUiState) -> Unit,
    val discover: suspend () -> List<PhoneOfflineMap>,
    val synchronizeFolder: suspend () -> PhoneOfflineMapFolderSyncResult,
    val currentMaps: () -> List<PhoneOfflineMap>,
    val setMaps: (List<PhoneOfflineMap>) -> Unit,
    val setDiscoveryFinished: (Boolean) -> Unit,
    val setLoaded: (Boolean) -> Unit,
    val hasSelectedFolder: () -> Boolean,
    val setHasSelectedFolder: (Boolean) -> Unit,
    val setError: (PhoneOfflineMapError?) -> Unit,
    val setMissing: (Boolean) -> Unit,
    val switchToOffline: (PhoneOfflineMap) -> Unit,
    val activateOnline: () -> Unit,
)

internal suspend fun runPhoneMapOfflineStartup(actions: PhoneMapOfflineStartupActions) {
    val session = PhoneMapOfflineStartupSession(actions)
    try {
        loadPhoneOfflineMapsOnStartup(
            discover = actions.discover,
            synchronizeFolder = actions.synchronizeFolder,
            onDiscovered = session::onDiscovered,
            onSynchronized = session::onSynchronized,
            onFinished = session::onFinished,
        )
    } catch (error: IOException) {
        PhoneDebugCapture.log(
            "PhoneOfflineMapImport",
            "event=offline_map_startup_failed exception=${error.javaClass.simpleName}",
        )
        actions.setError(PhoneOfflineMapError.FILE_NOT_READABLE)
    } catch (error: SecurityException) {
        PhoneDebugCapture.log(
            "PhoneOfflineMapImport",
            "event=offline_map_startup_failed exception=${error.javaClass.simpleName}",
        )
        actions.setError(PhoneOfflineMapError.FOLDER_PERMISSION_LOST)
    }
}

private class PhoneMapOfflineStartupSession(
    private val actions: PhoneMapOfflineStartupActions,
) {
    private val startupPreference = actions.currentPreference()
    private val startupSource = actions.currentState().source
    private var startupSelectionRequested = false

    private fun startupSelectionIsCurrent(): Boolean {
        val samePreference = actions.currentPreference() == startupPreference
        return samePreference && actions.currentState().source == startupSource
    }

    fun onDiscovered(installedMaps: List<PhoneOfflineMap>) {
        actions.setMaps(installedMaps)
        actions.setDiscoveryFinished(true)
        if (startupSelectionIsCurrent()) {
            val selection = resolvePhoneMapOfflineStartupSelection(startupPreference, startupSource, installedMaps)
            val comparison = actions.currentState().comparison.layer as? PhoneMapComparisonLayer.Offline
            val comparisonAvailable =
                comparison == null ||
                    installedMaps.any { it.selectionIdentity == comparison.map.selectionIdentity }
            if (selection.map != null && comparisonAvailable) {
                startupSelectionRequested = true
                actions.switchToOffline(selection.map)
            }
        }
    }

    fun onSynchronized(
        syncResult: PhoneOfflineMapFolderSyncResult,
        discoveredMaps: List<PhoneOfflineMap>,
    ) {
        actions.setMaps(discoveredMaps)
        actions.setHasSelectedFolder(actions.hasSelectedFolder())
        actions.setError(syncResult.error)
        if (!startupSelectionRequested && startupSelectionIsCurrent()) {
            val selection = resolvePhoneMapOfflineStartupSelection(startupPreference, startupSource, discoveredMaps)
            if (selection.map != null) actions.switchToOffline(selection.map)
            if (selection.missingMap) {
                actions.activateOnline()
                actions.setMissing(true)
                actions.setError(PhoneOfflineMapError.MISSING)
            }
        }
        actions.setState(actions.currentState().refreshOfflineMapSelections(actions.currentMaps()))
    }

    fun onFinished() {
        actions.setDiscoveryFinished(true)
        actions.setLoaded(true)
    }
}
