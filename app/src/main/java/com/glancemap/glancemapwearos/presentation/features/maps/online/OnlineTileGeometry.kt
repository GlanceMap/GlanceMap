package com.glancemap.glancemapwearos.presentation.features.maps.online

import org.mapsforge.core.model.Tile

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
    val scale = 1 shl (tile.zoomLevel - maxZoom).coerceAtLeast(0)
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
