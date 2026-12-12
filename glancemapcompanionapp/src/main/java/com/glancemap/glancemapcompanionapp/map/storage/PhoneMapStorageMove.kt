package com.glancemap.glancemapcompanionapp.map.storage

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalResources
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapLiveMetricsPosition
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleViewModel
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFileServices
import com.glancemap.glancemapcompanionapp.map.source.PhoneMapFolderState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val PHONE_STORAGE_OPERATION_STOP_TIMEOUT_MS = 5_000L
private const val PHONE_STORAGE_OPERATION_POLL_DELAY_MS = 50L
private const val PHONE_STORAGE_RENDER_STOP_DELAY_MS = 100L

internal fun PhoneOfflineStorageMigrationPhase.isPhoneStorageMigrationActive(): Boolean =
    this in
        setOf(
            PhoneOfflineStorageMigrationPhase.COPYING,
            PhoneOfflineStorageMigrationPhase.VERIFYING,
            PhoneOfflineStorageMigrationPhase.SWITCHING,
            PhoneOfflineStorageMigrationPhase.CLEANUP,
        )

private fun storageChangeIsNoOp(
    target: PhoneOfflineStorageLocation,
    current: PhoneOfflineStorageLocation,
    storage: PhoneOfflineStorage,
    pending: PhoneOfflineStorageMigrationJournal?,
): Boolean = target == current && !storage.needsCanonicalMigration() && (pending == null || pending.target != target)

/** The map's own state a storage move changes. */
internal data class PhoneMapStorageMoveSlots(
    val ui: MutableState<PhoneMapUiState>,
    val runtime: MutableState<MapRuntime>,
    val livePosition: MutableState<PhoneMapLiveMetricsPosition?>,
    val offlineMaps: MutableState<List<PhoneOfflineMap>>,
    val hasElevationData: MutableState<Boolean>,
    val terrainVersion: MutableState<Long>,
)

/** The downloads and transfers a storage move stops first, since they write the data being moved. */
internal data class PhoneMapStorageOperations(
    val context: Context,
    val bundles: PhoneOfflineBundleViewModel,
    val transfers: FileTransferViewModel,
) {
    fun cancel() {
        bundles.cancel()
        transfers.cancelTransfer()
        transfers.cancelPoiImport(context)
        transfers.cancelRoutingDownload(context)
    }

    fun active(): Boolean =
        listOf(
            bundles.uiState.value.download is PhoneOfflineBundleDownloadState.Downloading,
            transfers.uiState.value.isTransferring,
            transfers.isImportingRefuges.value,
            transfers.isDownloadingRouting.value,
        ).any { it }
}

/** Everything a storage move reads and refreshes outside its own state. */
internal data class PhoneMapStorageMoveDependencies(
    val services: PhoneMapFileServices,
    val folders: PhoneMapFolderState,
    val slots: PhoneMapStorageMoveSlots,
    val operations: PhoneMapStorageOperations,
    val onDataChanged: () -> Unit,
    val switchToOffline: (PhoneOfflineMap) -> Unit,
)

/**
 * Moving the offline data between phone and external storage: the progress the Settings page shows,
 * and the job that runs the move. See docs/architecture/phone-data-storage-move.md.
 */
