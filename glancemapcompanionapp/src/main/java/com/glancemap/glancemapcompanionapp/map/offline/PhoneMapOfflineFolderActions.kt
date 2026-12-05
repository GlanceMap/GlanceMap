package com.glancemap.glancemapcompanionapp.map.offline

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
