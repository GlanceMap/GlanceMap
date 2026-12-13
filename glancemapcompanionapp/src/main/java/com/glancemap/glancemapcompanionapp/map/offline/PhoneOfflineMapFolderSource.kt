package com.glancemap.glancemapcompanionapp.map.offline

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.glancemap.glancemapcompanionapp.map.source.PHONE_MAP_FOLDER_PREFERENCES
import com.glancemap.glancemapcompanionapp.map.source.PHONE_SOURCE_FOLDER_URI_KEY

/**
 * Remembers one optional SAF tree as an import source. Mapsforge itself continues to read private
 * files from [PhoneOfflineMapStore], never arbitrary content URIs.
 */
internal class PhoneOfflineMapFolderSource(
    private val context: Context,
    private val mapStore: PhoneOfflineMapStore = PhoneOfflineMapStore(context),
) {
    fun hasSelectedFolder(): Boolean = selectedFolderUri() != null

    fun selectFolder(uri: Uri): PhoneOfflineMapError? =
        runCatching {
            val previousUri = selectedFolderUri()
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            preferences().edit().putString(KEY_FOLDER_URI, uri.toString()).apply()
            if (previousUri != null && previousUri != uri) {
                runCatching {
                    context.contentResolver.releasePersistableUriPermission(
                        previousUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
        }.fold(
            onSuccess = { null },
            onFailure = { PhoneOfflineMapError.FOLDER_PERMISSION_LOST },
        )

    fun clearSelectedFolder() {
        selectedFolderUri()?.let { uri ->
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        forgetSelectedFolder()
    }

    @Suppress("CyclomaticComplexMethod", "ReturnCount", "TooGenericExceptionCaught")
    fun syncSelectedFolder(): PhoneOfflineMapFolderSyncResult {
        val treeUri = selectedFolderUri() ?: return PhoneOfflineMapFolderSyncResult()
        val scan = PhoneOfflineMapImportDiagnostics.beginFolderScan()
        val folder = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        val canRead = canReadForScan(folder, scan)
        if (folder == null || !canRead) {
            forgetSelectedFolder()
            return scan.fail(PhoneOfflineMapError.FOLDER_PERMISSION_LOST)
        }
        val documents =
            try {
                folder.listFiles()
            } catch (_: SecurityException) {
                forgetSelectedFolder()
                return scan.fail(PhoneOfflineMapError.FOLDER_PERMISSION_LOST)
            } catch (_: Exception) {
                return scan.fail(PhoneOfflineMapError.FOLDER_SCAN_FAILED)
            }

        return try {
            var importedCount = 0
            var skippedCount = 0
            var firstError: PhoneOfflineMapError? = null
            val candidates =
                documents.filter { document ->
                    isPhoneOfflineMapDocumentCandidate(
                        name = document.name,
                        isFile = document.isFile,
                    )
                }
            scan.candidatesDiscovered(candidates.size)
            candidates.forEach { document ->
                val name = document.name ?: return@forEach
                scan.candidateStarted()
                val result =
                    mapStore
                        .synchronizeFolderMap(name) {
                            context.contentResolver.openInputStream(document.uri)
                        }.ignoreUnrelatedMapArchive(name)
                scan.candidateCompleted(result)
                importedCount += result.importedCount
                skippedCount += result.skippedCount
                firstError = firstError ?: result.error
            }
            scan.finish(
                PhoneOfflineMapFolderSyncResult(
                    importedCount = importedCount,
                    skippedCount = skippedCount,
                    error = firstError,
                ),
            )
        } catch (_: SecurityException) {
            forgetSelectedFolder()
            scan.fail(PhoneOfflineMapError.FOLDER_PERMISSION_LOST)
        } catch (_: Exception) {
            scan.fail(PhoneOfflineMapError.FOLDER_SCAN_FAILED)
        }
    }

    private fun canReadForScan(
        folder: DocumentFile?,
        scan: PhoneOfflineMapFolderScanTrace,
    ): Boolean =
        runCatching {
            folder?.canRead() == true
        }.getOrElse { error ->
            scan.fail(
                if (error is SecurityException) {
                    PhoneOfflineMapError.FOLDER_PERMISSION_LOST
                } else {
                    PhoneOfflineMapError.FOLDER_SCAN_FAILED
                },
            )
            throw error
        }

    private fun selectedFolderUri(): Uri? = preferences().getString(KEY_FOLDER_URI, null)?.let(Uri::parse)

    private fun forgetSelectedFolder() {
        preferences().edit().remove(KEY_FOLDER_URI).apply()
    }

    private fun preferences() = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFERENCES_NAME = PHONE_MAP_FOLDER_PREFERENCES
        const val KEY_FOLDER_URI = PHONE_SOURCE_FOLDER_URI_KEY
    }
}

/** ZIPs in a map folder may be unrelated archives; direct imports still report invalid bundles. */
internal fun PhoneOfflineMapFolderSyncResult.ignoreUnrelatedMapArchive(name: String): PhoneOfflineMapFolderSyncResult =
    if (name.endsWith(".zip", ignoreCase = true) && error == PhoneOfflineMapError.INVALID) {
        PhoneOfflineMapFolderSyncResult(skippedCount = 1)
    } else {
        this
    }