@Stable
internal class PhoneMapStorageMoveState(
    private val migration: PhoneOfflineStorageMigration,
    private val textResources: Resources,
    initial: PhoneOfflineStorageMigrationState,
) {
    var state by mutableStateOf(initial)
        private set
    private var job by mutableStateOf<Job?>(null)

    val isActive: Boolean
        get() = state.phase.isPhoneStorageMigrationActive()

    fun cancel() {
        if (state.canCancel) {
            state =
                state.copy(
                    canCancel = false,
                    message = textResources.getString(R.string.map_tools_settings_storage_cancelling),
                )
            job?.cancel()
        }
    }

    fun start(
        target: PhoneOfflineStorageLocation,
        scope: CoroutineScope,
        dependencies: PhoneMapStorageMoveDependencies,
    ) {
        val storage = dependencies.services.data.offlineStorage
        val current = storage.location()
        val pending = migration.pending()
        val migrationInProgress = job?.isCompleted == false
        if (migrationInProgress || storageChangeIsNoOp(target, current, storage, pending)) return
        val selectedOfflineMapName =
            (dependencies.slots.ui.value.source as? PhoneMapSource.Offline)
                ?.map
                ?.displayName
        job =
            scope.launch {
                try {
                    state = startingState(current, target, pending)
                    if (stopOperations(dependencies, selectedOfflineMapName != null)) {
                        delay(PHONE_STORAGE_RENDER_STOP_DELAY_MS)
                        val result =
                            migration.move(
                                target,
                                onCheckProgress = ::publishCheckProgress,
                                onProgress = ::publishProgress,
                            )
                        finish(result, current, target, dependencies, selectedOfflineMapName)
                    } else {
                        state =
                            PhoneOfflineStorageMigrationState(
                                phase = PhoneOfflineStorageMigrationPhase.FAILED,
                                source = current,
                                target = target,
                                message =
                                    textResources.getString(
                                        R.string.storage_migration_active_data_operations_did_not_stop_in,
                                    ),
                            )
                    }
                } catch (cancelled: CancellationException) {
                    if (!scope.isActive) throw cancelled
                    state =
                        state.copy(
                            phase = PhoneOfflineStorageMigrationPhase.CANCELLED,
                            canCancel = false,
                            // A cancel while checking existing data must not keep the "Checking…" headline.
                            checking = false,
                            message = textResources.getString(R.string.storage_migration_cancelled_resume),
                        )
                    dependencies.reselect(selectedOfflineMapName)
                } finally {
                    job = null
                }
            }
    }

    private fun startingState(
        current: PhoneOfflineStorageLocation,
        target: PhoneOfflineStorageLocation,
        pending: PhoneOfflineStorageMigrationJournal?,
    ) = PhoneOfflineStorageMigrationState(
        phase = PhoneOfflineStorageMigrationPhase.COPYING,
        source = current,
        target = target,
        canCancel =
            pending == null ||
                pending.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                pending.phase == PhoneOfflineStorageMigrationPhase.VERIFYING,
        checking = true,
    )

    /** Leaves the offline map and stops data operations; false when they did not stop in time. */
    private suspend fun stopOperations(
        dependencies: PhoneMapStorageMoveDependencies,
        offlineMapSelected: Boolean,
    ): Boolean {
        val slots = dependencies.slots
        slots.livePosition.value = null
        dependencies.operations.cancel()
        if (offlineMapSelected) {
            slots.ui.value = slots.ui.value.changeBaseSource(PhoneMapSource.Online)
            slots.runtime.value = slots.runtime.value.invalidate()
        }
        return withTimeoutOrNull(PHONE_STORAGE_OPERATION_STOP_TIMEOUT_MS) {
            while (dependencies.operations.active()) {
                delay(PHONE_STORAGE_OPERATION_POLL_DELAY_MS)
            }
        } != null
    }

    private suspend fun publishCheckProgress(progress: PhoneOfflineStorageCheckProgress) {
        withContext(Dispatchers.Main.immediate) {
            state =
                state.copy(
                    checking = true,
                    copiedFiles = progress.checkedFiles,
                    totalFiles = progress.totalFiles,
                    copiedBytes = progress.checkedBytes,
                    totalBytes = progress.totalBytes,
                )
        }
    }

    private suspend fun publishProgress(progress: PhoneOfflineStorageMigrationProgress) {
        withContext(Dispatchers.Main.immediate) {
            state =
                PhoneOfflineStorageMigrationState(
                    phase = progress.phase,
                    source = progress.source,
                    target = progress.target,
                    copiedFiles = progress.copiedFiles,
                    totalFiles = progress.totalFiles,
                    requiredSpaceBytes = progress.requiredSpaceBytes,
                    availableSpaceBytes = progress.availableSpaceBytes,
                    copiedBytes = progress.copiedBytes,
                    totalBytes = progress.totalBytes,
                    canCancel =
                        progress.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                            progress.phase == PhoneOfflineStorageMigrationPhase.VERIFYING,
                )
        }
    }

    private suspend fun finish(
        result: PhoneOfflineStorageMigrationResult,
        current: PhoneOfflineStorageLocation,
        target: PhoneOfflineStorageLocation,
        dependencies: PhoneMapStorageMoveDependencies,
        selectedOfflineMapName: String?,
    ) {
        when (result) {
            is PhoneOfflineStorageMigrationResult.Success -> {
                state =
                    PhoneOfflineStorageMigrationState(
                        phase = PhoneOfflineStorageMigrationPhase.COMPLETE,
                        source = result.source,
                        target = result.target,
                        copiedFiles = result.copiedFiles,
                        totalFiles = result.movedFiles,
                        reusedFiles = result.reusedFiles,
                        replacedFiles = result.replacedFiles,
                    )
                dependencies.refreshAfterMove()
                dependencies.reselect(selectedOfflineMapName)
            }

            is PhoneOfflineStorageMigrationResult.Failure -> {
                state =
                    PhoneOfflineStorageMigrationState(
                        phase = PhoneOfflineStorageMigrationPhase.FAILED,
                        source = current,
                        target = target,
                        message = result.message,
                    )
            }
        }
    }
}

