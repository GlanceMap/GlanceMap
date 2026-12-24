package com.glancemap.glancemapwearos.presentation.features.maps.online

import org.mapsforge.core.model.Tile

/** Stored in place of a map file path while the online map is chosen. */
internal const val OPEN_TOPO_MAP_SELECTION = "online:opentopomap"
internal const val OPEN_TOPO_MAP_NAME = "OpenTopoMap"
internal const val OPEN_TOPO_MAP_CREDIT = "© OpenStreetMap contributors, SRTM\n© OpenTopoMap (CC-BY-SA)"
internal const val OPEN_TOPO_MAP_MAX_ZOOM = 17

internal fun isOnlineMapSelection(selection: String?): Boolean = selection?.trim() == OPEN_TOPO_MAP_SELECTION

/** The chosen map as a file on the watch; null when there is none or when an online map is chosen. */
internal fun offlineMapPathOf(selection: String?): String? {
    val path = selection?.trim()
    return path?.takeIf { it.isNotEmpty() && !isOnlineMapSelection(it) }
}

internal fun openTopoMapTileUrl(tile: Tile): String {
    val path = "${tile.zoomLevel}/${tile.tileX}/${tile.tileY}"
    return "https://a.tile.opentopomap.org/$path.png"
}

/** The tile to download for [tile]: itself, or the one over it at [maxZoom]. */
internal fun onlineSourceTile(
    tile: Tile,
    maxZoom: Int,
): Tile {
    val shift = (tile.zoomLevel - maxZoom).coerceAtLeast(0)
    return Tile(tile.tileX shr shift, tile.tileY shr shift, (tile.zoomLevel - shift).toByte(), tile.tileSize)
}

internal data class OnlineTileCrop(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/** The part of its [onlineSourceTile] that [tile] shows, for zoom levels the server does not have. */
internal fun onlineTileCrop(
    tile: Tile,
    maxZoom: Int,
): OnlineTileCrop {
    val scale = 1 shl (tile.zoomLevel - maxZoom)
    val column = tile.tileX % scale
    val row = tile.tileY % scale
    val left = column * tile.tileSize / scale
    val top = row * tile.tileSize / scale
    return OnlineTileCrop(
        left = left,
        top = top,
        right = maxOf(left + 1, (column + 1) * tile.tileSize / scale),
        bottom = maxOf(top + 1, (row + 1) * tile.tileSize / scale),
    )
}
