package com.glancemap.glancemapcompanionapp.map.diagnostics

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrno
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches

private const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"
private const val DOWNLOADS_AUTHORITY = "com.android.providers.downloads.documents"
private val removableVolumeIdPattern = Regex("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}")

/**
 * Debug-capture lines for folder and file sources (GPX folder, elevation folder, POI files), in the
 * same `key=value` style as the offline map import diagnostics. Lines name the storage kind, counts
 * and failure causes but never folder or track names. Nothing is recorded unless a debug capture is
 * running.
 */
internal object PhoneFolderSourceDiagnostics {
    private const val TAG = "PhoneFolderSource"

    fun log(
        source: String,
        event: String,
        details: String = "",
    ) {
        PhoneDebugCapture.log(TAG, phoneFolderSourceDiagnosticLine(source, event, details))
    }

    /** Folder picked in the system picker: where it lives and whether Android kept the access grant. */
    fun folderSelected(
        context: Context,
        source: String,
        uri: Uri,
        replacedPrevious: Boolean,
        failure: Throwable?,
    ) {
        val details =
            "storage=${phoneFolderStorageKind(uri)} persistedRead=${context.hasPersistedRead(uri)} " +
                "replacedPrevious=$replacedPrevious" + (failure?.let { " ${it.diagnosticSummary()}" }.orEmpty())
        log(source, if (failure == null) "folder_selected" else "folder_select_failed", details)
    }
}

internal fun phoneFolderSourceDiagnosticLine(
    source: String,
    event: String,
    details: String,
): String = "source=$source event=$event" + details.takeIf(String::isNotBlank)?.let { " $it" }.orEmpty()

/** Storage kind for a SAF tree, without its folder names: internal, sd_card, downloads, or the provider. */
internal fun phoneFolderStorageKind(
    authority: String?,
    treeDocumentId: String?,
): String {
    val volume = treeDocumentId?.substringBefore(':', missingDelimiterValue = "")
    return when (authority) {
        EXTERNAL_STORAGE_AUTHORITY ->
            when {
                volume == "primary" -> "internal"
                volume == "home" -> "internal_documents"
                volume == "raw" -> "raw_path"
                volume != null && volume.matches(removableVolumeIdPattern) -> "sd_card"
                else -> "external_other"
            }
        DOWNLOADS_AUTHORITY -> "downloads"
        null -> "unknown"
        else -> "provider:$authority"
    }
}

internal fun phoneFolderStorageKind(uri: Uri): String =
    phoneFolderStorageKind(
        authority = uri.authority,
        treeDocumentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull(),
    )

/**
 * Exception class and errno code, for a failure that the UI reduces to a generic error. The message itself is left
 * out: it can name a file or carry a folder URI, and a capture is shared.
 */
internal fun Throwable.diagnosticSummary(): String =
    buildString {
        append("exception=${captureErrorClass(this@diagnosticSummary)}")
        captureErrno(this@diagnosticSummary)?.let { append(" errno=$it") }
    }

private fun Context.hasPersistedRead(uri: Uri): Boolean =
    runCatching {
        contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == uri && permission.isReadPermission
        }
    }.getOrDefault(false)

/** Elapsed milliseconds since [startedAtMs], never negative. */
internal fun elapsedMillisSince(startedAtMs: Long): Long = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
