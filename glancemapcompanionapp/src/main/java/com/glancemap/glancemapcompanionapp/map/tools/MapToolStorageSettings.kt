package com.glancemap.glancemapcompanionapp.map.tools

import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.source.PhoneRoutingFolderError
import com.glancemap.glancemapcompanionapp.map.source.PhoneSourceFolder
import com.glancemap.glancemapcompanionapp.map.source.rememberPhoneSourceFolderPath
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationPhase
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationState
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationFolderError

@Composable
internal fun MapToolsElevationFolderSettings(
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
        MapToolsFolderAction(R.string.map_elevation_folder_rescan, enabled, actions.onRescanElevationFolder)
        MapToolsFolderAction(R.string.map_elevation_folder_change, enabled, actions.onSelectElevationFolder)
        MapToolsFolderAction(R.string.map_elevation_folder_clear, enabled, actions.onClearElevationFolder)
    } else {
        Text(stringResource(R.string.map_elevation_folder_none))
        MapToolsFolderAction(R.string.map_elevation_folder_select, enabled, actions.onSelectElevationFolder)
    }
}

@Composable
internal fun MapToolsRoutingFolderSettings(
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
        MapToolsFolderAction(R.string.map_routing_folder_rescan, enabled, actions.onRescanRoutingFolder)
        MapToolsFolderAction(R.string.map_routing_folder_change, enabled, actions.onSelectRoutingFolder)
        MapToolsFolderAction(R.string.map_routing_folder_clear, enabled, actions.onClearRoutingFolder)
    } else {
        Text(stringResource(R.string.map_routing_folder_none))
        MapToolsFolderAction(R.string.map_routing_folder_select, enabled, actions.onSelectRoutingFolder)
    }
}

@Composable
private fun MapToolsFolderAction(
    label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(label))
    }
}

@Composable
internal fun MapToolsStorageSetting(
    state: MapToolsGeneralState,
    onStorageChangeRequested: (PhoneOfflineStorageLocation) -> Unit,
    onStorageMigrationCancelled: () -> Unit,
) {
    val migration = state.storageMigration
    MapToolsMapSettingPicker(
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
    MapToolsStorageMigrationStatus(migration)
    if (migration.canCancel) {
        OutlinedButton(onClick = onStorageMigrationCancelled, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.map_tools_settings_storage_cancel))
        }
    }
}

@Composable
private fun MapToolsStorageMigrationStatus(migration: PhoneOfflineStorageMigrationState) {
    if (migration.phase == PhoneOfflineStorageMigrationPhase.IDLE) return
    val context = LocalContext.current
    MapToolsStorageMigrationHeadline(migration)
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
                if (migration.checking) {
                    R.string.map_tools_settings_storage_bytes_checked
                } else {
                    R.string.map_tools_settings_storage_bytes_progress
                },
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
private fun MapToolsStorageMigrationHeadline(migration: PhoneOfflineStorageMigrationState) {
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
