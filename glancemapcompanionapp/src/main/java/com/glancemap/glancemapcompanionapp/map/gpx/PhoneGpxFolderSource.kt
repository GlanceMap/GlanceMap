package com.glancemap.glancemapcompanionapp.map.gpx

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneFolderSourceDiagnostics
import com.glancemap.glancemapcompanionapp.map.diagnostics.diagnosticSummary
import com.glancemap.glancemapcompanionapp.map.diagnostics.elapsedMillisSince
import com.glancemap.glancemapcompanionapp.map.diagnostics.phoneFolderStorageKind
import com.glancemap.glancemapcompanionapp.map.source.PHONE_GPX_FOLDER_PREFERENCES
import com.glancemap.glancemapcompanionapp.map.source.PHONE_SOURCE_FOLDER_URI_KEY
import java.io.InputStream

internal enum class PhoneGpxFolderError {
    PERMISSION_LOST,
    SCAN_FAILED,
}

/** A direct child of the configured SAF tree; the URI stays internal to the companion source. */
internal data class PhoneGpxFolderFile(
    val id: String,
    val displayName: String,
    val documentUri: String,
    val isWritable: Boolean = false,
)

internal data class PhoneGpxFolderScanResult(
    val files: List<PhoneGpxFolderFile> = emptyList(),
    val folderName: String? = null,
    val error: PhoneGpxFolderError? = null,
    /** Files in the folder that the user removed from the Library; [files] leaves them out. */
    val hiddenCount: Int = 0,
)

