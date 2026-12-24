package com.glancemap.glancemapcompanionapp.map.mapsforge

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.glancemap.glancemapcompanionapp.map.conditions.CONDITIONS_OPACITY
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsImage
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsLayer
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsState
import com.glancemap.glancemapcompanionapp.map.conditions.conditionsOverlapMillis
import com.glancemap.glancemapcompanionapp.map.conditions.phoneConditionsHttp
import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapLayerMutationCoordinator
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlayCoverage
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneReliefOverlayLayer
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Request
import okhttp3.Response
import org.mapsforge.core.graphics.Canvas
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.Point
import org.mapsforge.core.model.Rotation
import org.mapsforge.core.model.Tile
import org.mapsforge.map.android.graphics.AndroidBitmap
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.Layer
import org.mapsforge.map.layer.TileLayer
import org.mapsforge.map.layer.labels.LabelLayer
import org.mapsforge.map.model.common.Observer
import org.mapsforge.map.util.LayerUtil
import java.io.IOException
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Rain radar, lightning, heat hotspots or snow over an offline map. Drawing only reads the tiles in memory; downloads
 * and decoding run on the HTTP client's threads and ask for a redraw, so the map never waits for them.
 */
internal class PhoneConditionsTileLayer(
    private val http: Call.Factory = phoneConditionsHttp,
) : Layer() {
    // Bitmaps are left to the garbage collector: one that is dropped may still be drawn on Mapsforge's thread.
    private val memory = PhoneConditionsTileMemory<AndroidBitmap>()
    private val calls = mutableMapOf<PhoneConditionsTileKey, Call>()

    /** Of the shown overlay; an older image that stays up is of the same one. */
    @Volatile private var maxZoom = PhoneConditionsLayer.NONE.maxZoom

    /** Returns the older image that stays up until the new one has loaded or [finishSwap] is called. */
    fun show(image: PhoneConditionsImage?): PhoneConditionsImage? {
        if (image != null) maxZoom = image.layer.maxZoom
        val previous = memory.show(image, Instant.now())
        cancelCalls { !memory.isCurrent(it) }
        requestRedraw()
        return previous
    }

    fun finishSwap() {
        memory.dropPrevious()
        requestRedraw()
    }

    fun retryFailed() {
        if (memory.retryFailed()) requestRedraw()
    }

    override fun draw(
        bounds: BoundingBox,
        zoom: Byte,
        canvas: Canvas,
        topLeft: Point,
        rotation: Rotation,
    ) {
        val size = displayModel.tileSize
        val positions =
            LayerUtil.getTilePositions(bounds, zoom, topLeft, size).map { position ->
                position.point to Tile(position.tile.tileX, position.tile.tileY, zoom, TILE_PIXELS)
            }
        val sources = positions.map { (_, tile) -> overlayParentTile(tile, maxZoom) }
        val frame = memory.frame(sources.toSet(), Instant.now())
        request(frame?.missing.orEmpty())
        if (frame == null) return
        positions.zip(sources).forEach { (position, source) ->
            val bitmap = frame.tiles[source] ?: return@forEach
            val (point, tile) = position
            val crop = overlayTileCrop(tile, source.zoomLevel.toInt())
            val x = point.x.roundToInt()
            val y = point.y.roundToInt()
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
                CONDITIONS_OPACITY,
            )
        }
    }

    /** Asks for the [missing] tiles and gives up those that left the view. */
    private fun request(missing: Set<PhoneConditionsTileKey>) {
        cancelCalls { it !in missing }
        synchronized(calls) {
            // The image may have been replaced or turned off since this frame was planned.
            missing.filter { it !in calls && memory.isCurrent(it) }.forEach { key ->
                val url = phoneTileOverlayUrl(key.image.tileUrl, key.tile)
                val call = http.newCall(Request.Builder().url(url).build())
                calls[key] = call
                call.enqueue(TileCallback(key))
            }
        }
    }

    private fun cancelCalls(unwanted: (PhoneConditionsTileKey) -> Boolean) {
        val cancelled = synchronized(calls) { calls.keys.filter(unwanted).mapNotNull(calls::remove) }
        cancelled.forEach(Call::cancel)
    }

    private inner class TileCallback(
        private val key: PhoneConditionsTileKey,
    ) : Callback {
        override fun onFailure(
            call: Call,
            e: IOException,
        ) = finish(call, bitmap = null)

        override fun onResponse(
            call: Call,
            response: Response,
        ) = finish(call, response.use(::conditionsTileBitmap))

        private fun finish(
            call: Call,
            bitmap: Bitmap?,
        ) {
            if (call.isCanceled()) return
            if (bitmap == null) memory.failed(key) else memory.loaded(key, AndroidBitmap(bitmap))
            synchronized(calls) { calls.remove(key, call) }
            requestRedraw()
        }
    }
}

