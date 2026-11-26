package com.glancemap.glancemapcompanionapp.map

import android.content.Context
import android.content.SharedPreferences
import android.provider.DocumentsContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.glancemap.glancemapcompanionapp.R

internal const val PHONE_MAP_FOLDER_PREFERENCES = "phone_offline_map_folder"
internal const val PHONE_GPX_FOLDER_PREFERENCES = "phone_gpx_folder"
internal const val PHONE_ELEVATION_FOLDER_PREFERENCES = "phone_elevation_folder"
internal const val PHONE_ROUTING_FOLDER_PREFERENCES = "phone_routing_folder"
internal const val PHONE_SOURCE_FOLDER_URI_KEY = "selected_folder_uri"

/** Folder sources whose selected tree URI is persisted by their store. */
internal enum class PhoneSourceFolder(
    val preferencesName: String,
) {
    MAPS(PHONE_MAP_FOLDER_PREFERENCES),
    GPX(PHONE_GPX_FOLDER_PREFERENCES),
    ELEVATION(PHONE_ELEVATION_FOLDER_PREFERENCES),
    ROUTING(PHONE_ROUTING_FOLDER_PREFERENCES),
}

private const val PRIMARY_VOLUME = "primary"
private const val HOME_VOLUME = "home"
private const val RAW_VOLUME = "raw"
private const val DOCUMENTS_DIRECTORY = "Documents"
private val removableVolumePattern = Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")

/**
 * Readable path for an external-storage tree document id such as `primary:Download/GPX`.
 *
 * Returns null for providers that are not plain device storage, so callers keep showing the
 * provider's folder name instead of an opaque id.
 */
internal fun phoneFolderDisplayPath(
    treeDocumentId: String,
    internalStorageLabel: String,
    sdCardLabel: String,
): String? {
    val volume = treeDocumentId.substringBefore(':', missingDelimiterValue = "")
    val relativePath = treeDocumentId.substringAfter(':', missingDelimiterValue = "").trim('/')
    val root =
        when {
            volume == RAW_VOLUME -> ""
            volume == PRIMARY_VOLUME -> internalStorageLabel
            volume == HOME_VOLUME -> "$internalStorageLabel/$DOCUMENTS_DIRECTORY"
            volume.matches(removableVolumePattern) -> sdCardLabel
            else -> null
        }
    return when {
        root == null -> null
        root.isEmpty() -> relativePath.takeIf(String::isNotBlank)?.let { "/$it" }
        relativePath.isBlank() -> root
        else -> "$root/$relativePath"
    }
}

/** Full path of the folder currently selected for [folder], updated when the selection changes. */
@Composable
internal fun rememberPhoneSourceFolderPath(folder: PhoneSourceFolder): String? {
    val context = LocalContext.current
    val preferences =
        remember(context, folder) {
            context.getSharedPreferences(folder.preferencesName, Context.MODE_PRIVATE)
        }
    var folderUri by remember(preferences) {
        mutableStateOf(preferences.getString(PHONE_SOURCE_FOLDER_URI_KEY, null))
    }
    // SharedPreferences holds listeners weakly, so keep a strong reference while composed.
    val listener =
        remember(preferences) {
            SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
                if (key == null || key == PHONE_SOURCE_FOLDER_URI_KEY) {
                    folderUri = changed.getString(PHONE_SOURCE_FOLDER_URI_KEY, null)
                }
            }
        }
    DisposableEffect(preferences, listener) {
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val internalStorageLabel = stringResource(R.string.phone_folder_internal_storage)
    val sdCardLabel = stringResource(R.string.phone_folder_sd_card)
    return remember(folderUri, internalStorageLabel, sdCardLabel) {
        folderUri
            ?.let { uri -> runCatching { DocumentsContract.getTreeDocumentId(uri.toUri()) }.getOrNull() }
            ?.let { documentId -> phoneFolderDisplayPath(documentId, internalStorageLabel, sdCardLabel) }
    }
}
