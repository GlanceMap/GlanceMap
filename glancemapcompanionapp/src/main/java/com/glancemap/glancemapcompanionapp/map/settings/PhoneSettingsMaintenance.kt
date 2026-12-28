package com.glancemap.glancemapcompanionapp.map.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.health.HealthConnectAutoSend
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeBestStartPreferences
import com.glancemap.glancemapcompanionapp.layout.CompanionPortraitLockPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_SETTINGS_PREFERENCES_NAME
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_ROUTE_TOOLS_PREFERENCES_NAME
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.gpx.resetVisibility
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceDashboardChanges
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceFeedbackChanges
import com.glancemap.glancemapcompanionapp.map.layers.PhoneLayerPreferences
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadRuntime
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingDashboardChanges
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSessionStore
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.recording.PhoneRecordingSettingsState
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationPhase
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageMigrationState
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsSettingsSection
import com.glancemap.glancemapcompanionapp.map.tools.titleResource
import com.glancemap.trailcore.dem.isStagedMapterhornFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Settings-only stores; files, storage location, bundles, folders, map selection and language are kept. */
private val phoneResettableSettingsStores =
    listOf(
        "phone_general_settings",
        "phone_recording_settings",
        "phone_compass_settings",
        "phone_map_settings",
        PHONE_COUNTRY_MAPS_PREFERENCES_NAME,
        "phone_offline_theme",
        PHONE_GPX_SETTINGS_PREFERENCES_NAME,
        "phone_map_poi_settings",
        "phone_guidance_feedback",
        PHONE_ROUTE_TOOLS_PREFERENCES_NAME,
    )

/** Cache folders whose files may still be read by a transfer or another app through a share URI. */
private val phoneCacheDirectoriesInUse = setOf("incoming-transfer", "route-sharing", "trip-plan-exports")

/** Partial files younger than this may belong to a write still in progress (watch GPX export, import). */
private const val PHONE_PARTIAL_FILE_MIN_AGE_MILLIS = 2 * 60 * 1000L

internal data class PhoneFileUsage(
    val count: Int,
    val bytes: Long,
)

private enum class PhoneMaintenanceDialog { CACHE, PARTIAL, RESET }

private fun phoneCacheRoots(context: Context): List<File> {
    val roots = listOfNotNull(context.cacheDir, context.externalCacheDir)
    return roots.distinctBy { it.absolutePath }
}

private fun phoneCacheEntries(context: Context): List<File> =
    phoneCacheRoots(context).flatMap { root ->
        root.listFiles().orEmpty().filterNot { it.isDirectory && it.name in phoneCacheDirectoriesInUse }
    }

private fun File.usage(): PhoneFileUsage =
    walkTopDown().filter { it.isFile }.fold(PhoneFileUsage(0, 0L)) { total, file ->
        PhoneFileUsage(total.count + 1, total.bytes + file.length())
    }

internal fun phoneCacheUsage(context: Context): PhoneFileUsage =
    phoneCacheEntries(context).map { it.usage() }.fold(PhoneFileUsage(0, 0L)) { total, usage ->
        PhoneFileUsage(total.count + usage.count, total.bytes + usage.bytes)
    }

/** Deletes regenerable caches (tiles, previews, search index, unpacked relief) and returns the bytes freed. */
internal fun clearPhoneCaches(context: Context): Long =
    phoneCacheEntries(context).sumOf { entry ->
        val bytes = entry.usage().bytes
        if (entry.deleteRecursively()) bytes else 0L
    }

/** A partial download or import, or a Mapterhorn tile kept for an elevation file that was never finished. */
internal fun isPhonePartialFile(file: File): Boolean = file.name.endsWith(".part") || isStagedMapterhornFile(file)

