package com.glancemap.glancemapcompanionapp.map.conditions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlayCoverage
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID
import com.glancemap.glancemapcompanionapp.map.poi.ObservePoiViewport
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import java.time.Duration
import java.time.Instant
import kotlin.coroutines.resume

@Composable
internal fun SynchronizePhoneConditions(runtime: MapRuntime) {
    val image = PhoneConditionsState.image
    val currentRuntime by rememberUpdatedState(runtime)
    val shown = remember { ShownConditions() }
    ObservePoiViewport(runtime, isVisible = true) { view ->
        PhoneConditionsState.updateView(view)
        PhoneOverlayCoverage.updateView(view)
    }
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, image) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, mapView, style ->
            if (!isActive || image != PhoneConditionsState.image) return@withCurrentLoadedStyle
            runCatching {
                val previous = conditionsImageToKeep(shown.image, image, Instant.now())
                style.placeConditions(image, previous)
                if (previous == null) {
                    shown.image = image
                } else {
                    launch {
                        withTimeoutOrNull(conditionsOverlapMillis(previous, Instant.now())) { mapView.awaitIdle() }
                        runCatching { style.placeConditions(image, previous = null) }
                        shown.image = image
                    }
                }
            }.onFailure { PhoneConditionsState.show(null, lastRequestFailed = true) }
        }
    }
}

private class ShownConditions {
    var image: PhoneConditionsImage? = null
}

/** The image to leave up while [next] loads: the same overlay, and not yet too old. */
internal fun conditionsImageToKeep(
    shown: PhoneConditionsImage?,
    next: PhoneConditionsImage?,
    now: Instant,
): PhoneConditionsImage? =
    shown?.takeIf {
        it != next && it.layer == next?.layer && it.region == next.region && now.isBefore(it.expiresAt)
    }

/** A followed map may never be idle, so the old image goes after [MAX_OVERLAP_MILLIS] or when it is too old. */
internal fun conditionsOverlapMillis(
    previous: PhoneConditionsImage,
    now: Instant,
): Long = Duration.between(now, previous.expiresAt).toMillis().coerceIn(0L, MAX_OVERLAP_MILLIS)

/** Leaves only [image] on the map, and [previous] until the tiles of the new image are there. */
private fun Style.placeConditions(
    image: PhoneConditionsImage?,
    previous: PhoneConditionsImage?,
) {
    val wanted = listOfNotNull(image?.mapId, previous?.mapId)
    layers.map { it.id }.filter { it.startsWith(CONDITIONS_PREFIX) && it !in wanted }.forEach {
        removeLayer(it)
        removeSource(it)
    }
    // MapLibre loads no tiles for a layer that is fully transparent.
    val opacity = if (previous == null) CONDITIONS_OPACITY else LOADING_OPACITY
    val placed = image?.let { getLayer(it.mapId) }
    when {
        placed != null -> placed.setProperties(rasterOpacity(opacity))
        image != null -> addConditions(image, opacity)
    }
}

private fun Style.addConditions(
    image: PhoneConditionsImage,
    opacity: Float,
) {
    val tiles =
        TileSet("2.2.0", image.tileUrl).apply {
            maxZoom = CONDITIONS_MAX_ZOOM.toFloat()
            attribution = phoneConditionsAttribution(image)
        }
    addSource(RasterSource(image.mapId, tiles, 256))
    val layer = RasterLayer(image.mapId, image.mapId).withProperties(rasterOpacity(opacity))
    val above = conditionsLayerAbove(layers.map { it.id to (it is SymbolLayer) })
    when {
        getLayer(PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID) != null ->
            addLayerAbove(layer, PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID)
        above != null -> addLayerBelow(layer, above)
        else -> addLayer(layer)
    }
}

/**
 * The layer to stay under, from ids in drawing order and whether each draws labels: the lowest label, tile overlay
 * or layer of the app. A raster MBTiles map has no labels of its own, so the app's lines must count too.
 */
internal fun conditionsLayerAbove(layers: List<Pair<String, Boolean>>): String? {
    val ownPrefixes = listOf("companion-", "phone-overlay-", "mapbox-location-")
    return layers.firstOrNull { (id, isLabel) -> isLabel || ownPrefixes.any(id::startsWith) }?.first
}

private val PhoneConditionsImage.mapId: String
    get() = "$CONDITIONS_PREFIX${layer.name}-${region?.name}-${frame ?: day}"

private suspend fun MapView.awaitIdle() =
    suspendCancellableCoroutine { continuation ->
        val listener =
            object : MapView.OnDidBecomeIdleListener {
                override fun onDidBecomeIdle() {
                    removeOnDidBecomeIdleListener(this)
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        addOnDidBecomeIdleListener(listener)
        continuation.invokeOnCancellation { removeOnDidBecomeIdleListener(listener) }
    }

private const val CONDITIONS_PREFIX = "phone-live-conditions-"
internal const val CONDITIONS_OPACITY = 0.7f

/** Closer in, the tiles are enlarged: neither source is finer. */
internal const val CONDITIONS_MAX_ZOOM = 9
private const val LOADING_OPACITY = 0.01f
private const val MAX_OVERLAP_MILLIS = 10_000L
