package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot

/** Where a map tap landed on a drawn GPX track. */
internal data class PhoneMapGpxTrackHit(
    val overlayId: String,
    /** The tap moved onto the track's line. */
    val point: GeoPoint,
    /** Along the drawn track from its first point; the jumps between GPX segments are not walked. */
    val distanceFromStartMeters: Double,
    /** Interpolated between the two track points around [point]; null where the track has no elevation. */
    val elevationMeters: Double?,
    val distanceToTapMeters: Double,
)

/**
 * The track nearest to [tap], among [overlays], whose line passes within its own [toleranceMeters]; null when none
 * does. Overlapping tracks: the nearest line wins, then the one drawn on top (later in the list).
 */
internal fun phoneMapGpxTrackHit(
    overlays: List<PhoneMapGpxOverlay>,
    tap: GeoPoint,
    toleranceMeters: (PhoneMapGpxOverlay) -> Double,
): PhoneMapGpxTrackHit? {
    val projection = LocalProjection(tap)
    var best: SegmentHit? = null
    overlays.forEachIndexed { overlayIndex, overlay ->
        val tolerance = toleranceMeters(overlay)
        overlay.segments.forEachIndexed { segmentIndex, segment ->
            if (!segment.isGap) {
                projection.nearestOn(segment.points)?.let { hit ->
                    val current = best
                    if (hit.distance <= tolerance && (current == null || hit.distance <= current.distance)) {
                        best = hit.copy(overlayIndex = overlayIndex, segmentIndex = segmentIndex)
                    }
                }
            }
        }
    }
    return best?.let { hit -> overlays[hit.overlayIndex].hitAt(hit) }
}

private data class SegmentHit(
    val pointIndex: Int,
    val fraction: Double,
    val distance: Double,
    val overlayIndex: Int = 0,
    val segmentIndex: Int = 0,
)

/** Flat metres around the tap: exact enough within a finger's reach, and cheap for long tracks. */
private class LocalProjection(
    private val origin: GeoPoint,
) {
    private val metersPerDegreeLatitude = EARTH_RADIUS_METERS * PI / DEGREES_PER_HALF_TURN
    private val metersPerDegreeLongitude = metersPerDegreeLatitude * cos(origin.latitude * PI / DEGREES_PER_HALF_TURN)

    private fun x(point: GeoPoint) = (point.longitude - origin.longitude) * metersPerDegreeLongitude

    private fun y(point: GeoPoint) = (point.latitude - origin.latitude) * metersPerDegreeLatitude

    fun nearestOn(points: List<GeoPoint>): SegmentHit? {
        var best: SegmentHit? = null
        for (index in 0 until points.lastIndex) {
            val hit = nearestOnPair(points[index], points[index + 1], index)
            if (best == null || hit.distance < best.distance) best = hit
        }
        return best
    }

    private fun nearestOnPair(
        from: GeoPoint,
        to: GeoPoint,
        index: Int,
    ): SegmentHit {
        val ax = x(from)
        val ay = y(from)
        val dx = x(to) - ax
        val dy = y(to) - ay
        val lengthSquared = dx * dx + dy * dy
        val fraction = if (lengthSquared > 0.0) ((-ax * dx - ay * dy) / lengthSquared).coerceIn(0.0, 1.0) else 0.0
        return SegmentHit(index, fraction, hypot(ax + fraction * dx, ay + fraction * dy))
    }
}

private fun PhoneMapGpxOverlay.hitAt(hit: SegmentHit): PhoneMapGpxTrackHit {
    val segment = segments[hit.segmentIndex]
    val from = segment.points[hit.pointIndex]
    val to = segment.points[hit.pointIndex + 1]
    val walkedBefore =
        segments
            .take(hit.segmentIndex)
            .filterNot(PhoneMapRouteSegment::isGap)
            .sumOf { it.points.lengthMeters(it.points.size) }
    val walkedInSegment = segment.points.lengthMeters(hit.pointIndex + 1)
    return PhoneMapGpxTrackHit(
        overlayId = id,
        point = from.lerp(to, hit.fraction),
        distanceFromStartMeters = walkedBefore + walkedInSegment + haversineDistanceMeters(from, to) * hit.fraction,
        elevationMeters = segment.elevationAt(hit.pointIndex, hit.fraction),
        distanceToTapMeters = hit.distance,
    )
}

/** Length of the first [count] points of this line. */
private fun List<GeoPoint>.lengthMeters(count: Int): Double {
    var total = 0.0
    for (index in 1 until count.coerceAtMost(size)) total += haversineDistanceMeters(this[index - 1], this[index])
    return total
}

private fun GeoPoint.lerp(
    other: GeoPoint,
    fraction: Double,
): GeoPoint =
    GeoPoint(
        latitude + (other.latitude - latitude) * fraction,
        longitude + (other.longitude - longitude) * fraction,
    )

private fun PhoneMapRouteSegment.elevationAt(
    index: Int,
    fraction: Double,
): Double? {
    val from = elevationMeters.getOrNull(index)
    val to = elevationMeters.getOrNull(index + 1)
    return when {
        from != null && to != null -> from + (to - from) * fraction
        else -> from ?: to
    }
}

/**
 * Elevation at [meters] along a distance-to-elevation profile sorted by distance, interpolated between its points;
 * null where the profile has no elevation there.
 */
internal fun phoneMapProfileElevationAt(
    profile: List<Pair<Double, Double?>>,
    meters: Double,
): Double? {
    val after = profile.indexOfFirst { (distance, _) -> distance >= meters }
    return when {
        profile.isEmpty() -> null
        after == 0 -> profile.first().second
        after < 0 -> profile.last().second
        else -> {
            val (fromDistance, fromElevation) = profile[after - 1]
            val (toDistance, toElevation) = profile[after]
            val span = toDistance - fromDistance
            if (fromElevation == null || toElevation == null || span <= 0.0) {
                fromElevation ?: toElevation
            } else {
                fromElevation + (toElevation - fromElevation) * (meters - fromDistance) / span
            }
        }
    }
}

private const val EARTH_RADIUS_METERS = 6_371_008.8
private const val DEGREES_PER_HALF_TURN = 180.0
