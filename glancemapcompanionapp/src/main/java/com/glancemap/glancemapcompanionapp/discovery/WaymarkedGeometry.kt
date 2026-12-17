package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import com.google.gson.JsonObject
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp

internal const val MERCATOR_RADIUS = 6378137.0
internal const val MERCATOR_LIMIT = 20037508.342789244

/** The walkable main line of a Waymarked Trails route. */
internal data class WaymarkedRoute(
    val points: List<TrailPoint>,
    val transport: Set<TrailTransport>,
    val hasGaps: Boolean,
    val difficulty: TrailDifficulty?,
    val surfaces: List<TrailSurfaceShare>,
)

/** A position in the provider's Web Mercator coordinates. */
internal data class MercatorPoint(
    val x: Double,
    val y: Double,
) {
    init {
        require(x in -MERCATOR_LIMIT..MERCATOR_LIMIT && y in -MERCATOR_LIMIT..MERCATOR_LIMIT)
    }

    fun toGeoPoint() =
        GeoPoint(
            Math.toDegrees(2 * atan(exp(y / MERCATOR_RADIUS)) - PI / 2),
            Math.toDegrees(x / MERCATOR_RADIUS),
        )
}

/** One height along a mapped way, [meters] from the end where the mapper started drawing it. */
internal data class WaymarkedElevationSample(
    val position: MercatorPoint,
    val meters: Double,
    val elevationMeters: Double,
)

/**
 * Follows one walk from start to end, as the provider measures it: variants and approaches (`appendices`) are left
 * out, and where the two directions differ only the forward one is kept. Cable cars, ferries and trains are left out
 * too, so nothing downstream counts them as walking; the walk resumes in a new segment.
 */
internal class WaymarkedGeometry(
    private val elevations: Map<String, List<WaymarkedElevationSample>> = emptyMap(),
) {
    private val points = mutableListOf<TrailPoint>()
    private val transport = mutableSetOf<TrailTransport>()
    private val terrain = TrailTerrain()
    private var hasGaps = false
    private var afterTransport = false
    private var inputCount = 0

    fun parse(route: JsonObject): WaymarkedRoute {
        append(route, 0)
        require(points.size >= 2)
        // A climb missing for part of the trail would read as a smaller climb, so it is all or nothing.
        val complete = points.all { it.elevationMeters != null }
        val walk = if (complete) withoutElevationNoise(points) else points.map { it.copy(elevationMeters = null) }
        return WaymarkedRoute(walk, transport, hasGaps, terrain.difficulty(), terrain.surfaces())
    }

    private fun append(
        route: JsonObject,
        depth: Int,
    ) {
        require(depth < 32)
        val parts =
            when (route.trailText("route_type")) {
                "route" -> route.getAsJsonArray("main")
                "split" -> route.getAsJsonArray("forward").takeIf { it.size() > 0 } ?: route.getAsJsonArray("backward")
                "linear" -> {
                    val ways = route.getAsJsonArray("ways")
                    require(ways.size() > 0)
                    ways.forEach { appendWay(it.asJsonObject) }
                    return
                }
                else -> error("Unsupported Waymarked route geometry")
            }
        require(parts.size() > 0)
        parts.forEach { append(it.asJsonObject, depth + 1) }
    }

    private fun appendWay(way: JsonObject) {
        val tags = way.getAsJsonObject("tags")
        val ride = tags?.let(::trailTransport)
        if (ride != null) {
            transport += ride
            afterTransport = true
            return
        }
        val line = wayLine(way)
        val heights = elevations[way.trailText("id")]?.let { elevationsAlong(line, it) }
        val walked = line.map(MercatorPoint::toGeoPoint)
        terrain.add(tags, walked.zipWithNext(::haversineDistanceMeters).sum())
        walked.forEachIndexed { index, position ->
            val point = TrailPoint(position, heights?.get(index))
            if (index > 0) points += point else appendWayStart(point)
        }
        afterTransport = false
    }

    private fun appendWayStart(point: TrailPoint) {
        val previous = points.lastOrNull()
        if (previous?.location == point.location) return
        points += point.copy(startsNewSegment = previous != null)
        if (previous != null && !afterTransport && isTrailGap(previous, point)) hasGaps = true
    }

    private fun wayLine(way: JsonObject): List<MercatorPoint> {
        val geometry = way.getAsJsonObject("geometry")
        require(geometry.trailText("type") == "LineString")
        val coordinates = geometry.getAsJsonArray("coordinates")
        require(coordinates.size() >= 2)
        inputCount += coordinates.size()
        if (inputCount > DISCOVERY_POINT_LIMIT) throw TrailDiscoveryException(TrailDiscoveryFailure.RESPONSE_TOO_LARGE)
        return coordinates.map { value ->
            val coordinate = value.asJsonArray
            require(coordinate.size() >= 2)
            MercatorPoint(coordinate[0].asDouble, coordinate[1].asDouble)
        }
    }
}

/** Mapped ways rarely miss each other by more than a few metres; a longer jump is a missing piece of trail. */
private const val TRAIL_GAP_METERS = 25.0

internal fun isTrailGap(
    from: TrailPoint,
    to: TrailPoint,
): Boolean = haversineDistanceMeters(from.location, to.location) > TRAIL_GAP_METERS

internal fun List<TrailPoint>.hasTrailGaps(): Boolean {
    val steps = zipWithNext()
    return steps.any { (from, to) -> to.startsNewSegment && isTrailGap(from, to) }
}
