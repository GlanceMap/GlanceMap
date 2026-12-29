package com.glancemap.glancemapcompanionapp.map.poi

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneRebuildableCacheFile
import com.glancemap.glancemapcompanionapp.map.storage.phoneAppInstallStamp
import com.glancemap.glancemapcompanionapp.map.storage.readNullable
import com.glancemap.glancemapcompanionapp.map.storage.readText
import com.glancemap.glancemapcompanionapp.map.storage.writeNullable
import com.glancemap.glancemapcompanionapp.map.storage.writeText
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteFiledIds
import com.glancemap.trailcore.poi.PoiPlaceCounts
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * What a POI file holds whatever the user switched on or off: whether it opens, its POI count, the folders the
 * Library lists and how many POIs are filed under each combination of them.
 */
internal data class PhoneMapPoiFileContents(
    val isReadable: Boolean,
    val poiCount: Int?,
    val categories: List<PoiSqliteCategory>,
    val places: PoiPlaceCounts = categories.directPlaces(),
    /** The file's own categories that never show, whatever is switched on. */
    val leftOutCategoryIds: Set<Int> = emptySet(),
    /** Names the shared folder list does not know, for the debug capture. */
    val unknownCategoryNames: List<String> = emptyList(),
    /** The POIs of the file's small folders, by the file's own categories; null when they were not read. */
    val filedIds: PoiSqliteFiledIds? = null,
)

/**
 * Keeps each POI file's contents between full re-reads of the sources. An import, a download, opening the Library or
 * a new map screen re-read every file, and reading the categories of ten region files took 5 to 9 s on a Galaxy S8.
 * A file is taken as unchanged while its path, size and modified time are the same; its size and time are taken
 * before it is read, so a write during the read makes the next read see it as changed. The cache is shared by the
 * process because each map screen makes its own repository, and [saved] keeps it between starts of the app.
 */
