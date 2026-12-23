package com.glancemap.glancemapcompanionapp.map.storage

import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/**
 * Writes this file and forces its contents to disk. Call it before renaming a temporary file into place: a rename
 * can reach the disk before the contents, so a phone that shuts down then keeps an empty or cut file under the
 * final name.
 */
internal fun File.writeSynced(write: (OutputStream) -> Unit) {
    outputStream().use { output ->
        write(output)
        output.fd.sync()
    }
}

/** Forces the contents of an existing file to disk, whoever wrote them. */
internal fun File.syncToDisk() {
    RandomAccessFile(this, "rw").use { file -> file.fd.sync() }
}

/**
 * Forces the file names under this folder to disk: a rename or a new file can otherwise be lost after the file's own
 * contents are safe. Not every file system can sync a folder, so a refusal is ignored.
 */
internal fun File.syncDirectories() {
    walkTopDown().filter(File::isDirectory).forEach(File::syncDirectory)
}

internal fun File.syncDirectory() {
    runCatching { FileChannel.open(toPath(), StandardOpenOption.READ).use { it.force(true) } }
}