internal fun phonePartialFiles(
    context: Context,
    nowMillis: Long = System.currentTimeMillis(),
): List<File> {
    val storage = PhoneOfflineStorage(context)
    return listOf(storage.activeRoot(), storage.bundleDownloadDirectory())
        .distinctBy { it.absolutePath }
        .flatMap { root -> root.walkTopDown().filter { it.isFile && isPhonePartialFile(it) }.toList() }
        .filter { nowMillis - it.lastModified() >= PHONE_PARTIAL_FILE_MIN_AGE_MILLIS }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun resetPhoneSettings(context: Context) {
    phoneResettableSettingsStores.forEach { name ->
        context
            .getSharedPreferences(name, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }
    // Before Android 11 clearing tells no listener, so the portrait lock is lifted by name to free the screen now.
    CompanionPortraitLockPreferences(context).setLocked(false)
    // Stores that also hold history (recent maps, seen hints) reset only their settings.
    PhoneHikeBestStartPreferences(context).reset()
    PhoneLayerPreferences(context).resetTileOrders()
    HealthConnectAutoSend.get(context).setEnabled(false)
    PhoneRecordingSettingsState.publish(PhoneRecordingSettingsPreferences(context).load())
    PhoneRecordingDashboardChanges.invalidate()
    PhoneGuidanceDashboardChanges.invalidate()
    PhoneGuidanceFeedbackChanges.invalidate()
    PhoneMapGpxSettingsPreferences(context).load()
}

/** General settings maintenance rows, mirroring the watch's advanced settings. */
@Composable
@Suppress("LongMethod", "CyclomaticComplexMethod") // Three confirmations share busy state and guards.
internal fun mapToolsSettingsMaintenance(storageMigration: PhoneOfflineStorageMigrationState) {
    val context = LocalContext.current
    val gpxViewModel: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
    val activity = context.findActivity() as ComponentActivity
    val poiViewModel: PhoneMapPoiViewModel =
        viewModel(viewModelStoreOwner = activity, factory = PhoneMapPoiViewModel.Factory)
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val recording by PhoneRecordingSessionStore.state.collectAsStateWithLifecycle()
    val bundleDownload by PhoneOfflineBundleDownloadRuntime.state.collectAsStateWithLifecycle()
    val downloadRunning = bundleDownload is PhoneOfflineBundleDownloadState.Downloading
    val storageMoving =
        storageMigration.phase in
            setOf(
                PhoneOfflineStorageMigrationPhase.COPYING,
                PhoneOfflineStorageMigrationPhase.VERIFYING,
                PhoneOfflineStorageMigrationPhase.SWITCHING,
                PhoneOfflineStorageMigrationPhase.CLEANUP,
            )
    var cacheUsage by remember { mutableStateOf<PhoneFileUsage?>(null) }
    var partialFiles by remember { mutableStateOf<List<File>?>(null) }
    var dialog by remember { mutableStateOf<PhoneMaintenanceDialog?>(null) }
    var busy by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey) {
        withContext(Dispatchers.IO) {
            cacheUsage = phoneCacheUsage(context)
            partialFiles = phonePartialFiles(context)
        }
    }

    fun toast(message: String) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()

    fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    val partialBytes = partialFiles?.sumOf { it.length() } ?: 0L
    val partialCount = partialFiles?.size ?: 0

    MapToolsSettingsSection(
        title = stringResource(R.string.map_tools_settings_clear_cache),
        summary =
            cacheUsage?.let { stringResource(R.string.map_tools_settings_clear_cache_summary, size(it.bytes)) }
                ?: stringResource(R.string.map_tools_settings_maintenance_measuring),
        onClick = { if (!busy) dialog = PhoneMaintenanceDialog.CACHE },
    )
    MapToolsSettingsSection(
        title = stringResource(R.string.map_tools_settings_clear_partial),
        summary =
            if (partialFiles == null) {
                stringResource(R.string.map_tools_settings_maintenance_measuring)
            } else {
                stringResource(R.string.map_tools_settings_clear_partial_summary, partialCount, size(partialBytes))
            },
        onClick = {
            when {
                busy -> Unit
                downloadRunning || storageMoving ->
                    toast(resources.getString(R.string.map_tools_settings_clear_partial_download_running))
                partialCount == 0 -> toast(resources.getString(R.string.map_tools_settings_clear_partial_none))
                else -> dialog = PhoneMaintenanceDialog.PARTIAL
            }
        },
    )
    MapToolsSettingsSection(
        title = stringResource(R.string.map_tools_settings_reset_defaults),
        summary = stringResource(R.string.map_tools_settings_reset_defaults_summary),
        onClick = {
            when {
                busy -> Unit
                recording.session.isActive ->
                    toast(resources.getString(R.string.map_tools_settings_reset_defaults_recording))
                else -> dialog = PhoneMaintenanceDialog.RESET
            }
        },
    )

    val current = dialog ?: return
    val (titleResource, message) =
        when (current) {
            PhoneMaintenanceDialog.CACHE ->
                R.string.map_tools_settings_clear_cache to
                    stringResource(R.string.map_tools_settings_clear_cache_message)
            PhoneMaintenanceDialog.PARTIAL ->
                R.string.map_tools_settings_clear_partial to
                    stringResource(R.string.map_tools_settings_clear_partial_message, partialCount, size(partialBytes))
            PhoneMaintenanceDialog.RESET ->
                R.string.map_tools_settings_reset_defaults to
                    stringResource(R.string.map_tools_settings_reset_defaults_message)
        }
    AlertDialog(
        onDismissRequest = { if (!busy) dialog = null },
        title = { Text(stringResource(titleResource)) },
        text = { Text(message) },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        when (current) {
                            PhoneMaintenanceDialog.CACHE -> {
                                val freed = withContext(Dispatchers.IO) { clearPhoneCaches(context) }
                                toast(resources.getString(R.string.map_tools_settings_clear_cache_done, size(freed)))
                            }
                            PhoneMaintenanceDialog.PARTIAL -> {
                                val deleted =
                                    withContext(Dispatchers.IO) {
                                        if (PhoneOfflineBundleDownloadRuntime.state.value is
                                                PhoneOfflineBundleDownloadState.Downloading
                                        ) {
                                            null
                                        } else {
                                            phonePartialFiles(context).count { it.delete() }
                                        }
                                    }
                                toast(
                                    if (deleted == null) {
                                        resources.getString(R.string.map_tools_settings_clear_partial_download_running)
                                    } else {
                                        resources.getString(R.string.map_tools_settings_clear_partial_done, deleted)
                                    },
                                )
                            }
                            PhoneMaintenanceDialog.RESET -> {
                                withContext(Dispatchers.IO) { resetPhoneSettings(context) }
                                gpxViewModel.resetVisibility()
                                poiViewModel.resetVisibility()
                                toast(resources.getString(R.string.map_tools_settings_reset_defaults_done))
                                // Map, compass and appearance state loads once per screen: rebuild from defaults.
                                context.findActivity()?.recreate()
                            }
                        }
                        busy = false
                        dialog = null
                        refreshKey++
                    }
                },
            ) {
                Text(
                    stringResource(
                        if (current == PhoneMaintenanceDialog.RESET) {
                            R.string.map_tools_settings_reset_now
                        } else {
                            R.string.common_action_clear
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = { dialog = null }) {
                Text(stringResource(R.string.common_action_cancel))
            }
        },
    )
}
