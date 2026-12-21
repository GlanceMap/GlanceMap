package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import android.graphics.Bitmap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import earth.worldwind.layer.Layer
import earth.worldwind.layer.mercator.MercatorTileFactory
import earth.worldwind.layer.mercator.MercatorTiledImageLayer
import earth.worldwind.render.image.ImageSource
import java.io.Closeable

/** The imagery draped over the 3D terrain when no offline map is shown. */
internal interface PhoneWorldWindMapImagery : Closeable {
    val layer: Layer
}

/**
 * The imagery when no Mapsforge map is draped: a raster MBTiles map read from its file, online imagery for an
 * online base map, or with neither (No map) a plain dark surface, so the relief shading alone shows the terrain
 * and nothing is downloaded.
 */
internal fun phoneWorldWindImageryWithoutMap(
    context: Context,
    mbtiles: PhoneOfflineMap?,
    provider: OnlineMapProvider?,
    diagnostics: PhoneWorldWindDiagnostics,
    activity: PhoneWorldWindActivity,
): PhoneWorldWindMapImagery =
    when {
        mbtiles != null -> PhoneWorldWindMbtilesImagery.open(mbtiles, diagnostics, activity)
        provider == null -> PhoneWorldWindPlainImagery()
        else -> PhoneWorldWindOnlineImagery(context, provider, diagnostics, activity)
    }

/** The colour of the No map terrain: dark, yet light enough for the relief shading to read. */
internal const val PHONE_WORLDWIND_PLAIN_SURFACE_COLOR = 0xFF404040.toInt()

/** Every tile is the same tiny one-colour bitmap; the terrain mesh, not the imagery, carries the relief. */
internal class PhoneWorldWindPlainImagery : PhoneWorldWindMapImagery {
    private val tile =
        ImageSource.fromBitmap(
            Bitmap.createBitmap(PLAIN_TILE_SIZE_PX, PLAIN_TILE_SIZE_PX, Bitmap.Config.ARGB_8888).apply {
                eraseColor(PHONE_WORLDWIND_PLAIN_SURFACE_COLOR)
            },
        )

    override val layer: MercatorTiledImageLayer =
        MercatorTiledImageLayer(
            "No map",
            MercatorTiledImageLayer.buildTiledSurfaceImage(
                object : MercatorTileFactory {
                    override val contentType = "No map"

                    override fun getImageSource(
                        x: Int,
                        y: Int,
                        z: Int,
                    ): ImageSource = tile
                },
                maxZoom = PLAIN_MAX_ZOOM,
                minZoom = 0,
            ),
        )

    override fun close() = Unit

    private companion object {
        const val PLAIN_TILE_SIZE_PX = 8
        const val PLAIN_MAX_ZOOM = 12
    }
}
