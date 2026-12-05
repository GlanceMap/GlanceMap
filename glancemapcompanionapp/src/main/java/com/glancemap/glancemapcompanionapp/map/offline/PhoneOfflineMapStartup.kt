package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

/** Publish installed maps before the linked folder's potentially large content checks. */
internal suspend fun loadPhoneOfflineMapsOnStartup(
    discover: suspend () -> List<PhoneOfflineMap>,
    synchronizeFolder: suspend () -> PhoneOfflineMapFolderSyncResult,
    onDiscovered: (List<PhoneOfflineMap>) -> Unit,
    onSynchronized: (PhoneOfflineMapFolderSyncResult, List<PhoneOfflineMap>) -> Unit,
    onFinished: () -> Unit,
) {
    try {
        onDiscovered(discover())
        val result = synchronizeFolder()
        onSynchronized(result, discover())
    } finally {
        onFinished()
    }
}

internal fun shouldWaitForPhoneOfflineMapStartup(
    startupComplete: Boolean,
    source: PhoneMapSource,
    comparison: PhoneMapComparisonLayer?,
    installedMaps: List<PhoneOfflineMap>,
): Boolean {
    if (startupComplete) return false
    val selectedMaps =
        listOfNotNull(
            (source as? PhoneMapSource.Offline)?.map,
            (comparison as? PhoneMapComparisonLayer.Offline)?.map,
        )
    return selectedMaps.any { selected ->
        installedMaps.none { installed -> installed.selectionIdentity == selected.selectionIdentity }
    }
}

/**
 * Hides the map while a data storage move renames and deletes the offline files under it.
 * The online base reads nothing from that storage, so it stays visible (view-only).
 */
internal fun phoneMapHiddenDuringStorageMove(
    storageMoveActive: Boolean,
    source: PhoneMapSource,
): Boolean = storageMoveActive && source != PhoneMapSource.Online