/** Null for an error, also one a service sends as text with a successful status. */
private fun conditionsTileBitmap(response: Response): Bitmap? {
    if (!response.isSuccessful) return null
    val bitmap = runCatching { BitmapFactory.decodeStream(response.body.byteStream()) }.getOrNull()
    return bitmap?.takeIf { it.width == TILE_PIXELS && it.height == TILE_PIXELS }
}

/** What is fetched online and drawn over the offline map; the live overlays only over the base map. */
@Composable
internal fun PhoneMapsforgeOnlineOverlays(
    holder: PhoneOfflineMapsforgeView?,
    renderActive: Boolean,
    rendererRole: PhoneOfflineMapRendererRole,
) {
    PhoneMapsforgeTileOverlays(holder, renderActive)
    if (rendererRole == PhoneOfflineMapRendererRole.BASE) PhoneMapsforgeConditions(holder)
}

/** Shows the live overlay on the offline base map in [holder], and tells which services cover the visible part. */
@Composable
private fun PhoneMapsforgeConditions(holder: PhoneOfflineMapsforgeView?) {
    val view = holder?.getChildAt(0) as? MapView ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val image = PhoneConditionsState.image
    val owner = remember(view) { PhoneMapsforgeConditionsOwner(view) }
    DisposableEffect(owner) { onDispose(owner::dispose) }
    LaunchedEffect(view) {
        view.cameraChanges().collect {
            view.phoneMapViewportOrNull()?.let { visible ->
                PhoneConditionsState.updateView(visible)
                PhoneOverlayCoverage.updateView(visible)
            }
            delay(VIEW_CHECK_MILLIS)
        }
    }
    LaunchedEffect(owner, image) {
        val previous = owner.show(image)
        if (previous != null) {
            delay(conditionsOverlapMillis(previous, Instant.now()))
            owner.layer.finishSwap()
        }
        if (image == null) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(RETRY_MILLIS)
                owner.layer.retryFailed()
            }
        }
    }
}

private fun MapView.cameraChanges(): Flow<Unit> =
    callbackFlow {
        val observer = Observer { trySend(Unit) }
        model.mapViewPosition.addObserver(observer)
        model.mapViewDimension.addObserver(observer)
        trySend(Unit)
        awaitClose {
            model.mapViewPosition.removeObserver(observer)
            model.mapViewDimension.removeObserver(observer)
        }
    }.conflate()

private class PhoneMapsforgeConditionsOwner(
    private val view: MapView,
) {
    val layer = PhoneConditionsTileLayer()
    private var wanted = false
    private var disposed = false

    /** The image changes at once; adding or removing the layer can wait for the end of a gesture. */
    fun show(image: PhoneConditionsImage?): PhoneConditionsImage? {
        val previous = layer.show(image)
        if (wanted != (image != null) && !disposed) {
            wanted = image != null
            PhoneMapLayerMutationCoordinator.mutateLayers(view, MUTATION_KEY) { layers ->
                when {
                    !wanted || disposed -> layers.remove(layer)
                    !layers.contains(layer) -> layers.add(phoneConditionsLayerIndex(layers.getLayers()), layer)
                }
            }
        }
        return previous
    }

    fun dispose() {
        disposed = true
        layer.show(null)
        PhoneMapLayerMutationCoordinator.mutateLayersImmediately(view) { layers -> layers.remove(layer) }
    }

    private companion object {
        const val MUTATION_KEY = "phone_conditions_layer"
    }
}

/** Above the base map with its names, hillshade and slope, and above the tile overlays; under tracks and POIs. */
internal fun phoneConditionsLayerIndex(layers: List<Layer>): Int =
    layers.indexOfLast { layer ->
        layer is TileLayer<*> ||
            layer is LabelLayer ||
            layer is PhoneReliefOverlayLayer ||
            layer is PhoneMapsforgeBlankLayer
    } + 1

private const val TILE_PIXELS = 256
private const val VIEW_CHECK_MILLIS = 250L
private const val RETRY_MILLIS = 30_000L
