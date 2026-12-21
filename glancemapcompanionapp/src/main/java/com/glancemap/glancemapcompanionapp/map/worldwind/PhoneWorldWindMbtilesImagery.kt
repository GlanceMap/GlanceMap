package com.glancemap.glancemapcompanionapp.map.worldwind

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.glancemap.glancemapcompanionapp.map.offline.MbtilesCredits
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKind
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesKinds
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesRasterInfo
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMbtilesRasterTiles
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.phoneMbtilesImageBytes
import earth.worldwind.layer.mercator.MercatorTileFactory
import earth.worldwind.layer.mercator.MercatorTiledImageLayer
import earth.worldwind.render.image.ImageSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * True when the 3D view should ask the file for this tile: within its zooms and, when it declares them, its
 * bounds. Lower zooms stay empty, as in 2D; past the highest zoom WorldWind keeps magnifying the last tiles.
 */
internal fun phoneWorldWindMbtilesTileWanted(
    info: PhoneMbtilesRasterInfo,
    tile: PhoneWorldWindTile,
): Boolean {
    val count = if (tile.z in info.zooms) 1 shl tile.z else 0
    val inGrid = tile.x in 0 until count && tile.y in 0 until count
    val bounds = info.bounds ?: return inGrid
    return inGrid && phoneWorldWindTileBounds(tile).intersects(bounds.south, bounds.west, bounds.north, bounds.east)
}

/** A raster MBTiles map draped over the relief, its tiles read from the file as WorldWind asks for them. */
internal class PhoneWorldWindMbtilesImagery(
    private val tiles: PhoneMbtilesRasterTiles,
    diagnostics: PhoneWorldWindDiagnostics,
    activity: PhoneWorldWindActivity,
) : PhoneWorldWindMapImagery {
    override val layer: MercatorTiledImageLayer =
        MercatorTiledImageLayer(
            "Offline MBTiles",
            MercatorTiledImageLayer.buildTiledSurfaceImage(
                object : MercatorTileFactory {
                    override val contentType = "Offline MBTiles"

                    override fun getImageSource(
                        x: Int,
                        y: Int,
                        z: Int,
                    ): ImageSource? {
                        if (!phoneWorldWindMbtilesTileWanted(tiles.info, PhoneWorldWindTile(z, x, y))) return null
                        return ImageSource.fromImageFactory(
                            object : ImageSource.ImageFactory {
                                override suspend fun createBitmap(): Bitmap? =
                                    activity.track {
                                        withContext(Dispatchers.IO) { decode(z, x, y, diagnostics) }
                                    }
                            },
                        )
                    }
                },
                maxZoom = tiles.info.zooms.last,
                // The file's lowest zoom would make WorldWind build every tile of that zoom for the whole world.
                minZoom = 0,
            ),
        )

    /** A tile the file leaves out is simply empty; only one that cannot be decoded is reported. */
    private fun decode(
        z: Int,
        x: Int,
        y: Int,
        diagnostics: PhoneWorldWindDiagnostics,
    ): Bitmap? {
        val stored = tiles.tile(z, x, y) ?: return null
        val bitmap =
            runCatching {
                val bytes = phoneMbtilesImageBytes(stored)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        if (bitmap == null) diagnostics.tileFailed("mbtiles", "decode_z$z")
        return bitmap
    }

    override fun close() = tiles.close()

    companion object {
        /** Opens [map] for 3D and credits it as 2D does; throws when it is not a raster MBTiles map. */
        fun open(
            map: PhoneOfflineMap,
            diagnostics: PhoneWorldWindDiagnostics,
            activity: PhoneWorldWindActivity,
        ): PhoneWorldWindMbtilesImagery {
            val tiles = PhoneMbtilesRasterTiles.open(map.file)
            if (tiles == null) {
                PhoneMbtilesKinds.read(map.file)
                error("Not a raster MBTiles map")
            }
            PhoneMbtilesKinds.record(map.file, PhoneMbtilesKind.RASTER)
            MbtilesCredits.record(map.rendererIdentity, tiles.info.credit)
            return PhoneWorldWindMbtilesImagery(tiles, diagnostics, activity)
        }
    }
}
