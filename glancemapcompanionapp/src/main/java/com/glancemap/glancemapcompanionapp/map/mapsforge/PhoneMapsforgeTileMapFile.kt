package com.glancemap.glancemapcompanionapp.map.mapsforge

import org.mapsforge.core.model.Tile
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.reader.MapFile
import java.io.File

/**
 * The map file behind the phone's 2D tiles. It reads far-out tiles at the [outline] level, and remembers a failed
 * read for the tile cache. Closing the map or interrupting a render thread makes a read fail; Mapsforge then
 * still draws the tile, but blank, and stores it.
 */
internal class PhoneMapsforgeTileMapFile(
    file: File,
) : MapFile(file) {
    val outline = PhoneMapOutlineZoom(file)
    private val readFailed = ThreadLocal<Boolean>()

    init {
        setMapCallback(outline)
    }

    override fun readMapData(tile: Tile): MapReadResult? {
        val result = super.readMapData(tile)
        readFailed.set(result == null)
        return result
    }

    /** Whether this thread's last tile could not be read. Mapsforge reads, draws and stores a tile on one thread. */
    fun takeReadFailure(): Boolean {
        val failed = readFailed.get() == true
        readFailed.remove()
        return failed
    }
}
