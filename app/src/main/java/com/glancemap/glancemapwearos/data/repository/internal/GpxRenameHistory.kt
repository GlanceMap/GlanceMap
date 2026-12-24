package com.glancemap.glancemapwearos.data.repository.internal

import android.content.SharedPreferences
import java.io.File
import java.security.MessageDigest

private const val HASH_BUFFER_BYTES = 64 * 1024
private const val MAX_EARLIER_CHECKSUMS = 8

/**
 * The checksums a renamed GPX file had before. Renaming rewrites the title inside the file, and the phone knows a
 * recording by its checksum, so without this it would take a renamed recording for a new one.
 */
internal class GpxRenameHistory(
    private val prefs: SharedPreferences,
) {
    fun record(
        before: String,
        after: String,
    ) {
        val earlier = (earlierThan(before) + before).distinct() - after
        if (earlier.isEmpty()) return
        prefs.edit().putString(after, earlier.take(MAX_EARLIER_CHECKSUMS).joinToString(",")).apply()
    }

    fun earlierThan(sha256: String): List<String> =
        prefs
            .getString(sha256, null)
            .orEmpty()
            .split(',')
            .filter(String::isNotBlank)

    /** The renamed files known now, by checksum. */
    fun renamed(): Set<String> = prefs.all.keys.toSet()

    fun forget(sha256s: Set<String>) {
        if (sha256s.isNotEmpty()) prefs.edit().apply { sha256s.forEach(::remove) }.apply()
    }
}

internal fun File.sha256Hex(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().use { input ->
        val buffer = ByteArray(HASH_BUFFER_BYTES)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
