package com.glancemap.glancemapcompanionapp.refuges

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

internal fun poiShareUri(
    context: Context,
    file: File,
): Uri =
    poiFileUriWithCacheFallback(file, context.cacheDir) { shareFile ->
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
    }

internal fun <T> poiFileUriWithCacheFallback(
    file: File,
    cacheDir: File,
    uriForFile: (File) -> T,
): T {
    try {
        return uriForFile(file)
    } catch (_: IllegalArgumentException) {
        // FileProvider's external-files root can omit removable volumes.
    }

    val directory = File.createTempFile("poi-share-", "", cacheDir)
    check(directory.delete() && directory.mkdir()) { "Could not prepare POI sharing cache." }
    var shared = false
    try {
        val copy = File(directory, file.name)
        file.copyTo(copy)
        return uriForFile(copy).also { shared = true }
    } finally {
        if (!shared) directory.deleteRecursively()
    }
}
