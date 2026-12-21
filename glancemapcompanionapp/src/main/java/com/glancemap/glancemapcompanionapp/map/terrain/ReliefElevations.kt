package com.glancemap.glancemapcompanionapp.map.terrain

import kotlin.math.floor
import kotlin.math.min

/** Elevation in metres for map relief, or [Float.NaN] where there is no data. */
internal interface ReliefElevations {
    fun elevationAt(
        latitude: Double,
        longitude: Double,
    ): Float

    /** Samples per degree of the data at the point, or null when none covers it. */
    fun samplesPerDegree(
        latitude: Double,
        longitude: Double,
    ): Int?
}

/**
 * Reads the phone's `.hgt` tiles through [repository] for one relief tile at a time: it keeps the few one-degree
 * tiles that relief tile touches, so tens of thousands of samples cost no lookups or allocations. Not shared
 * between threads; make one per job.
 */
internal class DemReliefElevations(
    private val repository: PhoneElevationRepository,
) : ReliefElevations {
    private val keys = LongArray(HELD_TILES) { NO_KEY }
    private val tiles = arrayOfNulls<PhoneDemTile>(HELD_TILES)
    private var next = 0

    override fun elevationAt(
        latitude: Double,
        longitude: Double,
    ): Float {
        val latitudeTile = floor(latitude).toInt()
        val longitudeTile = floor(longitude).toInt()
        val tile = tile(latitudeTile, longitudeTile) ?: return Float.NaN
        return bilinearDemElevation(tile, latitude - latitudeTile, longitude - longitudeTile)
    }

    override fun samplesPerDegree(
        latitude: Double,
        longitude: Double,
    ): Int? = tile(floor(latitude).toInt(), floor(longitude).toInt())?.axisLength

    private fun tile(
        latitudeTile: Int,
        longitudeTile: Int,
    ): PhoneDemTile? {
        val key = latitudeTile.toLong() shl 32 or (longitudeTile.toLong() and 0xffffffffL)
        val held = keys.indexOf(key)
        if (held >= 0) return tiles[held]
        val loaded =
            if (latitudeTile in -90..89 && longitudeTile in -180..179) {
                repository.loadTile(latitudeTile, longitudeTile)
            } else {
                null
            }
        keys[next] = key
        tiles[next] = loaded
        next = (next + 1) % HELD_TILES
        return loaded
    }
}

/**
 * Bilinear elevation inside one HGT tile; [north] and [east] are 0..1 from its south-west corner. Void samples
 * are left out of the weights, as in [PhoneElevationRepository], and only four voids give [Float.NaN].
 */
internal fun bilinearDemElevation(
    tile: PhoneDemTile,
    north: Double,
    east: Double,
): Float {
    val axis = tile.axisLength
    val row = ((1.0 - north) * axis).coerceIn(0.0, axis.toDouble())
    val column = (east * axis).coerceIn(0.0, axis.toDouble())
    val row0 = floor(row).toInt().coerceIn(0, axis)
    val column0 = floor(column).toInt().coerceIn(0, axis)
    val row1 = min(axis, row0 + 1)
    val column1 = min(axis, column0 + 1)
    val rowFraction = row - row0
    val columnFraction = column - column0
    val northWest = tile.samples.get(row0 * tile.rowLength + column0)
    val northEast = tile.samples.get(row0 * tile.rowLength + column1)
    val southWest = tile.samples.get(row1 * tile.rowLength + column0)
    val southEast = tile.samples.get(row1 * tile.rowLength + column1)
    val northWestWeight = demWeight(northWest, (1.0 - rowFraction) * (1.0 - columnFraction))
    val northEastWeight = demWeight(northEast, (1.0 - rowFraction) * columnFraction)
    val southWestWeight = demWeight(southWest, rowFraction * (1.0 - columnFraction))
    val southEastWeight = demWeight(southEast, rowFraction * columnFraction)
    val weight = northWestWeight + northEastWeight + southWestWeight + southEastWeight
    val value =
        northWest * northWestWeight + northEast * northEastWeight +
            southWest * southWestWeight + southEast * southEastWeight
    return if (weight > 0.0) (value / weight).toFloat() else Float.NaN
}

private fun demWeight(
    sample: Short,
    weight: Double,
): Double = if (sample == DEM_VOID_SAMPLE) 0.0 else weight

private const val HELD_TILES = 4
private const val NO_KEY = Long.MIN_VALUE
private const val DEM_VOID_SAMPLE: Short = Short.MIN_VALUE
