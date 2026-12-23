package com.glancemap.glancemapcompanionapp.map.storage

import java.io.File
import java.io.OutputStream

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
