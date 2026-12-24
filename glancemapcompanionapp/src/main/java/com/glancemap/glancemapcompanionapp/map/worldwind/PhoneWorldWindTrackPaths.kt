package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_RECORDING_SETTLED_STEP
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.overlays.PHONE_LOCATION_MARKER_HISTORICAL_ARGB
import com.glancemap.trailcore.geo.GeoPoint
import earth.worldwind.geom.AltitudeMode
import earth.worldwind.geom.Position
import earth.worldwind.render.Color
import earth.worldwind.shape.Path
import earth.worldwind.shape.Placemark
import earth.worldwind.shape.PlacemarkAttributes
import earth.worldwind.shape.ShapeAttributes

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
        Path(points.map { Position.fromDegrees(it.latitude, it.longitude, 3.0) }, attributes).apply {
            altitudeMode = AltitudeMode.RELATIVE_TO_GROUND
            isFollowTerrain = true
        }
}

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