/** Persists one SAF tree and exposes only its direct GPX children. */
@Suppress("TooManyFunctions") // Selection, permission, scan, and file operations share one SAF boundary.
internal class PhoneGpxFolderSource(
    private val context: Context,
) {
    val hiddenFiles = phoneGpxHiddenFiles(preferences())

    fun hasSelectedFolder(): Boolean = selectedFolderUri() != null

    fun selectFolder(uri: Uri): PhoneGpxFolderError? {
        scanCache.invalidate()
        val previousUri = selectedFolderUri()
        val selection =
            runCatching {
                takePersistedFolderPermission(uri)
                preferences().edit().putString(KEY_FOLDER_URI, uri.toString()).apply()
                if (previousUri != null && previousUri != uri) {
                    hiddenFiles.showAll()
                    runCatching {
                        releasePersistedFolderPermission(previousUri)
                    }
                }
            }
        PhoneFolderSourceDiagnostics.folderSelected(
            context = context,
            source = DIAGNOSTIC_SOURCE,
            uri = uri,
            replacedPrevious = previousUri != null && previousUri != uri,
            failure = selection.exceptionOrNull(),
        )
        return selection.fold(
            onSuccess = { null },
            onFailure = { PhoneGpxFolderError.PERMISSION_LOST },
        )
    }

    fun clearSelectedFolder() {
        scanCache.invalidate()
        selectedFolderUri()?.let { uri ->
            runCatching {
                releasePersistedFolderPermission(uri)
            }
        }
        preferences().edit().remove(KEY_FOLDER_URI).apply()
        hiddenFiles.showAll()
        PhoneFolderSourceDiagnostics.log(DIAGNOSTIC_SOURCE, "folder_cleared")
    }

    /**
     * The folder's GPX files, leaving out the [hiddenFiles]. Without [forceRescan], the last scan is reused while
     * the folder's children are unchanged (see [PhoneGpxFolderScanCache]); selecting the folder and manual refresh
     * pass true.
     */
    fun scanSelectedFolder(forceRescan: Boolean = false): PhoneGpxFolderScanResult {
        val treeUri = selectedFolderUri() ?: return PhoneGpxFolderScanResult()
        val startedAtMs = System.currentTimeMillis()
        val folderKey = treeUri.toString()
        val fingerprint = phoneGpxFolderFingerprint(context, treeUri)
        val cached = if (forceRescan) null else scanCache.cached(folderKey, fingerprint)
        val scan =
            if (cached != null) {
                PhoneFolderSourceDiagnostics.log(
                    DIAGNOSTIC_SOURCE,
                    "scan_reused",
                    "gpxFiles=${cached.files.size} durationMs=${elapsedMillisSince(startedAtMs)}",
                )
                cached
            } else {
                scanFolderUri(treeUri, startedAtMs).also { scanCache.store(folderKey, fingerprint, it) }
            }
        return hiddenFiles.leaveOut(scan)
    }

    private fun scanFolderUri(
        treeUri: Uri,
        startedAtMs: Long,
    ): PhoneGpxFolderScanResult {
        PhoneFolderSourceDiagnostics.log(
            DIAGNOSTIC_SOURCE,
            "scan_started",
            "storage=${phoneFolderStorageKind(treeUri)}",
        )
        val folder = runCatching { DocumentFile.fromTreeUri(context, treeUri) }.getOrNull()
        return if (folder == null || !folder.canRead()) {
            PhoneFolderSourceDiagnostics.log(
                DIAGNOSTIC_SOURCE,
                "scan_failed",
                "error=${PhoneGpxFolderError.PERMISSION_LOST} folderResolved=${folder != null} " +
                    "durationMs=${elapsedMillisSince(startedAtMs)}",
            )
            PhoneGpxFolderScanResult(error = PhoneGpxFolderError.PERMISSION_LOST)
        } else {
            scanFolder(folder, startedAtMs)
        }
    }

    @Suppress("TooGenericExceptionCaught") // Content providers may throw framework-specific exceptions.
    private fun scanFolder(
        folder: DocumentFile,
        startedAtMs: Long,
    ): PhoneGpxFolderScanResult =
        try {
            val documents = folder.listFiles()
            val files =
                documents
                    .mapNotNull { document ->
                        phoneGpxFolderFile(
                            name = document.name,
                            isFile = document.isFile,
                            documentUri = document.uri.toString(),
                            isWritable = document.canWrite(),
                        )
                    }.normalizedPhoneGpxFolderFiles()
            PhoneFolderSourceDiagnostics.log(
                DIAGNOSTIC_SOURCE,
                "scan_completed",
                "entries=${documents.size} gpxFiles=${files.size} writableFiles=${files.count { it.isWritable }} " +
                    "durationMs=${elapsedMillisSince(startedAtMs)}",
            )
            PhoneGpxFolderScanResult(
                files = files,
                folderName = folder.name?.takeIf(String::isNotBlank),
            )
        } catch (failure: SecurityException) {
            logScanFailure(PhoneGpxFolderError.PERMISSION_LOST, failure, startedAtMs)
            PhoneGpxFolderScanResult(error = PhoneGpxFolderError.PERMISSION_LOST)
        } catch (failure: Exception) {
            logScanFailure(PhoneGpxFolderError.SCAN_FAILED, failure, startedAtMs)
            PhoneGpxFolderScanResult(error = PhoneGpxFolderError.SCAN_FAILED)
        }

    private fun logScanFailure(
        error: PhoneGpxFolderError,
        failure: Throwable,
        startedAtMs: Long,
    ) {
        PhoneFolderSourceDiagnostics.log(
            DIAGNOSTIC_SOURCE,
            "scan_failed",
            "error=$error ${failure.diagnosticSummary()} durationMs=${elapsedMillisSince(startedAtMs)}",
        )
    }

    fun openInputStream(file: PhoneGpxFolderFile): InputStream? {
        val documentUri = Uri.parse(file.documentUri)
        return context.contentResolver.openInputStream(documentUri)
    }

    fun rename(
        file: PhoneGpxFolderFile,
        newName: String,
    ) {
        scanCache.invalidate()
        val document = mutableDocument(file)
        require(document.renameTo(phoneGpxFolderFileName(newName))) { "The GPX file could not be renamed." }
    }

    fun delete(file: PhoneGpxFolderFile) {
        scanCache.invalidate()
        val document = mutableDocument(file)
        require(document.delete()) { "The GPX file could not be deleted." }
    }

    private fun mutableDocument(file: PhoneGpxFolderFile): DocumentFile {
        require(file.isWritable) { "Android did not grant write access to this GPX folder." }
        val document = DocumentFile.fromSingleUri(context, Uri.parse(file.documentUri))
        require(document != null && document.canWrite()) { "Android did not grant write access to this GPX file." }
        return document
    }

    private fun takePersistedFolderPermission(uri: Uri) {
        val resolver = context.contentResolver
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.takePersistableUriPermission(uri, readWrite) }
            .recoverCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            .getOrThrow()
    }

    private fun releasePersistedFolderPermission(uri: Uri) {
        val resolver = context.contentResolver
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { resolver.releasePersistableUriPermission(uri, readWrite) }
            .recoverCatching { resolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            .getOrThrow()
    }

    private fun selectedFolderUri(): Uri? = preferences().getString(KEY_FOLDER_URI, null)?.let(Uri::parse)

    private fun preferences() = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    private companion object {
        const val PREFERENCES_NAME = PHONE_GPX_FOLDER_PREFERENCES
        const val DIAGNOSTIC_SOURCE = "gpx_folder"
        const val KEY_FOLDER_URI = PHONE_SOURCE_FOLDER_URI_KEY

        /** Shared by every instance: the map, Library and content operations each create their own source. */
        val scanCache = PhoneGpxFolderScanCache()
    }
}

