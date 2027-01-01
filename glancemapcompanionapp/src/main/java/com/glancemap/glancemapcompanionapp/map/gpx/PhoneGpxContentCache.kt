package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import java.security.MessageDigest
import java.util.LinkedHashMap

/** Reuses parsed data only for identical file contents; files that cannot be parsed are never cached. */
internal class PhoneGpxContentCache(
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxPoints: Int = MAX_POINTS,
    private val maxBytes: Int = MAX_BYTES,
    /** Keeps parsed files between starts of the app; null keeps them in memory only. */
    private val store: PhoneGpxParsedStore? = null,
) {
    private data class Entry(
        val parsed: ParsedCompanionRoute,
        val bytes: Int,
    ) {
        val points: Int get() = parsed.points.size + parsed.waypoints.size
    }

    private val entries = LinkedHashMap<List<Byte>, Entry>(16, 0.75f, true)
    private var retainedPoints = 0
    private var retainedBytes = 0

    /** Like [CompanionGpxRouteParser.parse]: fails for a GPX without a track or route of two points. */
    fun parse(bytes: ByteArray): ParsedCompanionRoute =
        parseContents(bytes).also { parsed ->
            require(parsed.hasRoute()) { "The GPX does not contain a track or route with at least two points." }
        }

    /** Like [CompanionGpxRouteParser.parseContents]: a GPX of waypoints only, or of nothing, has no points. */
    @Synchronized
    fun parseContents(bytes: ByteArray): ParsedCompanionRoute {
        val key = MessageDigest.getInstance("SHA-256").digest(bytes).toList()
        entries[key]?.let { return it.parsed }
        val entry = Entry(storedOrParsed(key, bytes), bytes.size)
        // Admission uses the same combined point budget as eviction, so an oversized file cannot flush the cache.
        if (entry.points <= maxPoints && entry.bytes <= maxBytes) retain(key, entry)
        return entry.parsed
    }

    private fun storedOrParsed(
        key: List<Byte>,
        bytes: ByteArray,
    ): ParsedCompanionRoute {
        if (store == null) return CompanionGpxRouteParser.parseContents(bytes.inputStream())
        val hash = key.joinToString("") { byte -> "%02x".format(byte) }
        return store.load(hash)
            ?: CompanionGpxRouteParser.parseContents(bytes.inputStream()).also { parsed -> store.save(hash, parsed) }
    }

    private fun retain(
        key: List<Byte>,
        entry: Entry,
    ) {
        entries[key] = entry
        retainedPoints += entry.points
        retainedBytes += entry.bytes
        while (entries.size > maxEntries || retainedPoints > maxPoints || retainedBytes > maxBytes) {
            val evicted = entries.remove(entries.keys.first()) ?: break
            retainedPoints -= evicted.points
            retainedBytes -= evicted.bytes
        }
    }

    private companion object {
        const val MAX_ENTRIES = 16
        const val MAX_POINTS = 100_000
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}

/** Whether a parsed GPX has a track or route of at least two points, as the map needs to draw it. */
internal fun ParsedCompanionRoute.hasRoute(): Boolean = points.size >= CompanionGpxRouteParser.MINIMUM_ROUTE_POINT_COUNT
