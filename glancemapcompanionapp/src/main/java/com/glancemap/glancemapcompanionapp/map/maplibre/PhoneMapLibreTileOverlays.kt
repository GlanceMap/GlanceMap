package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.layers.PhoneOverlaySource
import com.glancemap.glancemapcompanionapp.map.layers.PhoneTileOverlay
import com.glancemap.glancemapcompanionapp.map.layers.rememberShownPhoneOverlaySources
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

private fun PhoneOverlaySource.sourceId() = "phone-overlay-$id"

private fun PhoneOverlaySource.layerId() = "phone-overlay-$id-layer"

@Composable
internal fun SynchronizePhoneTileOverlays(runtime: MapRuntime) {
    val shown = rememberShownPhoneOverlaySources()
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, shown) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.showPhoneOverlaySources(shown)
        }
    }
}

/**
 * Leaves only the [shown] sources on the map. They stack in the given order under the lowest of the app's own
 * layers, also when one joins later because the map moved to its country.
 */
private fun Style.showPhoneOverlaySources(shown: List<PhoneOverlaySource>) {
    val all = PhoneTileOverlay.entries.flatMap { it.sources }
    all.filter { it !in shown }.forEach { source ->
        removeLayer(source.layerId())
        removeSource(source.sourceId())
    }
    var aboveId = firstPhoneAnnotationLayerId(layers.map { it.id })
    shown.asReversed().forEach { source ->
        if (getSource(source.sourceId()) == null) addSource(source.rasterSource())
        if (getLayer(source.layerId()) == null) {
            val layer =
                RasterLayer(source.layerId(), source.sourceId())
                    .withProperties(PropertyFactory.rasterOpacity(source.opacity))
            aboveId?.let { addLayerBelow(layer, it) } ?: addLayer(layer)
        }
        aboveId = source.layerId()
    }
}

private fun PhoneOverlaySource.rasterSource(): RasterSource {
    val source = this
    val tiles =
        TileSet("2.2.0", url).apply {
            attribution = source.attribution
            maxZoom = source.maxZoom.toFloat()
            source.bounds?.let {
                setBounds(it.west.toFloat(), it.south.toFloat(), it.east.toFloat(), it.north.toFloat())
            }
        }
    return RasterSource(sourceId(), tiles, 256)
}

/** The lowest of the app's own layers (names, tracks, POIs, measuring), which tile overlays stay under. */
internal fun firstPhoneAnnotationLayerId(ids: List<String>): String? {
    val prefixes = listOf("companion-", PHONE_NAMES_LAYER_PREFIX)
    return ids.firstOrNull { id -> prefixes.any(id::startsWith) }
}
