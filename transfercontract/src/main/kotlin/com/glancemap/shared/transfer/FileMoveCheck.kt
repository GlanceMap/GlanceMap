package com.glancemap.shared.transfer

import java.io.File
import java.io.IOException

/**
 * Call right after `Files.move`. On Android 7 that call is a bundled copy which ignores a refused rename, so a source
 * that is still there is the only sign of the failure. Newer versions throw from `Files.move` itself.
 */
fun requireMoved(source: File) {
    if (source.exists()) throw IOException("Could not move ${source.name}")
}