/** Reloads everything that lives in the moved folder, in the order the screen did before the split. */
private suspend fun PhoneMapStorageMoveDependencies.refreshAfterMove() {
    operations.bundles.refreshInstalledBundles()
    folders.elevationSync.value = withContext(Dispatchers.IO) { services.elevationFolder.syncSelectedFolder() }
    folders.elevationSelected.value = services.elevationFolder.hasSelectedFolder()
    folders.routingSync.value = withContext(Dispatchers.IO) { services.routingFolder.syncSelectedFolder() }
    folders.routingSelected.value = services.routingFolder.hasSelectedFolder()
    slots.offlineMaps.value = withContext(Dispatchers.IO) { services.offlineMaps.discover() }
    slots.hasElevationData.value = withContext(Dispatchers.IO) { services.elevation.hasData() }
    slots.terrainVersion.value += 1L
    services.data.elevationRepository.invalidate()
    onDataChanged()
}

/** Selects again the offline map that was open when the move started, found by name. */
private fun PhoneMapStorageMoveDependencies.reselect(selectedOfflineMapName: String?) {
    selectedOfflineMapName
        ?.let { name -> slots.offlineMaps.value.firstOrNull { map -> map.displayName == name } }
        ?.let(switchToOffline)
}

@Composable
internal fun rememberPhoneMapStorageMoveState(context: Context): PhoneMapStorageMoveState {
    val textResources = LocalResources.current
    return remember(context) {
        val migration = PhoneOfflineStorageMigration(context.applicationContext)
        PhoneMapStorageMoveState(migration, textResources, migration.restoredState(textResources))
    }
}

/** A move cut off while copying or verifying restarts as cancelled; a later phase resumes where it was. */
private fun PhoneOfflineStorageMigration.restoredState(textResources: Resources): PhoneOfflineStorageMigrationState =
    pending()?.let { journal ->
        PhoneOfflineStorageMigrationState(
            phase =
                if (journal.phase == PhoneOfflineStorageMigrationPhase.COPYING ||
                    journal.phase == PhoneOfflineStorageMigrationPhase.VERIFYING
                ) {
                    PhoneOfflineStorageMigrationPhase.CANCELLED
                } else {
                    journal.phase
                },
            source = journal.source,
            target = journal.target,
            message = textResources.getString(R.string.storage_migration_a_previous_data_move_can_be_resumed),
        )
    } ?: PhoneOfflineStorageMigrationState()
