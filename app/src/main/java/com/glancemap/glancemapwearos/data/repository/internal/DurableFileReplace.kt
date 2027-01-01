package com.glancemap.glancemapwearos.data.repository.internal

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

// Crash-safe replacement for small app-owned files: write a temp file with writeBytesDurably,
// then move it over the real file with replaceAtomically. At every point either the old or the
// new complete file sits under the final name. readWithTempFallback recovers a temp file left by
// a write that was interrupted before the move.

/** Writes and fsyncs, so a power loss cannot leave a partly written file to be moved into place. */
internal fun File.writeBytesDurably(bytes: ByteArray) = writeDurably { it.write(bytes) }

/** [writeBytesDurably] for content produced piece by piece, so it is never held in memory whole. */
internal fun File.writeDurably(write: (OutputStream) -> Unit) {
    FileOutputStream(this).use { stream ->
        val buffered = BufferedOutputStream(stream, WRITE_BUFFER_BYTES)
        write(buffered)
        buffered.flush()
        stream.fd.sync()
    }
}

private const val WRITE_BUFFER_BYTES = 64 * 1024

/**
 * Replaces [target] in one step; the existing file is never deleted first. If the move
 * fails, [target] is left untouched and the error propagates to the caller.
 */
internal fun File.replaceAtomically(target: File) {
    Files.move(toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}

/**
 * Reads [target] with [parse]. If it is missing or does not parse, falls back to [temp], the
 * only copy left by a write interrupted after the temp was complete but before the move, and
 * moves that temp into place. A stale temp never overrides a [target] that parses. Returns
 * null when neither parses.
 */
internal fun <T : Any> readWithTempFallback(
    target: File,
    temp: File,
    parse: (File) -> T?,
): T? {
    fun parseOrNull(file: File): T? = if (file.exists()) runCatching { parse(file) }.getOrNull() else null
    return parseOrNull(target)
        ?: parseOrNull(temp)?.also { runCatching { temp.replaceAtomically(target) } }
}
