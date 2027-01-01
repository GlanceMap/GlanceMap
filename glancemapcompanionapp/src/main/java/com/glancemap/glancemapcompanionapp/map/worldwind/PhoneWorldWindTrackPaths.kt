package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_RECORDING_SETTLED_STEP
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_LOCATION_MARKER_HISTORICAL_ARGB
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import earth.worldwind.draw.DrawShapeState
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Angle
import earth.worldwind.geom.Position
import earth.worldwind.render.Color
import earth.worldwind.render.RenderContext
import earth.worldwind.shape.Path
import earth.worldwind.shape.Placemark
import earth.worldwind.shape.PlacemarkAttributes
import earth.worldwind.shape.ShapeAttributes
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The lines of the shown tracks. Laying a line over the terrain takes time on the main thread, so the lines that
 * did not change are handed out again: a new position in a recording then costs its last piece, not the whole hike.
 */
internal class PhoneWorldWindTrackPaths {
    private var color: Int? = null
    private var paths = emptyMap<List<GeoPoint>, Path>()

    fun update(
        segments: List<PhoneMapRouteSegment>,
        color: Int,
    ): Collection<Path> {
        val reusable = if (color == this.color) paths else emptyMap()
        val attributes =
            ShapeAttributes().apply {
                outlineColor = Color().set(color)
                outlineWidth = 5f
                isDrawInterior = false
            }
        this.color = color
        paths =
            phoneWorldWindTrackPieces(phoneWorldWindTrackSegments(segments)).associateWith { points ->
                reusable[points] ?: trackPath(points, attributes)
            }
        return paths.values
    }

    private fun trackPath(
        points: List<GeoPoint>,
        attributes: ShapeAttributes,
    ): Path =
        PhoneWorldWindTrackPath(
            phoneWorldWindGroundPoints(points).map {
                Position.fromDegrees(it.latitude, it.longitude, PHONE_WORLDWIND_TRACK_HEIGHT_METERS)
            },
            attributes,
        )
}

/**
 * A line that stays just above the relief it lies on. The drawn ground is a mesh whose detail follows the zoom, while
 * the line takes the finest heights, so 3 m alone let the ground cover it at some zooms and not at others. The mesh
 * gets coarser with the distance, so the line is also drawn nearer to the camera by a share of the distance.
 */
private class PhoneWorldWindTrackPath(
    positions: List<Position>,
    attributes: ShapeAttributes,
) : Path(positions, attributes) {
    init {
        // Its points are close enough; WorldWind would keep room for 63 more after each of them.
        maximumNumEdgeIntervals = 0
        altitudeMode = AltitudeMode.CLAMP_TO_GROUND
    }

    /** Keeps the line's height, which WorldWind drops for a clamped one. */
    override fun calcPoint(
        rc: RenderContext,
        latitude: Angle,
        longitude: Angle,
        altitude: Double,
        isAbsolute: Boolean,
        isExtrudedSkirt: Boolean,
    ) {
        rc.geographicToCartesian(latitude, longitude, altitude, AltitudeMode.RELATIVE_TO_GROUND, point, useEM = true)
    }

    /** Called once WorldWind has set its own offset, -0.001, which is too small in mountains. */
    override fun drawInterior(
        rc: RenderContext,
        drawState: DrawShapeState,
        cameraDistanceSq: Double,
    ) {
        if (!rc.isPickMode) drawState.depthOffset = TRACK_DEPTH_OFFSET
        super.drawInterior(rc, drawState, cameraDistanceSq)
    }
}

/**
 * [points] with more points in between, close enough to follow the ground: WorldWind draws straight from one point to
 * the next, through any bump between them.
 */
internal fun phoneWorldWindGroundPoints(points: List<GeoPoint>): List<GeoPoint> =
    buildList {
        points.zipWithNext { start, end ->
            add(start)
            val meters = haversineDistanceMeters(start, end)
            val steps = ceil(meters / GROUND_STEP_METERS).toInt().coerceIn(1, MAX_GROUND_STEPS)
            // Halfway between 179.9 and -179.9 would be on the other side of the world.
            if (abs(end.longitude - start.longitude) < HALF_TURN_DEGREES) {
                for (step in 1 until steps) add(between(start, end, step.toDouble() / steps))
            }
        }
        points.lastOrNull()?.let(::add)
    }

private fun between(
    start: GeoPoint,
    end: GeoPoint,
    share: Double,
) = GeoPoint(
    start.latitude + (end.latitude - start.latitude) * share,
    start.longitude + (end.longitude - start.longitude) * share,
)

/** Cuts long tracks into pieces that share the point where they meet. */
internal fun phoneWorldWindTrackPieces(tracks: List<List<GeoPoint>>): List<List<GeoPoint>> =
    tracks.flatMap { points ->
        (0 until points.lastIndex step PHONE_RECORDING_SETTLED_STEP).map { start ->
            // A copy: a recording hands out a view of points that it still adds to.
            points.subList(start, minOf(start + PHONE_RECORDING_SETTLED_STEP, points.lastIndex) + 1).toList()
        }
    }

internal fun phoneWorldWindLocationMarker(
    location: GeoPoint,
    fresh: Boolean,
): Placemark {
    val attributes =
        PlacemarkAttributes().apply {
            imageColor =
                if (fresh) {
                    Color(0.1f, 0.45f, 1f, 1f)
                } else {
                    Color().set(PHONE_LOCATION_MARKER_HISTORICAL_ARGB)
                }
            imageScale = PHONE_WORLDWIND_LOCATION_MARKER_SIZE_PX.toDouble()
        }
    return Placemark(Position.fromDegrees(location.latitude, location.longitude, 5.0), attributes).apply {
        altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
    }
}

/** The 3D location marker is a plain square of this many screen pixels. */
internal const val PHONE_WORLDWIND_LOCATION_MARKER_SIZE_PX = 14f

private const val PHONE_WORLDWIND_TRACK_HEIGHT_METERS = 3.0

/** Lets the line win from ground drawn up to about 0.6 % of the viewing distance too high, 30 m at 5 km. */
private const val TRACK_DEPTH_OFFSET = -0.005

/** About the finest spacing of the heights, so that no bump fits between two points. */
private const val GROUND_STEP_METERS = 10.0

/** Between two points over 1 km apart the steps grow instead, which bounds the memory of a sparse long line. */
private const val MAX_GROUND_STEPS = 100
private const val HALF_TURN_DEGREES = 180.0
