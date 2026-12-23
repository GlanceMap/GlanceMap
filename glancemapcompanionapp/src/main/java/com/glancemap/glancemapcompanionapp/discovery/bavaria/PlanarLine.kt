package com.glancemap.glancemapcompanionapp.discovery.bavaria

import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atanh
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/** A line in metres on the grid of the Bavarian data, ETRS89 / UTM zone 32 (EPSG:25832). */
internal class PlanarLine(
    val easts: DoubleArray,
    val norths: DoubleArray,
) {
    val size get() = easts.size
    val lastIndex get() = easts.lastIndex

    val lengthMeters: Double
        get() = (1..lastIndex).sumOf { hypot(easts[it] - easts[it - 1], norths[it] - norths[it - 1]) }

    fun reversed() = PlanarLine(easts.reversedArray(), norths.reversedArray())

    fun part(
        from: Int,
        to: Int,
    ) = PlanarLine(easts.copyOfRange(from, to + 1), norths.copyOfRange(from, to + 1))

    /** The line with fewer points, none of them more than [errorMeters] away from where it was. */
    fun simplified(errorMeters: Double): PlanarLine {
        val kept = BooleanArray(size)
        kept[0] = true
        kept[lastIndex] = true
        val open = ArrayDeque(listOf(0 to lastIndex))
        while (open.isNotEmpty()) {
            val (from, to) = open.removeLast()
            val farthest = farthest(from, to)
            if (farthest >= 0 && metersFromChord(farthest, from, to) > errorMeters) {
                kept[farthest] = true
                open += from to farthest
                open += farthest to to
            }
        }
        val indices = kept.indices.filter { kept[it] }
        return PlanarLine(
            DoubleArray(indices.size) { easts[indices[it]] },
            DoubleArray(indices.size) { norths[indices[it]] },
        )
    }

    private fun farthest(
        from: Int,
        to: Int,
    ): Int {
        var best = -1
        var most = -1.0
        for (index in from + 1 until to) {
            val meters = metersFromChord(index, from, to)
            if (meters > most) {
                most = meters
                best = index
            }
        }
        return best
    }

    private fun metersFromChord(
        index: Int,
        from: Int,
        to: Int,
    ): Double {
        val alongEast = easts[to] - easts[from]
        val alongNorth = norths[to] - norths[from]
        val east = easts[index] - easts[from]
        val north = norths[index] - norths[from]
        val squared = alongEast * alongEast + alongNorth * alongNorth
        val share = if (squared == 0.0) 0.0 else ((east * alongEast + north * alongNorth) / squared).coerceIn(0.0, 1.0)
        return hypot(east - share * alongEast, north - share * alongNorth)
    }
}

/** Joins lines that each start where the one before ends. */
internal fun List<PlanarLine>.joined(): PlanarLine {
    val easts = DoubleArray(sumOf { it.size } - lastIndex)
    val norths = DoubleArray(easts.size)
    var at = 0
    forEach { line ->
        line.easts.copyInto(easts, at)
        line.norths.copyInto(norths, at)
        at += line.lastIndex
    }
    return PlanarLine(easts, norths)
}

/** Krüger's series for UTM zone 32 on the GRS80 ellipsoid, good to a millimetre around Bavaria. */
internal object BavariaGrid {
    fun toGeoPoint(
        east: Double,
        north: Double,
    ): GeoPoint {
        val xi = north / (SCALE * RADIUS)
        val eta = (east - FALSE_EAST) / (SCALE * RADIUS)
        var xiPrime = xi
        var etaPrime = eta
        BETA.forEachIndexed { index, beta ->
            val twice = 2.0 * (index + 1)
            xiPrime -= beta * sin(twice * xi) * cosh(twice * eta)
            etaPrime -= beta * cos(twice * xi) * sinh(twice * eta)
        }
        val conformal = asin(sin(xiPrime) / cosh(etaPrime))
        var latitude = conformal
        DELTA.forEachIndexed { index, delta -> latitude += delta * sin(2.0 * (index + 1) * conformal) }
        val longitude = Math.toDegrees(atan(sinh(etaPrime) / cos(xiPrime)))
        return GeoPoint(Math.toDegrees(latitude), CENTRAL_MERIDIAN + longitude)
    }

    /** East and north in metres. */
    fun fromGeoPoint(point: GeoPoint): Pair<Double, Double> {
        val latitude = Math.toRadians(point.latitude)
        val longitude = Math.toRadians(point.longitude - CENTRAL_MERIDIAN)
        val root = 2 * sqrt(THIRD_FLATTENING) / (1 + THIRD_FLATTENING)
        val conformal = sinh(atanh(sin(latitude)) - root * atanh(root * sin(latitude)))
        val xi = atan(conformal / cos(longitude))
        val eta = atanh(sin(longitude) / sqrt(1 + conformal * conformal))
        var north = xi
        var east = eta
        ALPHA.forEachIndexed { index, alpha ->
            val twice = 2.0 * (index + 1)
            north += alpha * sin(twice * xi) * cosh(twice * eta)
            east += alpha * cos(twice * xi) * sinh(twice * eta)
        }
        return FALSE_EAST + SCALE * RADIUS * east to SCALE * RADIUS * north
    }

    private const val CENTRAL_MERIDIAN = 9.0
    private const val FALSE_EAST = 500_000.0
    private const val SCALE = 0.9996
    private const val THIRD_FLATTENING = 0.0016792203946287448

    /** The radius of a circle as long as a meridian. */
    private const val RADIUS = 6_367_449.145771048
    private val ALPHA = doubleArrayOf(8.377318247285466E-4, 7.60852784837925E-7, 1.1976380191731537E-9)
    private val BETA = doubleArrayOf(8.377321681620317E-4, 5.905870211016957E-8, 1.6734889049883464E-10)
    private val DELTA = doubleArrayOf(3.3565514856044075E-3, 6.571873148458866E-6, 1.7646564264542834E-8)
}
