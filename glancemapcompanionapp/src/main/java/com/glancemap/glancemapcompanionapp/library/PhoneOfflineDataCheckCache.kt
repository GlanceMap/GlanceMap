package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException

/**
 * Remembers whether each elevation/routing file passed its integrity check, keyed by path and reused only
 * while the file keeps the same size and modification time. Kept on disk so reopening the app does not
 * decompress every unchanged elevation tile again; a missing or unreadable cache only means re-checking.
 */
internal class PhoneOfflineDataCheckCache(
    private val file: File,
) {
    private data class Entry(
        @field:SerializedName("size") val sizeBytes: Long,
        @field:SerializedName("modified") val modifiedMillis: Long,
        @field:SerializedName("usable") val usable: Boolean,
    )

    private val gson = Gson()
    private var entries: MutableMap<String, Entry>? = null
    private var dirty = false

    /**
     * The cached result while the file keeps its size and modification time, otherwise [check]'s. The check runs
     * outside the lock, so the Library scan and a download can check different files at the same time.
     */
    fun isUsable(
        dataFile: File,
        check: (File) -> Boolean,
    ): Boolean {
        val size = dataFile.length()
        val modified = dataFile.lastModified()
        synchronized(this) {
            val known = loaded()[dataFile.absolutePath]
            if (known != null && known.sizeBytes == size && known.modifiedMillis == modified) return known.usable
        }
        val usable = check(dataFile)
        record(dataFile, Entry(size, modified, usable))
        return usable
    }

    /** Records a file that has just passed the full check under another name, such as a download moved in place. */
    fun recordUsable(dataFile: File) {
        record(dataFile, Entry(dataFile.length(), dataFile.lastModified(), usable = true))
    }

    /**
     * Runs [check] for every file without a valid cached result, at most [parallelism] at a time, and
     * records the results. The checks only read their own file, so running them together gives the
     * same results as one by one; it only shortens the first scan after a reinstall or new downloads.
     */
    suspend fun <T> checkUncached(
        candidates: List<Pair<File, T>>,
        parallelism: Int,
        check: (File, T) -> Boolean,
    ) {
        val pending = synchronized(this) { candidates.filterNot { (dataFile, _) -> isKnown(dataFile) } }
        if (pending.isEmpty()) return
        val workers = Dispatchers.IO.limitedParallelism(parallelism.coerceAtLeast(1))
        coroutineScope {
            pending
                .map { (dataFile, kind) ->
                    async(workers) {
                        ensureActive()
                        val size = dataFile.length()
                        val modified = dataFile.lastModified()
                        val usable = check(dataFile, kind)
                        record(dataFile, Entry(size, modified, usable))
                    }
                }.awaitAll()
        }
    }

    /** Whether a check result is cached for the file as it is now (same size and modification time). */
    @Synchronized
    fun isKnown(dataFile: File): Boolean {
        val known = loaded()[dataFile.absolutePath]
        return known != null && known.sizeBytes == dataFile.length() && known.modifiedMillis == dataFile.lastModified()
    }

    @Synchronized
    private fun record(
        dataFile: File,
        entry: Entry,
    ) {
        loaded()[dataFile.absolutePath] = entry
        dirty = true
    }

    /** Drops files that are no longer installed, then writes the cache if anything changed. */
    @Synchronized
    fun save(installedPaths: Set<String>? = null) {
        val loaded = loaded()
        if (installedPaths != null && loaded.keys.retainAll(installedPaths)) dirty = true
        if (!dirty) return
        try {
            file.parentFile?.mkdirs()
            val temporary = File(file.path + ".tmp")
            temporary.writeText(gson.toJson(loaded))
            if (!temporary.renameTo(file)) temporary.delete()
            dirty = false
        } catch (_: IOException) {
            // Not saving only costs a re-check on the next launch.
        }
    }

    private fun loaded(): MutableMap<String, Entry> = entries ?: read().also { entries = it }

    companion object {
        private const val FILE_NAME = "phone-offline-data-checks.json"

        @Volatile
        private var shared: PhoneOfflineDataCheckCache? = null

        /** One cache per process, so the Library and the download service reuse each other's checks. */
        fun shared(context: Context): PhoneOfflineDataCheckCache =
            shared ?: synchronized(this) {
                shared ?: PhoneOfflineDataCheckCache(File(context.applicationContext.noBackupFilesDir, FILE_NAME))
                    .also { shared = it }
            }
    }

    private fun read(): MutableMap<String, Entry> {
        val type = object : TypeToken<Map<String, Entry>>() {}.type
        val stored =
            try {
                file.takeIf(File::isFile)?.readText()?.let { gson.fromJson<Map<String, Entry>>(it, type) }
            } catch (_: IOException) {
                null
            } catch (_: JsonParseException) {
                null
            }
        return stored.orEmpty().toMutableMap()
    }
}
