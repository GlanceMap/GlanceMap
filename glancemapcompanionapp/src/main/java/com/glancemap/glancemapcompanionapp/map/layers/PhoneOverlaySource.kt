package com.glancemap.glancemapcompanionapp.map.layers

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport

/**
 * One service whose tiles an overlay shows; see [PhoneTileOverlay]. [url] is an XYZ template or a WMS request for
 * [PHONE_TILE_OVERLAY_BBOX]. [maxZoom] is the deepest level the service draws; closer in, its tiles are enlarged.
 */
internal data class PhoneOverlaySource(
    /** Names the source on the map and in the credits' order; unique among all overlays. */
    val id: String,
    val url: String,
    val attribution: String,
    val maxZoom: Int = 18,
    val opacity: Float = 1f,
    /** Where a national service has data, as coarse boxes that cover its country; empty for the whole world. */
    val areas: List<PhoneMapBox> = emptyList(),
) {
    /** The box around every area, outside which no tile is requested. */
    val bounds: PhoneMapBox? =
        areas.takeIf { it.isNotEmpty() }?.let { boxes ->
            PhoneMapBox(
                south = boxes.minOf { it.south },
                north = boxes.maxOf { it.north },
                west = boxes.minOf { it.west },
                east = boxes.maxOf { it.east },
            )
        }
}

/** Ends the host names of tiles that the app draws itself: `.invalid` never resolves, so none leaves the phone. */
internal const val IN_APP_TILE_DOMAIN = ".glancemap.invalid"

/** A part of the map in degrees that does not cross the date line. */
internal data class PhoneMapBox(
    val south: Double,
    val north: Double,
    val west: Double,
    val east: Double,
) {
    fun touches(view: PhoneMapViewport): Boolean {
        // A map dragged across the date line reports longitudes past 180 degrees.
        val inLongitude = listOf(-360.0, 0.0, 360.0).any { view.minLon + it <= east && view.maxLon + it >= west }
        return inLongitude && view.minLat <= north && view.maxLat >= south
    }
}

/** Which national services cover the visible map. Until the first map has reported its view, none does. */
internal object PhoneOverlayCoverage {
    private var inView by mutableStateOf<Set<String>>(emptySet())

    fun updateView(view: PhoneMapViewport) {
        val national = PhoneTileOverlay.entries.flatMap { it.sources }.filter { it.areas.isNotEmpty() }
        inView = national.filter { source -> source.areas.any { it.touches(view) } }.map { it.id }.toSet()
    }

    fun covers(source: PhoneOverlaySource): Boolean = source.areas.isEmpty() || source.id in inView
}
