package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.glancemap.glancemapcompanionapp.map.source.PHONE_POI_FOLDER_PREFERENCES
import com.glancemap.glancemapcompanionapp.map.source.PHONE_SOURCE_FOLDER_URI_KEY
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** What one scan of the POI folder did. */
internal data class PhonePoiFolderSyncResult(
    val importedCount: Int = 0,
    val failedCount: Int = 0,
    val permissionLost: Boolean = false,
)

/** `.poi` and `.geojson` files in the POI folder; GPX waypoints come from the GPX folder instead. */
internal fun isPhonePoiFolderFileName(name: String?): Boolean {
    val lower = name?.lowercase(Locale.ROOT) ?: return false
    return lower.endsWith(".poi") || lower.endsWith(".geojson")
}

/**
 * Remembers one optional SAF tree as a POI import source, like the map folder: each scan adds new or changed
 * files to the phone's POI files through [importPhonePoiFile], and the map keeps reading only those private
 * copies. A file removed from the folder stays in the phone's POI files until deleted there.
 */
internal class PhonePoiFolderSource(
    private val context: Context,
) {
    fun hasSelectedFolder(): Boolean = selectedFolderUri() != null

    /** Keeps read access to [uri] and makes it the POI folder; false when the permission cannot be kept. */
    fun selectFolder(uri: Uri): Boolean =
        runCatching {
            val previousUri = selectedFolderUri()
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            preferences().edit().putString(PHONE_SOURCE_FOLDER_URI_KEY, uri.toString()).apply()
            if (previousUri != null && previousUri != uri) releasePermission(previousUri)
        }.isSuccess

    fun clearSelectedFolder() {
        selectedFolderUri()?.let(::releasePermission)
        preferences().edit().clear().apply()
    }

    /** Imports the folder's new and changed POI files; files seen before with the same size and date are skipped. */
    suspend fun syncSelectedFolder(): PhonePoiFolderSyncResult =
        withContext(Dispatchers.IO) {
            val treeUri = selectedFolderUri() ?: return@withContext PhonePoiFolderSyncResult()
            val documents =
                runCatching { DocumentFile.fromTreeUri(context, treeUri)?.takeIf { it.canRead() }?.listFiles() }
                    .getOrNull()
            if (documents == null) {
                preferences().edit().remove(PHONE_SOURCE_FOLDER_URI_KEY).apply()
                return@withContext PhonePoiFolderSyncResult(permissionLost = true)
            }
            var imported = 0
            var failed = 0
            documents
                .filter { document -> document.isFile && isPhonePoiFolderFileName(document.name) }
                .forEach { document ->
                    when (importIfChanged(document)) {
                        true -> imported++
                        false -> failed++
                        null -> Unit
                    }
                }
            PhonePoiFolderSyncResult(importedCount = imported, failedCount = failed)
        }

    /** True when imported, false when the import failed, null when the file is unchanged since its last import. */
    @Suppress("TooGenericExceptionCaught") // importPhonePoiFile logs the cause; one bad file must not stop the scan.
    private suspend fun importIfChanged(document: DocumentFile): Boolean? {
        val name = document.name.orEmpty()
        val signature = "${document.length()}:${document.lastModified()}"
        val signatureKey = KEY_SIGNATURE_PREFIX + name
        val target = File(PhoneOfflineStorage(context).poiDirectory(), phonePoiImportFileName(name))
        val unchanged = preferences().getString(signatureKey, null) == signature && target.exists()
        return if (unchanged) {
            null
        } else {
            try {
                importPhonePoiFile(context, document.uri)
                preferences().edit().putString(signatureKey, signature).apply()
                true
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                false
            }
        }
    }

    private fun releasePermission(uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun selectedFolderUri(): Uri? = preferences().getString(PHONE_SOURCE_FOLDER_URI_KEY, null)?.let(Uri::parse)

    private fun preferences() = context.getSharedPreferences(PHONE_POI_FOLDER_PREFERENCES, Context.MODE_PRIVATE)

    private companion object {
        const val KEY_SIGNATURE_PREFIX = "imported:"
    }
}
