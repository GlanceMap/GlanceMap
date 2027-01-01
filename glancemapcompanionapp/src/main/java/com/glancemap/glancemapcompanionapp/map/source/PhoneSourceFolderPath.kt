package com.glancemap.glancemapcompanionapp.map.source

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.isPhoneGpxFolderFileName
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import com.glancemap.glancemapcompanionapp.map.offline.isPhoneOfflineMapDocumentCandidate
import com.glancemap.glancemapcompanionapp.map.poi.isPhonePoiFolderFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal const val PHONE_MAP_FOLDER_PREFERENCES = "phone_offline_map_folder"
internal const val PHONE_GPX_FOLDER_PREFERENCES = "phone_gpx_folder"
internal const val PHONE_ELEVATION_FOLDER_PREFERENCES = "phone_elevation_folder"
internal const val PHONE_ROUTING_FOLDER_PREFERENCES = "phone_routing_folder"
internal const val PHONE_POI_FOLDER_PREFERENCES = "phone_poi_folder"
internal const val PHONE_SOURCE_FOLDER_URI_KEY = "selected_folder_uri"

/** Folder sources whose selected tree URI is persisted by their store. */
internal enum class PhoneSourceFolder(
    val preferencesName: String,
) {
    MAPS(PHONE_MAP_FOLDER_PREFERENCES),
    GPX(PHONE_GPX_FOLDER_PREFERENCES),
    ELEVATION(PHONE_ELEVATION_FOLDER_PREFERENCES),
    ROUTING(PHONE_ROUTING_FOLDER_PREFERENCES),
    POI(PHONE_POI_FOLDER_PREFERENCES),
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

/** Selected tree URI for [folder], updated when the selection changes. */
@Composable
private fun rememberPhoneSourceFolderUri(folder: PhoneSourceFolder): String? {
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
    return folderUri
}

/** Full path of the folder currently selected for [folder], updated when the selection changes. */
@Composable
internal fun rememberPhoneSourceFolderPath(folder: PhoneSourceFolder): String? {
    val folderUri = rememberPhoneSourceFolderUri(folder)
    val internalStorageLabel = stringResource(R.string.phone_folder_internal_storage)
    val sdCardLabel = stringResource(R.string.phone_folder_sd_card)
    return remember(folderUri, internalStorageLabel, sdCardLabel) {
        folderUri
            ?.let { uri -> runCatching { DocumentsContract.getTreeDocumentId(uri.toUri()) }.getOrNull() }
            ?.let { documentId -> phoneFolderDisplayPath(documentId, internalStorageLabel, sdCardLabel) }
    }
}

/**
 * Number of files in the selected folder that [folder]'s source picks up (direct children only,
 * like its scan). Null while counting or when the folder cannot be read. [refreshKey] recounts
 * after a rescan.
 */
@Composable
internal fun rememberPhoneSourceFolderFileCount(
    folder: PhoneSourceFolder,
    refreshKey: Any?,
): Int? {
    val context = LocalContext.current
    val folderUri = rememberPhoneSourceFolderUri(folder)
    val count by produceState<Int?>(initialValue = null, folderUri, refreshKey) {
        value =
            folderUri?.let { uri ->
                withContext(Dispatchers.IO) { countPhoneSourceFolderFiles(context, uri.toUri(), folder) }
            }
    }
    return count
}

private fun countPhoneSourceFolderFiles(
    context: Context,
    treeUri: Uri,
    folder: PhoneSourceFolder,
): Int? =
    runCatching {
        val childrenUri =
            DocumentsContract.buildChildDocumentsUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri),
            )
        val projection =
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            var count = 0
            while (cursor.moveToNext()) {
                val isFile = cursor.getString(1) != DocumentsContract.Document.MIME_TYPE_DIR
                if (folder.picksUp(cursor.getString(0), isFile)) count++
            }
            count
        }
    }.getOrNull()

private fun PhoneSourceFolder.picksUp(
    name: String?,
    isFile: Boolean,
): Boolean =
    when (this) {
        PhoneSourceFolder.MAPS -> isPhoneOfflineMapDocumentCandidate(name, isFile)
        PhoneSourceFolder.GPX -> name != null && isFile && isPhoneGpxFolderFileName(name)
        PhoneSourceFolder.POI -> isFile && isPhonePoiFolderFileName(name)
        // Elevation and routing folders report their own counts after each sync.
        PhoneSourceFolder.ELEVATION, PhoneSourceFolder.ROUTING -> false
    }
