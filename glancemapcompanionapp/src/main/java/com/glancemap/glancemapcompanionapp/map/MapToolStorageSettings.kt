package com.glancemap.glancemapcompanionapp.map

import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

@Composable
internal fun mapToolsElevationFolderSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    enabled: Boolean = true,
) {
    Text(stringResource(R.string.map_elevation_folder_heading))
    Text(stringResource(R.string.map_elevation_folder_managed_summary))
    if (state.hasSelectedElevationFolder) {
        Text(
            rememberPhoneSourceFolderPath(PhoneSourceFolder.ELEVATION)
                ?: state.elevationFolderSync.folderName
                ?: stringResource(R.string.map_elevation_folder_selected),
        )
        Text(
            stringResource(
                R.string.map_elevation_folder_status,
                state.elevationFolderSync.validCount,
                state.elevationFolderSync.importedCount,
                state.elevationFolderSync.reusedCount,
                state.elevationFolderSync.invalidCount,
            ),
        )
        state.elevationFolderSync.error?.let { error ->
            Text(
                stringResource(
                    when (error) {
                        PhoneElevationFolderError.PERMISSION_LOST ->
                            R.string.map_elevation_folder_permission_lost
                        PhoneElevationFolderError.SCAN_FAILED -> R.string.map_elevation_folder_scan_failed
                        PhoneElevationFolderError.COPY_FAILED -> R.string.map_elevation_folder_copy_failed
                    },
                ),
            )
        }
        mapToolsFolderAction(R.string.map_elevation_folder_rescan, enabled, actions.onRescanElevationFolder)
        mapToolsFolderAction(R.string.map_elevation_folder_change, enabled, actions.onSelectElevationFolder)
        mapToolsFolderAction(R.string.map_elevation_folder_clear, enabled, actions.onClearElevationFolder)
    } else {
        Text(stringResource(R.string.map_elevation_folder_none))
        mapToolsFolderAction(R.string.map_elevation_folder_select, enabled, actions.onSelectElevationFolder)
    }
}

@Composable
internal fun mapToolsRoutingFolderSettings(
    state: MapToolsMapsState,
    actions: MapToolsMapsActions,
    enabled: Boolean = true,
) {
    Text(stringResource(R.string.map_routing_folder_heading))
    Text(stringResource(R.string.map_routing_folder_managed_summary))
    if (state.hasSelectedRoutingFolder) {
        Text(
            rememberPhoneSourceFolderPath(PhoneSourceFolder.ROUTING)
                ?: state.routingFolderSync.folderName
                ?: stringResource(R.string.map_routing_folder_selected),
        )
        Text(
            stringResource(
                R.string.map_routing_folder_status,
                state.routingFolderSync.validCount,
                state.routingFolderSync.importedCount,
                state.routingFolderSync.reusedCount,
                state.routingFolderSync.invalidCount,
            ),
        )
        state.routingFolderSync.error?.let { error ->
            Text(
                stringResource(
                    when (error) {
                        PhoneRoutingFolderError.PERMISSION_LOST ->
                            R.string.map_routing_folder_permission_lost
                        PhoneRoutingFolderError.SCAN_FAILED -> R.string.map_routing_folder_scan_failed
                        PhoneRoutingFolderError.COPY_FAILED -> R.string.map_routing_folder_copy_failed
                    },
                ),
            )
        }
        mapToolsFolderAction(R.string.map_routing_folder_rescan, enabled, actions.onRescanRoutingFolder)
        mapToolsFolderAction(R.string.map_routing_folder_change, enabled, actions.onSelectRoutingFolder)
        mapToolsFolderAction(R.string.map_routing_folder_clear, enabled, actions.onClearRoutingFolder)
    } else {
        Text(stringResource(R.string.map_routing_folder_none))
        mapToolsFolderAction(R.string.map_routing_folder_select, enabled, actions.onSelectRoutingFolder)
    }
}

@Composable
private fun mapToolsFolderAction(
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label))
    }
}

