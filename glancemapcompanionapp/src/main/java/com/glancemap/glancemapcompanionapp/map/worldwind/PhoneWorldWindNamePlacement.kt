package com.glancemap.glancemapcompanionapp.map.worldwind

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.max

private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
private const val EARTH_RADIUS_METERS = 6_371_000.0
private const val METERS_PER_DEGREE = 111_320.0

/** A 2D map tile is this many dp wide at its own zoom. */
private const val MAP_TILE_DP = 512.0

/** A line of sight that runs close over the ground is read at this many points at most. */
private const val SIGHT_POINTS = 200

/** Terrain may rise this much above a line of sight, because heights differ a little between levels of detail. */
private const val SIGHT_TOLERANCE_METERS = 15.0
private const val SIGHT_TOLERANCE_PER_METER = 0.002

/**
 * The 2D map zoom at which the ground looks as large as at a place in the 3D view where a pixel spans
 * [metersPerPixel]. In a tilted view it falls with the distance, so far away only the names of a zoomed-out map show.
 */
internal fun phoneWorldWindNameZoom(
    latitude: Double,
    metersPerPixel: Double,
    density: Float,
): Double {
    val worldPixels = EARTH_CIRCUMFERENCE_METERS * cos(Math.toRadians(latitude)) / metersPerPixel
    return log2(worldPixels / (MAP_TILE_DP * density))
}

/** Where a name would stand on the screen, in pixels from the bottom left. */
internal data class PhoneWorldWindNameBox(
    val left: Double,
    val bottom: Double,
    val right: Double,
    val top: Double,
) {
    /** Whether [other] is less than [gap] away. */
    fun touches(
        other: PhoneWorldWindNameBox,
        gap: Double,
    ): Boolean {
        val across = left - gap < other.right && other.left - gap < right
        val upDown = bottom - gap < other.top && other.bottom - gap < top
        return across && upDown
    }
}

/** Gives out the screen's space, to the first name that asks. */
internal class PhoneWorldWindNameSpace(
    private val gap: Double,
    /** The same river or lake is named again only this far away: each tile brings its own piece of it. */
    private val repeatDistance: Double,
) {
    private val taken = mutableListOf<Pair<String, PhoneWorldWindNameBox>>()

    fun hasRoom(
        name: PhoneWorldWindName,
        box: PhoneWorldWindNameBox,
    ): Boolean =
        taken.none { (text, other) ->
            box.touches(other, if (name.lineMeters > 0.0 && text == name.text) repeatDistance else gap)
        }

    fun take(
        name: PhoneWorldWindName,
        box: PhoneWorldWindNameBox,
    ) {
        taken += name.text to box
    }
}

/** A point in degrees and meters above the globe. */
internal data class PhoneWorldWindSightPoint(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
)

/**
 * Whether [target] can be seen from [eye] over the terrain. It follows the line of sight in steps as long as the
 * line is high above the ground, so a slope of up to 45 degrees is never stepped over at close range.
 */
internal fun phoneWorldWindSees(
    eye: PhoneWorldWindSightPoint,
    target: PhoneWorldWindSightPoint,
    elevationAt: (latitude: Double, longitude: Double) -> Double,
): Boolean {
    val north = target.latitude - eye.latitude
    val east = (target.longitude - eye.longitude + 540.0) % 360.0 - 180.0
    val middle = Math.toRadians((eye.latitude + target.latitude) / 2)
    val distance = hypot(north, east * cos(middle)) * METERS_PER_DEGREE
    val fall = max(0.0, eye.altitude - target.altitude) / max(distance, 1.0)
    val tolerance = SIGHT_TOLERANCE_METERS + distance * SIGHT_TOLERANCE_PER_METER
    val shortestStep = distance / SIGHT_POINTS
    var along = shortestStep
    while (along < distance) {
        val share = along / distance
        // The line is straight while the ground curves away under it.
        val dip = along * (distance - along) / (2 * EARTH_RADIUS_METERS)
        val line = eye.altitude + (target.altitude - eye.altitude) * share - dip
        val above = line - elevationAt(eye.latitude + north * share, eye.longitude + east * share)
        if (above < -tolerance) return false
        along += max(shortestStep, above / (1 + fall))
    }
    return true
}
