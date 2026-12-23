package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.storage.writeSynced
import java.io.File
import java.io.OutputStream

/**
 * Stores one Library GPX at [destination] and returns what it holds. It is written beside the route, forced to disk,
 * read back and only then moved into place, so a failed or interrupted save never leaves a cut or empty route, nor
 * destroys the one a replacement was meant to update. [unreadableMessage] is for a GPX whose own error has no text.
 */
internal fun storeRouteGpx(
    destination: File,
    unreadableMessage: String,
    write: (OutputStream) -> Unit,
): ParsedCompanionRoute {
    val temporary = File(destination.parentFile, ".${destination.name}.part")
    try {
        temporary.writeSynced(write)
        val parsed =
            runCatching { temporary.inputStream().use(CompanionGpxRouteParser::parse) }
                .getOrElse { error -> throw IllegalArgumentException(error.message ?: unreadableMessage, error) }
        check(temporary.renameTo(destination)) { "Could not save the GPX route." }
        return parsed
    } finally {
        temporary.delete()
    }
}
