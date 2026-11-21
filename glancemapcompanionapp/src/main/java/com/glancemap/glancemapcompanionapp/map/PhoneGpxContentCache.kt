package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import java.security.MessageDigest
import java.util.LinkedHashMap

/** Reuses parsed data only for identical file contents; failed parses are never cached. */
internal class PhoneGpxContentCache {
    private data class Entry(
        val parsed: ParsedCompanionRoute,
        val bytes: Int,
    )

    private val entries = LinkedHashMap<List<Byte>, Entry>(16, 0.75f, true)
    private var retainedPoints = 0
    private var retainedBytes = 0

    @Synchronized
    fun parse(bytes: ByteArray): ParsedCompanionRoute {
        val key = MessageDigest.getInstance("SHA-256").digest(bytes).toList()
        entries[key]?.let { return it.parsed }
        val parsed = CompanionGpxRouteParser.parse(bytes.inputStream())
        if (parsed.points.size > MAX_POINTS || parsed.waypoints.size > MAX_POINTS || bytes.size > MAX_BYTES) return parsed
        entries[key] = Entry(parsed, bytes.size)
        retainedPoints += parsed.points.size + parsed.waypoints.size
        retainedBytes += bytes.size
        while (entries.size > MAX_ENTRIES || retainedPoints > MAX_POINTS || retainedBytes > MAX_BYTES) {
            val evicted = entries.remove(entries.keys.first()) ?: break
            retainedPoints -= evicted.parsed.points.size + evicted.parsed.waypoints.size
            retainedBytes -= evicted.bytes
        }
        return parsed
    }

    private companion object {
        const val MAX_ENTRIES = 16
        const val MAX_POINTS = 100_000
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}
