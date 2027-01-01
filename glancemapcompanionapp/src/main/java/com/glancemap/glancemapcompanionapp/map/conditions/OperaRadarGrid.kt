package com.glancemap.glancemapcompanionapp.map.conditions

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/**
 * The grid of the European radar composite: an equal-area map (LAEA, WGS 84) centred on 55° N 10° E, whose metres
 * count from the grid's north-west corner to the east and to the south.
 */
internal object OperaRadarGrid {
    const val WIDTH_METERS = 3_800_000.0
    const val HEIGHT_METERS = 4_400_000.0
    private const val CORNER_EAST = 1_950_000.0
    private const val CORNER_NORTH = 2_100_000.0
    private const val AXIS = 6_378_137.0
    private const val FLATTENING = 1.0 / 298.257223563
    private const val E2 = FLATTENING * (2.0 - FLATTENING)
    private val e = sqrt(E2)
    private val centerLatitude = Math.toRadians(55.0)
    private val centerLongitude = Math.toRadians(10.0)
    private val poleArea = area(PI / 2.0)
    private val radius = AXIS * sqrt(poleArea / 2.0)
    private val centerBeta = beta(centerLatitude)
    private val stretch =
        AXIS * cos(centerLatitude) / sqrt(1.0 - E2 * sin(centerLatitude) * sin(centerLatitude)) /
            (radius * cos(centerBeta))

    fun contains(
        east: Double,
        south: Double,
    ): Boolean = east >= 0.0 && east < WIDTH_METERS && south >= 0.0 && south < HEIGHT_METERS

    /** One line of constant latitude, so a tile row does its trigonometry once. */
    class Parallel(
        latitude: Double,
    ) {
        private val sinBeta = sin(beta(latitude))
        private val cosBeta = cos(beta(latitude))

        /** Metres east and south of the corner at [meridian]. */
        fun at(meridian: Meridian): Pair<Double, Double> = east(meridian) to south(meridian)

        fun east(meridian: Meridian): Double = CORNER_EAST + scale(meridian) * stretch * cosBeta * meridian.sine

        fun south(meridian: Meridian): Double {
            val north = cos(centerBeta) * sinBeta - sin(centerBeta) * cosBeta * meridian.cosine
            return CORNER_NORTH - scale(meridian) / stretch * north
        }

        private fun scale(meridian: Meridian): Double {
            val cosDistance = sin(centerBeta) * sinBeta + cos(centerBeta) * cosBeta * meridian.cosine
            return radius * sqrt(2.0 / (1.0 + cosDistance))
        }
    }

    class Meridian(
        longitude: Double,
    ) {
        val sine = sin(longitude - centerLongitude)
        val cosine = cos(longitude - centerLongitude)
    }

    private fun area(latitude: Double): Double {
        val s = sin(latitude)
        return (1.0 - E2) * (s / (1.0 - E2 * s * s) - ln((1.0 - e * s) / (1.0 + e * s)) / (2.0 * e))
    }

    private fun beta(latitude: Double): Double = asin((area(latitude) / poleArea).coerceIn(-1.0, 1.0))
}

/** A web map tile, with the ground position of its [size]² pixels. */
internal data class RadarMapTile(
    val zoom: Int,
    val x: Int,
    val y: Int,
    val size: Int = 256,
) {
    private val across = (1L shl zoom).toDouble() * size

    /** Radians, at the middle of the pixel. */
    fun latitude(row: Int): Double = atan(sinh(PI - 2.0 * PI * (y.toDouble() * size + row + 0.5) / across))

    fun longitude(column: Int): Double = 2.0 * PI * (x.toDouble() * size + column + 0.5) / across - PI

    val metersPerPixel: Double get() = EARTH_CIRCUMFERENCE_METERS * cos(latitude(size / 2)) / across
}

private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
