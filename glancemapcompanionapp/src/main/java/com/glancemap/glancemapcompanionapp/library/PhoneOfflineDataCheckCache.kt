package com.glancemap.glancemapcompanionapp.library

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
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

    @Synchronized
    fun isUsable(
        dataFile: File,
        check: (File) -> Boolean,
    ): Boolean {
        val loaded = loaded()
        val size = dataFile.length()
        val modified = dataFile.lastModified()
        val known = loaded[dataFile.absolutePath]
        if (known != null && known.sizeBytes == size && known.modifiedMillis == modified) return known.usable
        val usable = check(dataFile)
        loaded[dataFile.absolutePath] = Entry(size, modified, usable)
        dirty = true
        return usable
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
