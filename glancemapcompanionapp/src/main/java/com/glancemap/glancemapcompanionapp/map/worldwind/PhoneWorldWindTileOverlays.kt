package com.glancemap.glancemapcompanionapp.map.worldwind

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlaySource
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOverlayTileHttp
import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneTileOverlayUrl
import earth.worldwind.WorldWind
import earth.worldwind.layer.Layer
import earth.worldwind.layer.LayerList
import earth.worldwind.layer.mercator.MercatorTileFactory
import earth.worldwind.layer.mercator.MercatorTiledImageLayer
import earth.worldwind.render.image.ImageSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.Tile
import java.io.Closeable

private const val OVERLAY_TILE_SIZE_PX = 256

/** The address of [tile], or null where the source draws nothing: outside its zooms or its countries. */
internal fun phoneWorldWindOverlayTileUrl(
    source: PhoneOverlaySource,
    tile: PhoneWorldWindTile,
): String? {
    val count = if (tile.z in 0..source.maxZoom) 1 shl tile.z else 0
    val inGrid = tile.x in 0 until count && tile.y in 0 until count
    val area = source.bounds
    val covered =
        inGrid &&
            (area == null || phoneWorldWindTileBounds(tile).intersects(area.south, area.west, area.north, area.east))
    if (!covered) return null
    return phoneTileOverlayUrl(source.url, Tile(tile.x, tile.y, tile.z.toByte(), OVERLAY_TILE_SIZE_PX))
}

/**
 * The transparent tile overlays laid over the relief: above the base map's imagery, under the sky, the tracks, the
 * POIs and the position. A layer is kept while its overlay is off, so turning it on again shows the loaded tiles.
 */
internal class PhoneWorldWindTileOverlays(
    private val context: Context,
    private val diagnostics: PhoneWorldWindDiagnostics,
) : Closeable {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val retry = phoneWorldWindTileRetry(scope, diagnostics)
    private val layers = mutableMapOf<PhoneOverlaySource, Layer>()
    private var shown = emptyList<PhoneOverlaySource>()

    /** Puts [sources] on the map, the first one lowest, and takes the others off. The rest of the view stays. */
    fun show(
        all: LayerList,
        imagery: Layer,
        sources: List<PhoneOverlaySource>,
    ) {
        if (sources == shown) return
        shown.forEach { layers[it]?.let(all::removeLayer) }
        val lowest = all.indexOfLayer(imagery) + 1
        sources.forEachIndexed { index, source ->
            all.addLayer(lowest + index, layers.getOrPut(source) { layer(source) })
        }
        shown = sources
        WorldWind.requestRedraw()
    }

    /** Past the deepest zoom WorldWind magnifies the last level, as the 2D maps do. */
    private fun layer(source: PhoneOverlaySource): Layer =
        MercatorTiledImageLayer(
            source.id,
            MercatorTiledImageLayer
                .buildTiledSurfaceImage(tiles(source), transparent = true, maxZoom = source.maxZoom, minZoom = 0)
                .apply {
                    // Only the tiles in view are asked for, not every coarser level above them.
                    retrieveTopLevelTiles = false
                },
        ).apply { opacity = source.opacity }

    private fun tiles(source: PhoneOverlaySource) =
        object : MercatorTileFactory {
            override val contentType = "Tile overlay"

            override fun getImageSource(
                x: Int,
                y: Int,
                z: Int,
            ): ImageSource? {
                val url = phoneWorldWindOverlayTileUrl(source, PhoneWorldWindTile(z, x, y)) ?: return null
                return ImageSource.fromImageFactory(OverlayTile(url))
            }
        }

    /**
     * Being network-bound gives overlay tiles WorldWind's remote lane, so a slow service never takes the places the
     * base map loads through. They are not counted in the loading ring either, which is about terrain and base map.
     */
    private inner class OverlayTile(
        private val url: String,
    ) : ImageSource.NetworkBoundImageFactory {
        /** Nothing to look up first: the overlay client reads its own disk cache. */
        override suspend fun createCachedBitmap(): Bitmap? = null

        override suspend fun createBitmap(): Bitmap? =
            withContext(Dispatchers.IO) {
                phoneWorldWindDownloadTile(PhoneOverlayTileHttp.client(context), url, "overlay", diagnostics) {
                    retry.schedule(hashCode())
                }
            }
    }

    override fun close() {
        scope.cancel()
    }
}

/** Shows [sources] over [imagery]; switching one changes only its own layer, never the 3D view. */
@Composable
internal fun PhoneWorldWindTileOverlaysEffect(
    window: PhoneWorldWindWindow?,
    imagery: Layer?,
    sources: List<PhoneOverlaySource>,
) {
    if (window == null || imagery == null) return
    val context = LocalContext.current.applicationContext
    val overlays = remember(window) { PhoneWorldWindTileOverlays(context, window.diagnostics) }
    DisposableEffect(overlays) {
        onDispose { overlays.close() }
    }
    LaunchedEffect(overlays, imagery, sources) {
        overlays.show(window.engine.layers, imagery, sources)
    }
}
