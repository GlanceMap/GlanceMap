package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** What a POI file holds whatever the user switched on or off: whether it opens, its POI count and its categories. */
internal data class PhoneMapPoiFileContents(
    val isReadable: Boolean,
    val poiCount: Int?,
    val categories: List<PoiSqliteCategory>,
)

/**
 * Keeps each POI file's contents between full re-reads of the sources. An import, a download, opening the Library or
 * a new map screen re-read every file, and reading the categories of ten region files took 5 to 9 s on a Galaxy S8.
 * A file is taken as unchanged while its path, size and modified time are the same; its size and time are taken
 * before it is read, so a write during the read makes the next read see it as changed. The cache is shared by the
 * process because each map screen makes its own repository.
 */
internal class PhoneMapPoiFileContentsCache {
    private class Entry(
        val length: Long,
        val lastModified: Long,
        val contents: PhoneMapPoiFileContents,
    )

    private val entries = ConcurrentHashMap<String, Entry>()

    /** [file]'s kept contents when it is unchanged, calling [onReuse]; otherwise [read]'s, kept for next time. */
    fun contents(
        file: File,
        onReuse: () -> Unit = {},
        read: (File) -> PhoneMapPoiFileContents,
    ): PhoneMapPoiFileContents {
        val length = file.length()
        val lastModified = file.lastModified()
        val kept = entries[file.absolutePath]
        if (kept != null && kept.length == length && kept.lastModified == lastModified) {
            onReuse()
            return kept.contents
        }
        return read(file).also { entries[file.absolutePath] = Entry(length, lastModified, it) }
    }

    /** Reads [file] again whatever its size and time, for a caller that knows it just changed. */
    fun refreshed(
        file: File,
        read: (File) -> PhoneMapPoiFileContents,
    ): PhoneMapPoiFileContents {
        entries.remove(file.absolutePath)
        return contents(file, read = read)
    }

    /** Forgets the files of [directory] that are no longer in [files], so deleted or renamed ones are not kept. */
    fun keepOnly(
        directory: File,
        files: Collection<File>,
    ) {
        val kept = files.mapTo(mutableSetOf()) { it.absolutePath }
        val directoryPath = directory.absolutePath
        entries.keys.removeIf { path -> File(path).parent == directoryPath && path !in kept }
    }

    companion object {
        val shared = PhoneMapPoiFileContentsCache()
    }
}
