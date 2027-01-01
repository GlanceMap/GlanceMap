package com.glancemap.glancemapcompanionapp.gpxopen

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.poi.PoiType
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.tan

/** Colours of several files looked at together; the first keeps the user's own track colour. */
internal val phoneGpxOpenExtraColors: List<Int> =
    listOf(0xFFE8590C, 0xFF1971C2, 0xFF2F9E44, 0xFF9C36B5).map(Long::toInt)

internal fun phoneGpxOpenColor(
    index: Int,
    trackColorArgb: Int,
): Int = if (index == 0) trackColorArgb else phoneGpxOpenExtraColors[(index - 1) % phoneGpxOpenExtraColors.size]

/** Unsaved tracks are dashed on every renderer, so they are never mistaken for a saved route. */
internal fun phoneGpxOpenOverlays(
    files: List<PhoneGpxOpenFile>,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> =
    files.filter(PhoneGpxOpenFile::hasTrack).mapIndexed { index, file ->
        val id = "$OPENED_ID_PREFIX${file.uri}"
        PhoneMapGpxOverlay(
            id = id,
            displayName = file.displayName,
            segments = dashedSegments(PhoneMapGpxTrack(id, file.points).toRouteSegments()),
            settings =
                settings.copy(
                    trackColorArgb = phoneGpxOpenColor(index, settings.trackColorArgb),
                    colorMode = PhoneMapGpxColorMode.SOLID,
                    directionArrowsEnabled = false,
                ),
        )
    }

/** Whether a map POI is a waypoint of a GPX opened for preview, which is in none of the POI files. */
internal fun isPhoneGpxOpenPoiSource(sourceId: String): Boolean = sourceId.startsWith(OPENED_ID_PREFIX)

internal fun phoneGpxOpenPois(files: List<PhoneGpxOpenFile>): List<PhoneMapPoi> =
    files.filterNot(PhoneGpxOpenFile::hasTrack).flatMap { file ->
        file.waypoints.mapIndexed { index, waypoint ->
            PhoneMapPoi(
                id = "$OPENED_ID_PREFIX${file.uri}/$index",
                sourceId = "$OPENED_ID_PREFIX${file.uri}",
                location = waypoint.location,
                type = PoiType.GENERIC,
                label = waypoint.title,
                details = null,
            )
        }
    }

/** Splits [segments] into dashes along their whole length; gaps between track segments are dropped. */
internal fun dashedSegments(
    segments: List<PhoneMapRouteSegment>,
    dashCount: Int = PREVIEW_DASH_COUNT,
): List<PhoneMapRouteSegment> {
    val lines = segments.filterNot(PhoneMapRouteSegment::isGap).map(PhoneMapRouteSegment::points)
    val totalMeters = lines.sumOf { line -> line.zipWithNext(::haversineDistanceMeters).sum() }
    if (totalMeters <= 0.0) return segments
    val dasher = Dasher(totalMeters / (dashCount * 2))
    lines.forEach(dasher::addLine)
    return dasher.dashes.map { PhoneMapRouteSegment(points = it) }
}

private class Dasher(
    private val stepMeters: Double,
) {
    val dashes = mutableListOf<List<GeoPoint>>()
    private var current = mutableListOf<GeoPoint>()
    private var remainingMeters = stepMeters
    private var drawing = true

    fun addLine(line: List<GeoPoint>) {
        if (drawing) line.firstOrNull()?.let(current::add)
        line.zipWithNext { from, to -> addEdge(from, to) }
        flush()
    }

    private fun addEdge(
        from: GeoPoint,
        to: GeoPoint,
    ) {
        val lengthMeters = haversineDistanceMeters(from, to)
        var walkedMeters = 0.0
        while (lengthMeters - walkedMeters > remainingMeters) {
            walkedMeters += remainingMeters
            val fraction = walkedMeters / lengthMeters
            val split =
                GeoPoint(
                    latitude = from.latitude + (to.latitude - from.latitude) * fraction,
                    longitude = from.longitude + (to.longitude - from.longitude) * fraction,
                )
            if (drawing) current += split
            flush()
            drawing = !drawing
            if (drawing) current += split
            remainingMeters = stepMeters
        }
        remainingMeters -= lengthMeters - walkedMeters
        if (drawing) current += to
    }

    private fun flush() {
        // Rounding can leave a dash of no length where the track ends.
        if (current.zipWithNext(::haversineDistanceMeters).sum() > stepMeters * MINIMUM_DASH) dashes += current
        current = mutableListOf()
    }
}

internal fun phoneGpxOpenBounds(points: List<GeoPoint>): PhoneMapRouteBounds? =
    if (points.isEmpty()) {
        null
    } else {
        PhoneMapRouteBounds(
            west = points.minOf(GeoPoint::longitude),
            south = points.minOf(GeoPoint::latitude),
            east = points.maxOf(GeoPoint::longitude),
            north = points.maxOf(GeoPoint::latitude),
        )
    }

internal fun List<PhoneGpxOpenFile>.mapBounds(): PhoneMapRouteBounds? =
    phoneGpxOpenBounds(
        flatMap { file ->
            if (file.hasTrack) file.points.map { it.location } else file.waypoints.map { it.location }
        },
    )

internal fun PhoneMapRouteBounds.center(): PhoneMapCoordinate {
    val latitude = (south + north) / 2.0
    return PhoneMapCoordinate(latitude, longitude = (west + east) / 2.0)
}

/** The MapLibre zoom that fits [bounds], leaving room for the card above and the toolbar below. */
internal fun phoneGpxOpenZoom(
    bounds: PhoneMapRouteBounds,
    viewportWidthDp: Double,
    viewportHeightDp: Double,
): Double {
    val widthFraction = (bounds.east - bounds.west) / FULL_TURN_DEGREES
    val heightFraction = (mercatorY(bounds.north) - mercatorY(bounds.south)) / (2.0 * PI)
    val zooms =
        listOf(
            viewportWidthDp * USABLE_WIDTH to widthFraction,
            viewportHeightDp * USABLE_HEIGHT to heightFraction,
        ).filter { (size, fraction) -> size > 0.0 && fraction > 0.0 }
            .map { (size, fraction) -> log2(size / (MAPLIBRE_TILE_DP * fraction)) }
    return (zooms.minOrNull() ?: MAX_FOCUS_ZOOM).coerceIn(MIN_FOCUS_ZOOM, MAX_FOCUS_ZOOM)
}

private fun mercatorY(latitude: Double): Double {
    val limited = latitude.coerceIn(-MAX_MERCATOR_LATITUDE, MAX_MERCATOR_LATITUDE)
    return ln(tan(PI / 4.0 + limited * PI / FULL_TURN_DEGREES))
}

private const val OPENED_ID_PREFIX = "opened/"
private const val PREVIEW_DASH_COUNT = 60
private const val MINIMUM_DASH = 0.01
private const val FULL_TURN_DEGREES = 360.0
private const val MAPLIBRE_TILE_DP = 512.0
private const val MAX_MERCATOR_LATITUDE = 85.0
private const val USABLE_WIDTH = 0.8
private const val USABLE_HEIGHT = 0.55
private const val MIN_FOCUS_ZOOM = 2.0
private const val MAX_FOCUS_ZOOM = 16.0
