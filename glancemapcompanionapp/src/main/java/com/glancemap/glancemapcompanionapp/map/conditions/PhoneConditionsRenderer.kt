package com.glancemap.glancemapcompanionapp.map.conditions

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID
import org.maplibre.android.style.layers.PropertyFactory.rasterOpacity
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet

private const val CONDITIONS_SOURCE = "phone-live-conditions-source"
private const val CONDITIONS_LAYER = "phone-live-conditions-layer"

@Composable
internal fun SynchronizePhoneConditions(runtime: MapRuntime) {
    val url = PhoneConditionsState.tileUrl
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, url) {
        if (url == null) {
            val map = runtime.map
            map?.getStyle { style ->
                val current = runtime.isCurrentIn(currentRuntime) && runtime.mapView?.isDestroyed == false
                if (current && PhoneConditionsState.tileUrl == null && map.style === style) {
                    runCatching {
                        style.removeLayer(CONDITIONS_LAYER)
                        style.removeSource(CONDITIONS_SOURCE)
                    }.onFailure { PhoneConditionsState.tileUrl = null }
                }
            }
            return@LaunchedEffect
        }
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            if (url != PhoneConditionsState.tileUrl) return@withCurrentLoadedStyle
            runCatching {
                style.removeLayer(CONDITIONS_LAYER)
                style.removeSource(CONDITIONS_SOURCE)
                val tiles =
                    TileSet("2.2.0", url).apply {
                        maxZoom = 9f
                        attribution = phoneConditionsTileAttribution(url)
                    }
                style.addSource(RasterSource(CONDITIONS_SOURCE, tiles, 256))
                val layer = RasterLayer(CONDITIONS_LAYER, CONDITIONS_SOURCE).withProperties(rasterOpacity(0.7f))
                val firstLabel = style.layers.firstOrNull { it is SymbolLayer }
                when {
                    style.getLayer(PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID) != null ->
                        style.addLayerAbove(layer, PHONE_MAPLIBRE_ONLINE_RASTER_LAYER_ID)
                    firstLabel != null -> style.addLayerBelow(layer, firstLabel.id)
                    else -> style.addLayer(layer)
                }
            }.onFailure { PhoneConditionsState.tileUrl = null }
        }
    }
}
