package com.glancemap.glancemapcompanionapp.map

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