/**
 * A folder GPX's modification time and size, so the map can keep its parsed track while the file is
 * unchanged. Null when the provider reports no time, and the file is then read on every load.
 */
internal fun phoneGpxFolderFileRevision(
    context: Context,
    file: PhoneGpxFolderFile,
): String? =
    runCatching {
        val columns = arrayOf(DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE)
        context.contentResolver.query(Uri.parse(file.documentUri), columns, null, null, null)?.use { cursor ->
            val modified = cursor.takeIf { it.moveToFirst() && !it.isNull(0) }?.getLong(0)?.takeIf { it > 0L }
            modified?.let { "$it:${if (cursor.isNull(1)) -1L else cursor.getLong(1)}" }
        }
    }.getOrNull()

internal fun phoneGpxFolderFile(
    name: String?,
    isFile: Boolean,
    documentUri: String,
    isWritable: Boolean = false,
): PhoneGpxFolderFile? =
    name
        ?.takeIf { isFile && isPhoneGpxFolderFileName(it) }
        ?.let { displayName ->
            PhoneGpxFolderFile(
                id = phoneGpxFolderSourceId(documentUri),
                displayName = displayName,
                documentUri = documentUri,
                isWritable = isWritable,
            )
        }

internal fun isPhoneGpxFolderFileName(name: String): Boolean {
    val baseName = name.dropLastWhile(Char::isWhitespace)
    if (!baseName.endsWith(".gpx", ignoreCase = true)) return false
    val stem = baseName.dropLast(4)
    return stem.isNotBlank() &&
        !stem.startsWith('~') &&
        !stem.endsWith(".part", ignoreCase = true) &&
        !stem.endsWith(".tmp", ignoreCase = true)
}

internal fun phoneGpxFolderFileName(value: String): String {
    val trimmed = value.trim().replace(Regex("\\s+"), " ")
    require(trimmed.isNotBlank()) { "Enter a GPX name first." }
    val safeName = java.io.File(trimmed).name
    require(safeName == trimmed) { "Enter a GPX name without a folder path." }
    val baseName = safeName.removePhoneGpxFileExtension(".gpx").trim()
    require(baseName.isNotBlank()) { "Enter a GPX name first." }
    return "$baseName.gpx"
}

internal fun phoneGpxFolderSourceId(documentUri: String): String = "$FOLDER_SOURCE_ID_PREFIX$documentUri"

/** True for a GPX read straight from the user's GPX folder, where the app keeps no copy of its own. */
internal fun isPhoneGpxFolderSourceId(id: String): Boolean = id.startsWith(FOLDER_SOURCE_ID_PREFIX)

private const val FOLDER_SOURCE_ID_PREFIX = "folder:"

private fun String.removePhoneGpxFileExtension(extension: String): String =
    takeIf { endsWith(extension, ignoreCase = true) }
        ?.dropLast(extension.length)
        ?: this

internal fun List<PhoneGpxFolderFile>.normalizedPhoneGpxFolderFiles(): List<PhoneGpxFolderFile> {
    val distinctFiles = distinctBy(PhoneGpxFolderFile::id)
    return distinctFiles.sortedBy { file -> phoneGpxDisplayNameFromFileName(file.displayName).lowercase() }
}
