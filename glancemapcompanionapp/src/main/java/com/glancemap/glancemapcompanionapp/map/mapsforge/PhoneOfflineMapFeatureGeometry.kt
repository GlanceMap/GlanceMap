package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.offline.bundle.fraction
import com.glancemap.trailcore.geo.GeoPoint
import kotlin.math.cos
import kotlin.math.hypot

internal data class PhoneLocalPoint(
    val x: Double,
    val y: Double,
)

/** Equirectangular metres around the tap; exact enough over a few hundred metres. */
internal class PhoneLocalProjection(
    private val origin: GeoPoint,
) {
    private val metersPerDegreeLongitude =
        PHONE_METERS_PER_DEGREE_LATITUDE * cos(Math.toRadians(origin.latitude)).coerceAtLeast(PHONE_MIN_COSINE)

    fun project(point: GeoPoint): PhoneLocalPoint =
        PhoneLocalPoint(
            x = (point.longitude - origin.longitude) * metersPerDegreeLongitude,
            y = (point.latitude - origin.latitude) * PHONE_METERS_PER_DEGREE_LATITUDE,
        )

    fun unproject(point: PhoneLocalPoint): GeoPoint =
        GeoPoint(
            latitude = (origin.latitude + point.y / PHONE_METERS_PER_DEGREE_LATITUDE).coerceIn(-90.0, 90.0),
            longitude = (origin.longitude + point.x / metersPerDegreeLongitude).coerceIn(-180.0, 180.0),
        )
}

/** Nearest point to the origin on any segment of [rings], with its distance. */
internal fun nearestOnRings(rings: List<List<PhoneLocalPoint>>): Pair<PhoneLocalPoint, Double>? =
    rings
        .asSequence()
        .flatMap { ring -> ring.zipWithNext().asSequence() }
        .map { (start, end) -> nearestOnSegment(start, end) }
        .minByOrNull { (_, distance) -> distance }

/** Even-odd test of the origin across all rings, so inner rings are holes. */
internal fun containsOrigin(rings: List<List<PhoneLocalPoint>>): Boolean =
    rings
        .sumOf { ring -> ring.zipWithNext().count { (a, b) -> crossesRayFromOrigin(a, b) } }
        .let { crossings -> crossings % 2 == 1 }

/** Signed shoelace area in square metres. */
internal fun ringArea(ring: List<PhoneLocalPoint>): Double {
    val doubledArea = ring.zipWithNext().sumOf { (a, b) -> a.x * b.y - b.x * a.y }
    return doubledArea / 2.0
}

private fun crossesRayFromOrigin(
    a: PhoneLocalPoint,
    b: PhoneLocalPoint,
): Boolean = (a.y > 0.0) != (b.y > 0.0) && 0.0 < (b.x - a.x) * (0.0 - a.y) / (b.y - a.y) + a.x

private fun nearestOnSegment(
    start: PhoneLocalPoint,
    end: PhoneLocalPoint,
): Pair<PhoneLocalPoint, Double> {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val lengthSquared = dx * dx + dy * dy
    val fraction =
        if (lengthSquared == 0.0) 0.0 else (-(start.x * dx + start.y * dy) / lengthSquared).coerceIn(0.0, 1.0)
    val nearest = PhoneLocalPoint(start.x + fraction * dx, start.y + fraction * dy)
    return nearest to hypot(nearest.x, nearest.y)
}

internal const val PHONE_METERS_PER_DEGREE_LATITUDE = 111_320.0
internal const val PHONE_MIN_COSINE = 0.01
