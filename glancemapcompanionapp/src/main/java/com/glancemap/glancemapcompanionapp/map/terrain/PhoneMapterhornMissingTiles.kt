package com.glancemap.glancemapcompanionapp.map.terrain

/**
 * Mapterhorn tiles that answered 404. Mapterhorn has every area down to zoom 12 and finer zooms only where
 * high-resolution data exists, so a missing tile's finer tiles are missing too: a request under one starts at its
 * parent instead of asking the server again. Bounded and safe to share between threads.
 */
internal class PhoneMapterhornMissingTiles(
    maxEntries: Int = PHONE_MAPTERHORN_MISSING_TILES,
) {
    private val missing =
        object : LinkedHashMap<PhoneOnlineDemTileId, Unit>(maxEntries, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<PhoneOnlineDemTileId, Unit>?): Boolean {
                val full = size > maxEntries
                return full
            }
        }

    fun markMissing(id: PhoneOnlineDemTileId) = synchronized(missing) { missing[id] = Unit }

    fun isMissing(id: PhoneOnlineDemTileId): Boolean = synchronized(missing) { missing[id] != null }

    /** [id], or the parent of its coarsest ancestor known to be missing. */
    fun startTile(id: PhoneOnlineDemTileId): PhoneOnlineDemTileId =
        synchronized(missing) {
            var start = id
            var current: PhoneOnlineDemTileId? = id
            while (current != null) {
                val parent = current.parent()
                if (parent != null && missing[current] != null) start = parent
                current = parent
            }
            start
        }
}

/** About 100 KB; a 404 chain from zoom 17 to 12 adds five entries. */
internal const val PHONE_MAPTERHORN_MISSING_TILES = 2048
