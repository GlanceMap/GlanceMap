package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapViewport

/** The areas with a rain radar service, as the box around what each one publishes. */
internal enum class PhoneRadarRegion(
    private val latitudes: ClosedFloatingPointRange<Double>,
    private val longitudes: ClosedFloatingPointRange<Double>,
) {
    /** NOAA / NWS, the mainland US. */
    US(20.0..55.0, -130.0..-60.0),

    /** EUMETNET OPERA; many countries, but not all, share their radars. */
    EUROPE(31.7..74.0, -39.6..57.9),
    ;

    private fun touches(view: PhoneMapViewport): Boolean {
        // A map dragged across the date line reports longitudes past 180 degrees.
        val east =
            listOf(-360.0, 0.0, 360.0).any {
                view.minLon + it <= longitudes.endInclusive && view.maxLon + it >= longitudes.start
            }
        return east && view.minLat <= latitudes.endInclusive && view.maxLat >= latitudes.start
    }

    companion object {
        /** The region to show for [view]; when both are in view, the one nearer its middle. Null outside both. */
        fun of(view: PhoneMapViewport): PhoneRadarRegion? {
            val middle = Math.floorMod(((view.minLon + view.maxLon) / 2.0 + 180.0).toLong(), 360L) - 180L
            val nearest = if (middle < ATLANTIC_LONGITUDE) listOf(US, EUROPE) else listOf(EUROPE, US)
            return nearest.firstOrNull { it.touches(view) }
        }
    }
}

private const val ATLANTIC_LONGITUDE = -50L
