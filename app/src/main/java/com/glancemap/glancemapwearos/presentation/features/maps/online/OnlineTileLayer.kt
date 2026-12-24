package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.app.ActivityManager
import com.glancemap.glancemapwearos.presentation.features.maps.computeTileCacheConfig
import com.glancemap.glancemapwearos.presentation.features.maps.mutateLayers
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.TilePosition
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.download.tilesource.OnlineTileSource
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.util.LayerUtil
import java.net.URL
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.roundToInt

private const val ONLINE_TILE_BYTES_PER_PIXEL = 2
private const val ONLINE_TILE_PARALLEL_REQUESTS = 4

// Mapsforge writes a stack trace for each failed tile. Without internet that is several at every redraw.
private val mapsforgeDownloadLogger = Logger.getLogger("org.mapsforge.map.layer.download.TileDownloadThread")

/** The online map drawn as the base layer; beyond the server's deepest zoom its tiles are enlarged. */
internal class OnlineTileLayer(
    mapView: MapView,
    cache: InMemoryTileCache,
    http: OnlineTileHttp,
) : TileDownloadLayer(
        cache,
        mapView.model.mapViewPosition,
        openTopoMapSource(http),
        AndroidGraphicFactory.INSTANCE,
    ) {
    override fun draw(
        view: BoundingBox,
        zoom: Byte,
        canvas: Canvas,
        topLeft: Point,
        rotation: Rotation,
    ) {
        if (zoom <= OPEN_TOPO_MAP_MAX_ZOOM) {
            super.draw(view, zoom, canvas, topLeft, rotation)
            return
        }
        val positions = LayerUtil.getTilePositions(view, zoom, topLeft, displayModel.tileSize)
        tileCache.setWorkingSet(positions.mapTo(mutableSetOf<Job>()) { createJob(sourceTile(it.tile)) })
        positions.forEach { drawEnlarged(it, canvas) }
        jobQueue.notifyWorkers()
    }

    private fun drawEnlarged(
        position: TilePosition,
        canvas: Canvas,
    ) {
        val job = createJob(sourceTile(position.tile))
        val bitmap = tileCache.getImmediately(job)
        if (bitmap == null) {
            if (!tileCache.containsKey(job)) jobQueue.add(job)
            return
        }
        val crop = onlineTileCrop(position.tile, OPEN_TOPO_MAP_MAX_ZOOM)
        val x = position.point.x.roundToInt()
        val y = position.point.y.roundToInt()
        val size = displayModel.tileSize
        canvas.drawBitmap(bitmap, crop.left, crop.top, crop.right, crop.bottom, x, y, x + size, y + size, alpha)
        bitmap.decrementRefCount()
    }

    private fun sourceTile(tile: Tile): Tile = onlineSourceTile(tile, OPEN_TOPO_MAP_MAX_ZOOM)

    /** How many of the tiles in [view] are ready to draw, out of all of them. */
    fun readyTiles(
        view: BoundingBox,
        zoom: Byte,
    ): Pair<Int, Int> {
        val jobs = LayerUtil.getTiles(view, zoom, displayModel.tileSize).map { createJob(sourceTile(it)) }.distinct()
        return jobs.count(tileCache::containsKey) to jobs.size
    }
}

private fun openTopoMapSource(http: OnlineTileHttp): OnlineTileSource =
    object : OnlineTileSource(arrayOf("a.tile.opentopomap.org"), 443) {
        override fun getTileUrl(tile: Tile): URL = URL(null, openTopoMapTileUrl(tile), http.streams)
    }.apply {
        setProtocol("https")
        setTileSize(256)
        setZoomLevelMax(OPEN_TOPO_MAP_MAX_ZOOM.toByte())
        setParallelRequestsLimit(ONLINE_TILE_PARALLEL_REQUESTS)
    }

/** Puts the online layer under everything else on [mapView], and takes it off again. */
internal class OnlineMapLayerOwner(
    private val mapView: MapView,
    private val http: OnlineTileHttp,
) {
    private var wanted = false
    private var retryScheduled = false
    private var shown: Pair<OnlineTileLayer, InMemoryTileCache>? = null

    init {
        mapsforgeDownloadLogger.level = Level.OFF
        http.onTileMissing = { mapView.post(::scheduleRetry) }
    }

    fun show(visible: Boolean) {
        if (wanted == visible) return
        wanted = visible
        mapView.mutateLayers(this, ::sync)
    }

    /** How many of the tiles on screen are ready to draw, out of all of them. */
    fun readyTiles(): Pair<Int, Int> {
        val (layer, _) = shown ?: return 0 to 0
        return layer.readyTiles(mapView.boundingBox, mapView.model.mapViewPosition.zoomLevel)
    }

    private fun sync(layers: Layers) {
        val current = shown
        if (wanted && current == null) {
            val cache = InMemoryTileCache(tilesInMemory())
            val layer = OnlineTileLayer(mapView, cache, http)
            shown = layer to cache
            layers.add(0, layer)
            layer.start()
        } else if (!wanted && current != null) {
            val (layer, cache) = current
            shown = null
            layers.remove(layer)
            layer.onDestroy()
            cache.destroy()
        }
    }

    /** Nothing redraws a map that stands still, so missing tiles need a reminder once internet may be back. */
    private fun scheduleRetry() {
        if (retryScheduled || shown == null) return
        retryScheduled = true
        mapView.postDelayed({
            retryScheduled = false
            if (mapView.hasWindowFocus()) shown?.first?.requestRedraw()
        }, ONLINE_TILE_RETRY_MS)
    }

    private fun tilesInMemory(): Int =
        computeTileCacheConfig(
            tileSize = mapView.model.displayModel.tileSize,
            bytesPerPixel = ONLINE_TILE_BYTES_PER_PIXEL,
            maxHeapBytes = Runtime.getRuntime().maxMemory(),
            memoryClassMb = mapView.context.getSystemService(ActivityManager::class.java)?.memoryClass ?: 0,
        ).firstLevelTiles
}
