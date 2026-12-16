package com.glancemap.glancemapcompanionapp.map.gpx

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.security.MessageDigest

/**
 * The last GPX folder scan, kept for the app process so opening the map or Library again does not list the
 * folder anew. A scan is reused only while the folder's fingerprint, from one cheap query of its direct
 * children, is unchanged; a failed scan or an unknown fingerprint is never reused.
 */
internal class PhoneGpxFolderScanCache {
    private var entry: Entry? = null

    private class Entry(
        val folder: String,
        val fingerprint: String,
        val result: PhoneGpxFolderScanResult,
    )

    @Synchronized
    fun cached(
        folder: String,
        fingerprint: String?,
    ): PhoneGpxFolderScanResult? {
        val kept = entry ?: return null
        return kept.result.takeIf { fingerprint != null && kept.folder == folder && kept.fingerprint == fingerprint }
    }

    @Synchronized
    fun store(
        folder: String,
        fingerprint: String?,
        result: PhoneGpxFolderScanResult,
    ) {
        entry = if (fingerprint != null && result.error == null) Entry(folder, fingerprint, result) else null
    }

    @Synchronized
    fun invalidate() {
        entry = null
    }
}

/** One value for a folder listing: any added, removed, renamed, rewritten or re-permissioned child changes it. */
internal fun phoneGpxFolderFingerprint(childRows: List<String>): String {
    val digest = MessageDigest.getInstance("SHA-256")
    childRows.sorted().forEach { row -> digest.update((row + "\n").toByteArray(Charsets.UTF_8)) }
    return "${childRows.size}:" + digest.digest().joinToString("") { "%02x".format(it) }
}

private val FINGERPRINT_COLUMNS =
    arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_FLAGS,
    )

/** The folder's fingerprint from a single children query; null when the provider cannot answer it. */
internal fun phoneGpxFolderFingerprint(
    context: Context,
    treeUri: Uri,
): String? =
    runCatching {
        val children =
            DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, DocumentsContract.getTreeDocumentId(treeUri))
        context.contentResolver.query(children, FINGERPRINT_COLUMNS, null, null, null)?.use { cursor ->
            val rows = ArrayList<String>(cursor.count)
            while (cursor.moveToNext()) {
                rows += FINGERPRINT_COLUMNS.indices.joinToString("|") { cursor.getString(it).orEmpty() }
            }
            phoneGpxFolderFingerprint(rows)
        }
    }.getOrNull()
