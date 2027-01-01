package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererDiagnostics
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.Parameters
import org.mapsforge.map.datastore.MapCallback
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.reader.MapFile
import java.io.File

/**
 * The last level searched for a map's outline, and the first one always read as asked. Map files usually keep
 * levels 0 to 7 in one coarse part; later levels hold too much detail for a tile that covers the whole map.
 */
internal const val PHONE_MAP_OUTLINE_ZOOM_MAX = 7

private const val PHONE_MAP_OUTLINE_MARKER_NAME = ".far_out_outline"
private const val PHONE_MAP_OUTLINE_QUERY_TILE_PX = 256
private const val NANOS_PER_MILLI = 1_000_000L

/**
 * Keeps an offline map visible however far out the user zooms. A map file can announce levels that hold no
 * shapes, and its tiles were blank there. Tiles below the outline level are read at that level instead, so the
 * same land and sea are drawn smaller. Every other level is read as asked.
 *
 * The level is searched the first time a far-out tile needs it, on a render thread, so opening a map costs
 * nothing. The search opens its own [MapFile]: it must not go through this callback or share the renderer's file.
 */
internal class PhoneMapOutlineZoom(
    private val findOutlineZoom: () -> Byte,
) : MapCallback {
    constructor(mapFile: File) : this({ readPhoneMapOutlineZoom(mapFile) })

    private var found: Byte? = null

    override fun getQueryZoomLevel(zoomLevel: Byte): Byte =
        if (zoomLevel >= PHONE_MAP_OUTLINE_ZOOM_MAX) {
            zoomLevel
        } else {
            maxOf(zoomLevel, outlineZoom() ?: zoomLevel)
        }

    /** Null when the map could not be read this time; the next far-out tile tries again. */
    @Synchronized
    fun outlineZoom(): Byte? = found ?: search()?.also { found = it }

    private fun search(): Byte? {
        val startedAt = System.nanoTime()
        val zoom = runCatching(findOutlineZoom).getOrNull()
        PhoneOfflineMapRendererDiagnostics.recordLifecycleEvent(
            event = "map_outline_zoom",
            detail = "zoom=${zoom ?: "unreadable"} searchMs=${(System.nanoTime() - startedAt) / NANOS_PER_MILLI}",
        )
        return zoom
    }
}

/**
 * The first level that holds land or sea, which every theme draws at all levels. A map without those tags uses
 * its first level with any shape. When there is none up to [PHONE_MAP_OUTLINE_ZOOM_MAX], the map's own first
 * level is returned, which changes nothing.
 */
internal fun readPhoneMapOutlineZoom(file: File): Byte {
    val mapFile = MapFile(file)
    try {
        val info = mapFile.mapFileInfo
        val zooms =
            (info.zoomLevelMin..minOf(info.zoomLevelMax.toInt(), PHONE_MAP_OUTLINE_ZOOM_MAX))
                .asSequence()
                .map { it.toByte() }
        val outlineZoom =
            if (info.wayTags.any { it in Parameters.POLYGON_EXCEPTIONS }) {
                zooms.firstOrNull { zoom -> mapFile.waysAt(zoom).any { it.isLandOrSea() } }
            } else {
                null
            }
        return outlineZoom ?: zooms.firstOrNull { mapFile.waysAt(it).isNotEmpty() } ?: info.zoomLevelMin
    } finally {
        mapFile.close()
    }
}

/** Mapsforge's own list of land and sea tags, which it draws even where it leaves out other polygons. */
private fun Way.isLandOrSea(): Boolean = tags.any { it in Parameters.POLYGON_EXCEPTIONS }

/** All the map's ways at [zoom]: the query spans the world, and Mapsforge limits it to the map's own area. */
private fun MapFile.waysAt(zoom: Byte): List<Way> {
    if (mapFileHeader.getSubFileParameter(zoom.toInt()) == null) return emptyList()
    val lastTile = Tile.getMaxTileNumber(zoom)
    val result =
        readMapData(
            Tile(0, 0, zoom, PHONE_MAP_OUTLINE_QUERY_TILE_PX),
            Tile(lastTile, lastTile, zoom, PHONE_MAP_OUTLINE_QUERY_TILE_PX),
        )
    // Mapsforge logs a failed or interrupted read and returns null; that must not pass for an empty level.
    return checkNotNull(result) { "Level $zoom could not be read." }.ways
}

/**
 * Removes the blank tiles that an existing [bucket] saved before far-out tiles showed the outline: the cache name
 * only changes with the app version, and Mapsforge never redraws a tile it still has. Runs once per bucket and
 * leaves the levels from the outline on. An unreadable map leaves the bucket for the next opening.
 */
internal fun deletePhoneMapTilesWithoutOutline(
    bucket: File,
    outlineZoom: () -> Byte?,
) {
    if (File(bucket, PHONE_MAP_OUTLINE_MARKER_NAME).exists()) return
    val farLevels = (0 until PHONE_MAP_OUTLINE_ZOOM_MAX).filter { File(bucket, "$it").isDirectory }
    val firstKept = if (farLevels.isEmpty()) 0 else outlineZoom()?.toInt() ?: return
    farLevels.filter { it < firstKept }.forEach { File(bucket, "$it").deleteRecursively() }
    markPhoneMapTilesWithOutline(bucket)
}

/** A bucket created from now on never holds such blank tiles. */
internal fun markPhoneMapTilesWithOutline(bucket: File) {
    if (bucket.isDirectory) runCatching { File(bucket, PHONE_MAP_OUTLINE_MARKER_NAME).createNewFile() }
}
