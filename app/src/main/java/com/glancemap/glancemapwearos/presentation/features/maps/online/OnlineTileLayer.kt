package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.app.ActivityManager
import com.glancemap.glancemapwearos.core.maps.OnlineMap
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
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
    private val map: OnlineMap,
) : TileDownloadLayer(
        cache,
        mapView.model.mapViewPosition,
        onlineTileSource(map, http),
        AndroidGraphicFactory.INSTANCE,
    ) {
    private val viewTimer = OnlineViewTimer()

    override fun draw(
        view: BoundingBox,
        zoom: Byte,
        canvas: Canvas,
        topLeft: Point,
        rotation: Rotation,
    ) {
        if (DebugTelemetry.isEnabled()) recordViewProgress(view, zoom)
        if (zoom <= map.maxZoom) {
            super.draw(view, zoom, canvas, topLeft, rotation)
            return
        }
        val positions = LayerUtil.getTilePositions(view, zoom, topLeft, displayModel.tileSize)
        tileCache.setWorkingSet(positions.mapTo(mutableSetOf<Job>()) { createJob(sourceTile(it.tile)) })
        positions.forEach { drawEnlarged(it, canvas) }
        jobQueue.notifyWorkers()
    }

    private fun recordViewProgress(
        view: BoundingBox,
        zoom: Byte,
    ) {
        val jobs = LayerUtil.getTiles(view, zoom, displayModel.tileSize).map { createJob(sourceTile(it)) }.distinct()
        viewTimer.update(missingTiles = jobs.count { !tileCache.containsKey(it) })?.let { waitedMs ->
            OnlineMapDiagnostics.viewReady(map, zoom, jobs.size, waitedMs)
        }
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
        val crop = onlineTileCrop(position.tile, map.maxZoom)
        val x = position.point.x.roundToInt()
        val y = position.point.y.roundToInt()
        val size = displayModel.tileSize
        canvas.drawBitmap(bitmap, crop.left, crop.top, crop.right, crop.bottom, x, y, x + size, y + size, alpha)
        bitmap.decrementRefCount()
    }

    private fun sourceTile(tile: Tile): Tile = onlineSourceTile(tile, map.maxZoom)
}

private fun onlineTileSource(
    map: OnlineMap,
    http: OnlineTileHttp,
): OnlineTileSource =
    object : OnlineTileSource(arrayOf(map.id), 443) {
        override fun getTileUrl(tile: Tile): URL {
            val address = map.tileUrl(tile.zoomLevel.toInt(), tile.tileX, tile.tileY)
            return URL(null, address, http.streams)
        }
    }.apply {
        setProtocol("https")
        setTileSize(256)
        setZoomLevelMax(map.maxZoom.toByte())
        setParallelRequestsLimit(ONLINE_TILE_PARALLEL_REQUESTS)
    }

private class ShownMap(
    val map: OnlineMap,
    val layer: OnlineTileLayer,
    val cache: InMemoryTileCache,
)

/** Puts the online layer under everything else on [mapView], and takes it off again. */
internal class OnlineMapLayerOwner(
    private val mapView: MapView,
    private val http: OnlineTileHttp,
) {
    private var wanted: OnlineMap? = null
    private var retryScheduled = false
    private var shown: ShownMap? = null

    init {
        mapsforgeDownloadLogger.level = Level.OFF
        http.onTileMissing = { mapView.post(::scheduleRetry) }
    }

    /** Shows [map] in place of any other online map; null shows none. */
    fun show(map: OnlineMap?) {
        if (wanted == map) return
        wanted = map
        OnlineMapDiagnostics.mapShown(map)
        mapView.mutateLayers(this, ::sync)
    }

    private fun sync(layers: Layers) {
        val map = wanted
        if (shown?.map == map) return
        shown?.let { old ->
            layers.remove(old.layer)
            old.layer.onDestroy()
            old.cache.destroy()
        }
        shown =
            map?.let {
                val cache = InMemoryTileCache(tilesInMemory())
                val layer = OnlineTileLayer(mapView, cache, http, it)
                layers.add(0, layer)
                layer.start()
                ShownMap(it, layer, cache)
            }
    }

    /** Nothing redraws a map that stands still, so missing tiles need a reminder once internet may be back. */
    private fun scheduleRetry() {
        if (retryScheduled || shown == null) return
        retryScheduled = true
        mapView.postDelayed({
            retryScheduled = false
            if (mapView.hasWindowFocus()) shown?.layer?.requestRedraw()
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
