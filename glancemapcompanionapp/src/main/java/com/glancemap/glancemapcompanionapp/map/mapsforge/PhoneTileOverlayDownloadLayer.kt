package com.glancemap.glancemapcompanionapp.map.mapsforge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import com.glancemap.glancemapcompanionapp.map.conditions.phoneConditionsHttp
import com.glancemap.glancemapcompanionapp.map.layers.IN_APP_TILE_DOMAIN
import com.glancemap.glancemapcompanionapp.map.layers.PHONE_TILE_OVERLAY_BBOX
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapBox
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlaySource
import com.glancemap.glancemapcompanionapp.map.layers.rememberShownPhoneOverlaySources
import okhttp3.Request
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layers
import org.mapsforge.map.layer.cache.InMemoryTileCache
import org.mapsforge.map.layer.download.TileDownloadLayer
import org.mapsforge.map.layer.download.tilesource.OnlineTileSource
import org.mapsforge.map.layer.queue.Job
import org.mapsforge.map.util.LayerUtil
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.util.Locale
import kotlin.math.roundToInt

private const val WEB_MERCATOR_HALF_WORLD = 20_037_508.342789244

/** One overlay source over the offline map; beyond its deepest level its tiles are enlarged. */
internal class PhoneTileOverlayDownloadLayer(
    mapView: MapView,
    cache: InMemoryTileCache,
    private val source: PhoneOverlaySource,
) : TileDownloadLayer(
        cache,
        mapView.model.mapViewPosition,
        phoneTileOverlaySource(source),
        AndroidGraphicFactory.INSTANCE,
    ) {
    init {
        alpha = source.opacity
    }

    override fun draw(
        view: BoundingBox,
        zoom: Byte,
        canvas: Canvas,
        topLeft: Point,
        rotation: Rotation,
    ) {
        val bounds = overlayPartInView(view, source.bounds) ?: return
        val maxZoom = source.maxZoom
        if (zoom <= maxZoom) {
            super.draw(bounds, zoom, canvas, topLeft, rotation)
            return
        }
        val positions = LayerUtil.getTilePositions(bounds, zoom, topLeft, displayModel.tileSize)
        val parentJobs = positions.map { createJob(overlayParentTile(it.tile, maxZoom)) }
        tileCache.setWorkingSet(parentJobs.mapTo(mutableSetOf<Job>()) { it })
        positions.zip(parentJobs).forEach { (position, job) ->
            val bitmap = tileCache.getImmediately(job)
            if (bitmap == null) {
                if (!tileCache.containsKey(job)) jobQueue.add(job)
            } else {
                val crop = overlayTileCrop(position.tile, maxZoom)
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

/** The part of [view] that a service with data in [area] is asked for; null when that is none of it. */
internal fun overlayPartInView(
    view: BoundingBox,
    area: PhoneMapBox?,
): BoundingBox? {
    if (area == null) return view
    val south = maxOf(view.minLatitude, area.south)
    val north = minOf(view.maxLatitude, area.north)
    val west = maxOf(view.minLongitude, area.west)
    val east = minOf(view.maxLongitude, area.east)
    return if (south <= north && west <= east) BoundingBox(south, west, north, east) else null
}

/** The tile to download for [tile]: itself, or the one over it at [maxZoom]. */
internal fun overlayParentTile(
    tile: Tile,
    maxZoom: Int,
): Tile {
    val shift = (tile.zoomLevel - maxZoom).coerceAtLeast(0)
    return Tile(tile.tileX shr shift, tile.tileY shr shift, (tile.zoomLevel - shift).toByte(), tile.tileSize)
}

internal data class OverlayTileCrop(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

internal fun overlayTileCrop(
    tile: Tile,
    maxZoom: Int,
): OverlayTileCrop {
    val scale = 1 shl (tile.zoomLevel - maxZoom)
    val left = (tile.tileX % scale) * tile.tileSize / scale
    val top = (tile.tileY % scale) * tile.tileSize / scale
    val right = maxOf(left + 1, ((tile.tileX % scale) + 1) * tile.tileSize / scale)
    val bottom = maxOf(top + 1, ((tile.tileY % scale) + 1) * tile.tileSize / scale)
    return OverlayTileCrop(left, top, right, bottom)
}

/** The overlay's URL for [tile]: XYZ placeholders, or the tile's Web Mercator box for a WMS request. */
internal fun phoneTileOverlayUrl(
    template: String,
    tile: Tile,
): String {
    val span = 2 * WEB_MERCATOR_HALF_WORLD / (1 shl tile.zoomLevel.toInt())
    val west = -WEB_MERCATOR_HALF_WORLD + tile.tileX * span
    val north = WEB_MERCATOR_HALF_WORLD - tile.tileY * span
    val box = String.format(Locale.ROOT, "%.3f,%.3f,%.3f,%.3f", west, north - span, west + span, north)
    return template
        .replace("{z}", tile.zoomLevel.toString())
        .replace("{x}", tile.tileX.toString())
        .replace("{y}", tile.tileY.toString())
        .replace(PHONE_TILE_OVERLAY_BBOX, box)
}

internal fun phoneTileOverlaySource(source: PhoneOverlaySource): OnlineTileSource {
    val host = URI(source.url.substringBefore('?').substringBefore('{')).host
    return object : OnlineTileSource(arrayOf(host), 443) {
        override fun getTileUrl(tile: Tile): URL {
            val url = phoneTileOverlayUrl(source.url, tile)
            return if (host.endsWith(IN_APP_TILE_DOMAIN)) URL(null, url, InAppTiles) else URI(url).toURL()
        }
    }.apply {
        setProtocol("https")
        setTileSize(256)
        setZoomLevelMax(source.maxZoom.toByte())
        setAlpha(true)
        userAgent = "GlanceMapCompanion/1"
    }
}

/** Mapsforge reads tiles from a [URL]; this one hands those the app draws itself to the client that answers them. */
private object InAppTiles : URLStreamHandler() {
    override fun openConnection(url: URL): URLConnection =
        object : URLConnection(url) {
            override fun connect() = Unit

            override fun getInputStream(): InputStream {
                val response = phoneConditionsHttp.newCall(Request.Builder().url(url).build()).execute()
                if (!response.isSuccessful) response.use { throw IOException("Tile unavailable: ${it.code}") }
                return response.body.byteStream()
            }
        }
}

@Composable
internal fun PhoneMapsforgeTileOverlays(
    holder: PhoneOfflineMapsforgeView?,
    active: Boolean,
) {
    val shown = rememberShownPhoneOverlaySources()
    val owner =
        remember(holder) {
            (holder?.getChildAt(0) as? MapView)?.let(::PhoneMapsforgeTileOverlayOwner)
        }
    SideEffect { owner?.show(if (active) shown else emptyList()) }
    DisposableEffect(owner) {
        onDispose { owner?.dispose() }
    }
}

private class PhoneMapsforgeTileOverlayOwner(
    private val view: MapView,
) {
    private var shown: List<PhoneOverlaySource> = emptyList()
    private var disposed = false
    private val layers = mutableMapOf<PhoneOverlaySource, Pair<PhoneTileOverlayDownloadLayer, InMemoryTileCache>>()

    fun show(sources: List<PhoneOverlaySource>) {
        if (disposed || shown == sources) return
        shown = sources
        PhoneMapLayerMutationCoordinator.mutateLayers(view, MUTATION_KEY) { mapLayers ->
            if (!disposed) {
                (layers.keys - sources.toSet()).forEach { removeLayer(mapLayers, it) }
                sources.forEachIndexed { index, source ->
                    if (source !in layers) {
                        val cache = InMemoryTileCache(64)
                        val layer = PhoneTileOverlayDownloadLayer(view, cache, source)
                        layers[source] = layer to cache
                        // Just above the base map, in drawing order, under tracks and POIs.
                        mapLayers.add((1 + index).coerceAtMost(mapLayers.size()), layer)
                        layer.start()
                    }
                }
            }
        }
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(view) { mapLayers ->
            layers.keys.toList().forEach { removeLayer(mapLayers, it) }
        }
    }

    private fun removeLayer(
        mapLayers: Layers,
        source: PhoneOverlaySource,
    ) {
        val (layer, cache) = layers.remove(source) ?: return
        mapLayers.remove(layer)
        layer.onDestroy()
        cache.destroy()
    }

    private companion object {
        const val MUTATION_KEY = "phone_tile_overlay_layers"
    }
}
