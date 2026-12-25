package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.glancemap.glancemapwearos.core.maps.OnlineMap
import org.mapsforge.core.model.Tile
import java.io.IOException

/** Online tiles as plain pixels, for the 3D view. */
internal class OnlineTilePixels(
    private val map: OnlineMap,
    private val http: OnlineTileHttp,
) {
    /** The picture of [tile], enlarged from the server's deepest zoom where needed. Waits for the download. */
    fun load(tile: Tile): IntArray {
        val source = onlineSourceTile(tile, map.maxZoom)
        val bytes = http.load(map.tileUrl(source.zoomLevel.toInt(), source.tileX, source.tileY)).bytes
        val downloaded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: throw IOException("Unreadable tile")
        val size = tile.tileSize
        val crop = onlineTileCrop(Tile(tile.tileX, tile.tileY, tile.zoomLevel, downloaded.width), map.maxZoom)
        val drawn = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        try {
            Canvas(drawn).drawBitmap(
                downloaded,
                Rect(crop.left, crop.top, crop.right, crop.bottom),
                Rect(0, 0, size, size),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            return IntArray(size * size).also { drawn.getPixels(it, 0, size, 0, 0, size, size) }
        } finally {
            downloaded.recycle()
            drawn.recycle()
        }
    }
}
