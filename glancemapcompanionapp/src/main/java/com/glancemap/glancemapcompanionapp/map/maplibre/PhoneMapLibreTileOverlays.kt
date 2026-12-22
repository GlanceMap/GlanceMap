package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.layers.PhoneTileOverlay
import com.glancemap.glancemapcompanionapp.map.layers.rememberEnabledPhoneTileOverlays
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

private fun PhoneTileOverlay.sourceId() = "phone-overlay-$id"

private fun PhoneTileOverlay.layerId() = "phone-overlay-$id-layer"

@Composable
internal fun SynchronizePhoneTileOverlays(runtime: MapRuntime) {
    val enabled = rememberEnabledPhoneTileOverlays()
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, enabled) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            PhoneTileOverlay.entries.forEach { overlay -> style.setPhoneTileOverlay(overlay, overlay in enabled) }
        }
    }
}

/**
 * Each overlay goes under the lowest of the app's own layers; after a style load they stack in
 * [PhoneTileOverlay] order.
 */
private fun Style.setPhoneTileOverlay(
    overlay: PhoneTileOverlay,
    enabled: Boolean,
) {
    if (!enabled) {
        removeLayer(overlay.layerId())
        removeSource(overlay.sourceId())
        return
    }
    if (getSource(overlay.sourceId()) == null) {
        val tiles =
            TileSet("2.2.0", overlay.tileUrl).apply {
                attribution = overlay.attribution
                maxZoom = overlay.maxZoom.toFloat()
                overlay.bounds?.let { setBounds(it[0].toFloat(), it[1].toFloat(), it[2].toFloat(), it[3].toFloat()) }
            }
        addSource(RasterSource(overlay.sourceId(), tiles, 256))
    }
    if (getLayer(overlay.layerId()) == null) {
        val layer =
            RasterLayer(overlay.layerId(), overlay.sourceId())
                .withProperties(PropertyFactory.rasterOpacity(overlay.opacity))
        val firstOverlayId = firstPhoneAnnotationLayerId(layers.map { it.id })
        if (firstOverlayId == null) addLayer(layer) else addLayerBelow(layer, firstOverlayId)
    }
}

/** The lowest of the app's own layers (names, tracks, POIs, measuring), which tile overlays stay under. */
internal fun firstPhoneAnnotationLayerId(ids: List<String>): String? {
    val prefixes = listOf("companion-", PHONE_NAMES_LAYER_PREFIX)
    return ids.firstOrNull { id -> prefixes.any(id::startsWith) }
}
