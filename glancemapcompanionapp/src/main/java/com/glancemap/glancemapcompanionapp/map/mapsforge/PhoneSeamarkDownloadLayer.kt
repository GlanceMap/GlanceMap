package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneSeamarkPreference
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.download.tilesource.OnlineTileSource
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.util.LayerUtil
import kotlin.math.roundToInt

private const val SEAMARK_MAX_ZOOM = 18

internal class PhoneSeamarkDownloadLayer(
    mapView: MapView,
    cache: InMemoryTileCache,
) : TileDownloadLayer(
        cache,
        mapView.model.mapViewPosition,
        phoneSeamarkTileSource(),
        AndroidGraphicFactory.INSTANCE,
    ) {
    override fun draw(
        bounds: BoundingBox,
        zoom: Byte,
        canvas: Canvas,
        topLeft: Point,
        rotation: Rotation,
    ) {
        if (zoom <= SEAMARK_MAX_ZOOM) {
            super.draw(bounds, zoom, canvas, topLeft, rotation)
            return
        }
        val positions = LayerUtil.getTilePositions(bounds, zoom, topLeft, displayModel.tileSize)
        val parentJobs = positions.map { createJob(seamarkParentTile(it.tile)) }
        tileCache.setWorkingSet(parentJobs.mapTo(mutableSetOf<Job>()) { it })
        positions.zip(parentJobs).forEach { (position, job) ->
            val bitmap = tileCache.getImmediately(job)
            if (bitmap == null) {
                if (!tileCache.containsKey(job)) jobQueue.add(job)
            } else {
                val crop = seamarkTileCrop(position.tile)
                val x = position.point.x.roundToInt()
                val y = position.point.y.roundToInt()
                val size = displayModel.tileSize
                canvas.drawBitmap(
                    bitmap,
                    crop.left,
                    crop.top,
                    crop.right,
                    crop.bottom,
                    x,
                    y,
                    x + size,
                    y + size,
                    alpha,
                )
                bitmap.decrementRefCount()
            }
        }
        jobQueue.notifyWorkers()
    }
}

private fun seamarkParentTile(tile: Tile): Tile {
    val shift = (tile.zoomLevel - SEAMARK_MAX_ZOOM).coerceAtLeast(0)
    return Tile(tile.tileX shr shift, tile.tileY shr shift, SEAMARK_MAX_ZOOM.toByte(), tile.tileSize)
}

internal data class SeamarkTileCrop(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

internal fun seamarkTileCrop(tile: Tile): SeamarkTileCrop {
    val scale = 1 shl (tile.zoomLevel - SEAMARK_MAX_ZOOM)
    val left = (tile.tileX % scale) * tile.tileSize / scale
    val top = (tile.tileY % scale) * tile.tileSize / scale
    val right = maxOf(left + 1, ((tile.tileX % scale) + 1) * tile.tileSize / scale)
    val bottom = maxOf(top + 1, ((tile.tileY % scale) + 1) * tile.tileSize / scale)
    return SeamarkTileCrop(left, top, right, bottom)
}

internal fun phoneSeamarkTileSource(): OnlineTileSource =
    OnlineTileSource(arrayOf("tiles.openseamap.org"), 443).apply {
        setProtocol("https")
        setBaseUrl("/seamark/")
        setExtension("png")
        setTileSize(256)
        setZoomLevelMax(SEAMARK_MAX_ZOOM.toByte())
        setAlpha(true)
        userAgent = "GlanceMapCompanion/1"
    }

@Composable
internal fun PhoneMapsforgeSeamarks(
    holder: PhoneOfflineMapsforgeView?,
    active: Boolean,
) {
    val enabled = rememberPhoneSeamarkPreference().enabled
    val owner =
        remember(holder) {
            (holder?.getChildAt(0) as? MapView)?.let(::PhoneMapsforgeSeamarkOwner)
        }
    SideEffect { owner?.setVisible(enabled && active) }
    DisposableEffect(owner) {
        onDispose { owner?.dispose() }
    }
}

private class PhoneMapsforgeSeamarkOwner(
    private val view: MapView,
) {
    private var visible = false
    private var disposed = false
    private var layer: PhoneSeamarkDownloadLayer? = null
    private var cache: InMemoryTileCache? = null

    fun setVisible(value: Boolean) {
        if (disposed || visible == value) return
        visible = value
        PhoneMapLayerMutationCoordinator.mutateLayers(view, MUTATION_KEY) { layers ->
            if (!disposed) {
                if (visible && layer == null) {
                    val nextCache = InMemoryTileCache(64)
                    val nextLayer = PhoneSeamarkDownloadLayer(view, nextCache)
                    cache = nextCache
                    layer = nextLayer
                    layers.add(1.coerceAtMost(layers.size()), nextLayer)
                    nextLayer.start()
                } else if (!visible) {
                    removeLayer(layers)
                }
            }
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(view, ::removeLayer)
    }

    private fun removeLayer(layers: org.mapsforge.map.layer.Layers) {
        layer?.let {
            layers.remove(it)
            it.onDestroy()
        }
        layer = null
        cache?.destroy()
        cache = null
    }

    private companion object {
        const val MUTATION_KEY = "phone_seamark_layer"
    }
}