internal class PhoneMapPoiFileContentsCache(
    private val saved: PhoneRebuildableCacheFile? = null,
) {
    private class Entry(
        val length: Long,
        val lastModified: Long,
        val contents: PhoneMapPoiFileContents,
        /** Whether the next start may use it too: it was read in full, some time after the file was last written. */
        val isLasting: Boolean,
    ) {
        fun isOf(
            length: Long,
            lastModified: Long,
        ): Boolean = this.length == length && this.lastModified == lastModified
    }

    private val entries by lazy { ConcurrentHashMap(saved?.load(::readEntries).orEmpty()) }

    @Volatile
    private var hasUnsavedChange = false

    /** [file]'s kept contents when it is unchanged, calling [onReuse]; otherwise [read]'s, kept for next time. */
    fun contents(
        file: File,
        onReuse: () -> Unit = {},
        read: (File) -> PhoneMapPoiFileContents,
    ): PhoneMapPoiFileContents {
        val length = file.length()
        val lastModified = file.lastModified()
        val kept = entries[file.absolutePath]
        if (kept != null && kept.isOf(length, lastModified)) {
            onReuse()
            return kept.contents
        }
        return read(file).also { contents ->
            val isSettled = System.currentTimeMillis() - lastModified >= SETTLED_MILLIS
            entries[file.absolutePath] = Entry(length, lastModified, contents, isSettled && contents.isComplete())
            hasUnsavedChange = true
        }
    }

    /** [file]'s contents when they are kept and it is unchanged; never reads it. */
    fun kept(file: File): PhoneMapPoiFileContents? {
        val entry = entries[file.absolutePath]
        return entry?.takeIf { it.isOf(file.length(), file.lastModified()) }?.contents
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
        val forgotten = entries.keys.removeIf { path -> File(path).parent == directoryPath && path !in kept }
        if (forgotten) hasUnsavedChange = true
    }

    /** Keeps what was read for the next start of the app, if anything changed since the last call. */
    @Synchronized
    fun save() {
        if (saved == null || !hasUnsavedChange) return
        hasUnsavedChange = false
        val lasting = entries.filterValues { it.isLasting }
        saved.save { output ->
            output.writeInt(lasting.size)
            lasting.forEach { (path, entry) -> output.writeEntry(path, entry) }
        }
    }

    /** A file that did not open or was read in part may be fine next time, so it is only kept for this start. */
    private fun PhoneMapPoiFileContents.isComplete(): Boolean {
        val hasCategories = categories.isNotEmpty() || poiCount == 0
        return isReadable && poiCount != null && hasCategories
    }

    private fun DataOutputStream.writeEntry(
        path: String,
        entry: Entry,
    ) {
        writeText(path)
        writeLong(entry.length)
        writeLong(entry.lastModified)
        writeInt(checkNotNull(entry.contents.poiCount))
        writeInt(entry.contents.categories.size)
        entry.contents.categories.forEach { category ->
            writeInt(category.id)
            writeText(category.name)
            writeNullable(category.parentId, DataOutputStream::writeInt)
            writeInt(category.directCount)
            writeIds(category.fileCategoryIds)
        }
        writeInt(entry.contents.places.byCategories.size)
        entry.contents.places.byCategories.forEach { (categoryIds, places) ->
            writeIds(categoryIds)
            writeInt(places)
        }
        writeIds(entry.contents.leftOutCategoryIds)
        writeInt(entry.contents.unknownCategoryNames.size)
        entry.contents.unknownCategoryNames.forEach { writeText(it) }
        writeNullable(entry.contents.filedIds) { writeFiledIds(it) }
    }

    private fun readEntries(input: DataInputStream): Map<String, Entry> =
        List(input.readInt()) {
            input.readText() to
                Entry(
                    length = input.readLong(),
                    lastModified = input.readLong(),
                    contents =
                        PhoneMapPoiFileContents(
                            isReadable = true,
                            poiCount = input.readInt(),
                            categories = List(input.readInt()) { input.readCategory() },
                            places = input.readPlaces(),
                            leftOutCategoryIds = input.readIds(),
                            unknownCategoryNames = List(input.readInt()) { input.readText() },
                            filedIds = input.readNullable { readFiledIds() },
                        ),
                    isLasting = true,
                )
        }.toMap()

    private fun DataInputStream.readCategory(): PoiSqliteCategory =
        PoiSqliteCategory(
            id = readInt(),
            name = readText(),
            parentId = readNullable(DataInputStream::readInt),
            directCount = readInt(),
            fileCategoryIds = readIds(),
        )

    companion object {
        /** Some file systems keep times to the second or two, so a later write could leave the same time. */
        private const val SETTLED_MILLIS = 5_000L

        @Volatile
        private var shared: PhoneMapPoiFileContentsCache? = null

        fun shared(context: Context): PhoneMapPoiFileContentsCache =
            shared ?: synchronized(this) {
                shared ?: PhoneMapPoiFileContentsCache(
                    PhoneRebuildableCacheFile(
                        File(context.applicationContext.noBackupFilesDir, "phone-poi-file-contents.bin"),
                        phoneAppInstallStamp(context),
                    ),
                ).also { shared = it }
            }
    }
}

private fun DataOutputStream.writeFiledIds(filedIds: PoiSqliteFiledIds) {
    writeInt(filedIds.byCategories.size)
    filedIds.byCategories.forEach { (categoryIds, poiIds) ->
        writeIds(categoryIds)
        writeNullable(poiIds) { ids ->
            writeInt(ids.size)
            ids.forEach(::writeLong)
        }
    }
}

private fun DataOutputStream.writeIds(ids: Set<Int>) {
    writeInt(ids.size)
    ids.forEach(::writeInt)
}

private fun DataInputStream.readIds(): Set<Int> = List(readInt()) { readInt() }.toSet()

private fun DataInputStream.readPlaces(): PoiPlaceCounts {
    val rows = List(readInt()) { readIds() to readInt() }
    return PoiPlaceCounts(rows.toMap())
}

private fun DataInputStream.readFiledIds(): PoiSqliteFiledIds {
    val rows = List(readInt()) { readIds() to readNullable { LongArray(readInt()) { readLong() } } }
    return PoiSqliteFiledIds(rows.toMap())
}