@Composable
internal fun mapToolsStorageSetting(
    state: MapToolsGeneralState,
    onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    onStorageMigrationCancelled: () -> Unit,
) {
    val migration = state.storageMigration
    mapToolsMapSettingPicker(
        label = stringResource(R.string.map_tools_settings_storage_selector),
        selectedLabel = stringResource(state.storageLocation.labelResource()),
        options =
            PhoneOfflineStorageLocation.entries.mapNotNull { location ->
                if (location == PhoneOfflineStorageLocation.EXTERNAL && !state.externalStorageAvailable) {
                    null
                } else {
                    location to stringResource(location.labelResource())
                }
            },
        onSelect = onStorageChangeRequested,
    )
    if (!state.externalStorageAvailable) {
        Text(stringResource(R.string.map_tools_settings_storage_external_unavailable))
    }
    if (state.storageNeedsCanonicalMigration) {
        Text(stringResource(R.string.map_tools_settings_storage_legacy))
        OutlinedButton(
            onClick = { onStorageChangeRequested(state.storageLocation) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.map_tools_settings_storage_move_to_glancemap))
        }
    }
    mapToolsStorageMigrationStatus(migration)
    if (migration.canCancel) {
        OutlinedButton(onClick = onStorageMigrationCancelled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_tools_settings_storage_cancel))
        }
    }
}

@Composable
private fun mapToolsStorageMigrationStatus(migration: PhoneOfflineStorageMigrationState) {
    if (migration.phase == PhoneOfflineStorageMigrationPhase.IDLE) return
    val context = LocalContext.current
    mapToolsStorageMigrationHeadline(migration)
    if (migration.totalFiles > 0 && migration.phase.showsProgress()) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_progress,
                migration.copiedFiles,
                migration.totalFiles,
                migration.percent ?: 0,
            ),
        )
    }
    if (migration.totalBytes > 0L && migration.phase.showsProgress()) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_bytes_progress,
                Formatter.formatFileSize(context, migration.copiedBytes),
                Formatter.formatFileSize(context, migration.totalBytes),
            ),
        )
    }
    if (migration.phase == PhoneOfflineStorageMigrationPhase.COPYING &&
        migration.requiredSpaceBytes > 0L &&
        migration.availableSpaceBytes > 0L
    ) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_space_progress,
                Formatter.formatFileSize(context, migration.requiredSpaceBytes),
                Formatter.formatFileSize(context, migration.availableSpaceBytes),
            ),
        )
    }
    migration.message?.takeIf(String::isNotBlank)?.let { message -> Text(message) }
    if (migration.phase == PhoneOfflineStorageMigrationPhase.COMPLETE) {
        Text(
            stringResource(
                R.string.map_tools_settings_storage_summary,
                migration.reusedFiles,
                migration.copiedFiles,
                migration.replacedFiles,
            ),
        )
    }
}

/** Comparing existing files can take a while, so it is not labelled as moving or copying. */
@Composable
private fun mapToolsStorageMigrationHeadline(migration: PhoneOfflineStorageMigrationState) {
    if (migration.checking) {
        Text(stringResource(R.string.map_tools_settings_storage_checking))
        Text(stringResource(R.string.map_tools_settings_storage_checking_detail))
        return
    }
    Text(stringResource(migration.phase.statusResource()))
    if (migration.phase == PhoneOfflineStorageMigrationPhase.COPYING) {
        Text(stringResource(R.string.map_tools_settings_storage_merging))
    }
}

private fun PhoneOfflineStorageMigrationPhase.statusResource(): Int =
    when (this) {
        PhoneOfflineStorageMigrationPhase.COPYING -> R.string.map_tools_settings_storage_moving
        PhoneOfflineStorageMigrationPhase.VERIFYING -> R.string.map_tools_settings_storage_verifying
        PhoneOfflineStorageMigrationPhase.SWITCHING -> R.string.map_tools_settings_storage_switching
        PhoneOfflineStorageMigrationPhase.CLEANUP -> R.string.map_tools_settings_storage_cleanup
        PhoneOfflineStorageMigrationPhase.COMPLETE -> R.string.map_tools_settings_storage_complete
        PhoneOfflineStorageMigrationPhase.FAILED -> R.string.map_tools_settings_storage_failed
        PhoneOfflineStorageMigrationPhase.CANCELLED -> R.string.map_tools_settings_storage_cancelled
        PhoneOfflineStorageMigrationPhase.IDLE -> R.string.map_tools_settings_storage_ready
    }

private fun PhoneOfflineStorageMigrationPhase.showsProgress(): Boolean =
    this !in
        setOf(
            PhoneOfflineStorageMigrationPhase.COMPLETE,
            PhoneOfflineStorageMigrationPhase.FAILED,
            PhoneOfflineStorageMigrationPhase.CANCELLED,
        )
