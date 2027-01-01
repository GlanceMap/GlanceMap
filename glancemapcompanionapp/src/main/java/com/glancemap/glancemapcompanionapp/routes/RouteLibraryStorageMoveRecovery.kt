package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.storage.PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME
import java.io.File

/**
 * Brings back GPX files that an older release build set aside while moving the storage folder: it could not
 * read the Library index, so it kept the index but moved every file to the conflicts folder. A route the user
 * deleted is no longer in the index and stays where it is.
 */
internal fun restoreRoutesSetAsideByStorageMove(
    routesDirectory: File,
    storedFileNames: List<String>,
): Int {
    val missing = storedFileNames.filterNot { name -> File(routesDirectory, name).isFile }
    val setAside =
        File(routesDirectory.parentFile, "$PHONE_OFFLINE_MIGRATION_CONFLICT_DIRECTORY_NAME/route-library")
    if (missing.isEmpty() || !setAside.isDirectory) return 0
    val folders = setAside.listFiles(File::isDirectory).orEmpty().sortedByDescending(File::lastModified)
    return missing.distinct().count { name ->
        val kept = folders.map { File(it, name) }.firstOrNull { File(name).name == name && it.isFile }
        val restored = kept != null && kept.renameTo(File(routesDirectory, name))
        if (restored) kept?.parentFile?.takeIf { it.list().isNullOrEmpty() }?.delete()
        restored
    }
}
