package com.glancemap.glancemapcompanionapp.map.maplibre

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.layers.PHONE_SEAMARK_ATTRIBUTION
import com.glancemap.glancemapcompanionapp.map.layers.PHONE_SEAMARK_TILE_URL
import com.glancemap.glancemapcompanionapp.map.layers.rememberPhoneSeamarkPreference
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

private const val SEAMARK_SOURCE = "phone-seamarks"
private const val SEAMARK_LAYER = "phone-seamarks-layer"

@Composable
internal fun SynchronizePhoneSeamarks(runtime: MapRuntime) {
    val enabled = rememberPhoneSeamarkPreference().enabled
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, enabled) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.setPhoneSeamarks(enabled)
        }
    }
}

private fun Style.setPhoneSeamarks(enabled: Boolean) {
    if (!enabled) {
        removeLayer(SEAMARK_LAYER)
        removeSource(SEAMARK_SOURCE)
        return
    }
    if (getSource(SEAMARK_SOURCE) == null) {
        val tiles =
            TileSet("2.2.0", PHONE_SEAMARK_TILE_URL).apply {
                attribution = PHONE_SEAMARK_ATTRIBUTION
                maxZoom = 18f
            }
        addSource(RasterSource(SEAMARK_SOURCE, tiles, 256))
    }
    if (getLayer(SEAMARK_LAYER) == null) {
        val layer = RasterLayer(SEAMARK_LAYER, SEAMARK_SOURCE)
        val firstOverlayId = firstPhoneAnnotationLayerId(layers.map { it.id })
        if (firstOverlayId == null) addLayer(layer) else addLayerBelow(layer, firstOverlayId)
    }
}

/** The lowest of the app's own layers (tracks, POIs, measuring), which sea marks stay under. */
internal fun firstPhoneAnnotationLayerId(ids: List<String>): String? = ids.firstOrNull { it.startsWith("companion-") }
