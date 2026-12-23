package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.layers.PhoneMapBox
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport

/** The areas with a rain radar service, as the box around what each one publishes. */
internal enum class PhoneRadarRegion(
    private val area: PhoneMapBox,
) {
    /** NOAA / NWS, the mainland US. */
    US(PhoneMapBox(south = 20.0, north = 55.0, west = -130.0, east = -60.0)),

    /** EUMETNET OPERA; many countries, but not all, share their radars. */
    EUROPE(PhoneMapBox(south = 31.7, north = 74.0, west = -39.6, east = 57.9)),
    ;

    companion object {
        /** The region to show for [view]; when both are in view, the one nearer its middle. Null outside both. */
        fun of(view: PhoneMapViewport): PhoneRadarRegion? {
            val middle = Math.floorMod(((view.minLon + view.maxLon) / 2.0 + 180.0).toLong(), 360L) - 180L
            val nearest = if (middle < ATLANTIC_LONGITUDE) listOf(US, EUROPE) else listOf(EUROPE, US)
            return nearest.firstOrNull { it.area.touches(view) }
        }
    }
}

private const val ATLANTIC_LONGITUDE = -50L
