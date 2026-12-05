package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderError
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderSyncResult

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
