package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.hike.uri
import com.glancemap.glancemapcompanionapp.routes.watchSha256
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * The keys of the Library GPX that a paired watch holds. The watch lists the SHA-256 of every GPX file it keeps,
 * and a file the phone sent arrives unchanged, so a Library GPX is on the watch when its checksum is listed.
 * Nothing is hashed until a watch has listed its files.
 */
@Composable
internal fun rememberLibraryOnWatchKeys(
    items: List<PhoneLibraryItem>,
    watchShas: Set<String>,
    routeUri: suspend (String) -> Uri?,
): Set<String> {
    val context = LocalContext.current.applicationContext
    val keys by produceState(emptySet<String>(), items, watchShas) {
        value =
            if (watchShas.isEmpty()) {
                emptySet()
            } else {
                withContext(Dispatchers.IO) {
                    libraryOnWatchKeys(items, watchShas) { PhoneLibraryGpxChecksums.of(context, it, routeUri) }
                }
            }
    }
    return keys
}

/** A route imported from the watch is matched by the checksum it arrived with before its file is hashed. */
internal suspend fun libraryOnWatchKeys(
    items: List<PhoneLibraryItem>,
    watchShas: Set<String>,
    checksum: suspend (PhoneLibraryItem) -> String?,
): Set<String> =
    items
        .filter(PhoneLibraryItem::canSendToWatch)
        .filter { item ->
            val imported = (item as? PhoneLibraryItem.Gpx)?.route?.watchSha256?.lowercase()
            imported.listedIn(watchShas) || checksum(item).listedIn(watchShas)
        }.mapTo(HashSet(), PhoneLibraryItem::key)

private fun String?.listedIn(shas: Set<String>): Boolean = this != null && this in shas

/** Checksums of Library GPX files for the app's lifetime, per file version, so reopening the Library reads nothing. */
private object PhoneLibraryGpxChecksums {
    private val known = ConcurrentHashMap<String, String>()

    suspend fun of(
        context: Context,
        item: PhoneLibraryItem,
        routeUri: suspend (String) -> Uri?,
    ): String? {
        val file = item.watchGpxFile()?.uri()
        val version =
            when (item) {
                // A saved route's file changes only with an edit, which also changes its summary.
                is PhoneLibraryItem.Gpx -> "${item.key}|${item.route.storedFileName}|${item.route.summary}"
                is PhoneLibraryItem.ReceivedGpx -> "${item.key}|${item.exportId}"
                else -> file?.let { "${item.key}|${documentVersion(context, it)}" }
            } ?: return null
        return known[version] ?: source(item, file, routeUri)
            ?.let { sha256(context, it) }
            ?.also { known[version] = it }
    }

    /** Resolved only on a miss: a saved route on an SD card is copied to the cache to get its URI. */
    private suspend fun source(
        item: PhoneLibraryItem,
        file: Uri?,
        routeUri: suspend (String) -> Uri?,
    ): Uri? = if (item is PhoneLibraryItem.Gpx) routeUri(item.route.id) else file

    /** Size and modification time of a document, where its provider reports them. */
    private fun documentVersion(
        context: Context,
        uri: Uri,
    ): String =
        runCatching {
            val columns = arrayOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
            context.contentResolver.query(uri, columns, null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return@use ""
                columns.joinToString(":") { column ->
                    cursor
                        .getColumnIndex(column)
                        .takeIf { it >= 0 }
                        ?.let(cursor::getString)
                        .orEmpty()
                }
            }
        }.getOrNull().orEmpty()

    private fun sha256(
        context: Context,
        uri: Uri,
    ): String? =
        try {
            context.contentResolver.openInputStream(uri)?.use { it.sha256() }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }

    private fun InputStream.sha256(): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(HASH_BUFFER_BYTES)
        var read = read(buffer)
        while (read > 0) {
            digest.update(buffer, 0, read)
            read = read(buffer)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val HASH_BUFFER_BYTES = 64 * 1024
}
