package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.discovery.NearbyTrail
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.TrailEnds
import com.glancemap.glancemapcompanionapp.discovery.TrailStart
import com.glancemap.glancemapcompanionapp.discovery.TrailsMapState
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapTrailLook
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapPoiStackBadgeText
import com.glancemap.trailcore.geo.GeoPoint

/** The lines and signs of Find trails, only while it is [shown]. */
@Composable
internal fun rememberFindTrailOverlays(
    viewModel: FindTrailsViewModel,
    shown: Boolean,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val onMap by viewModel.onMap.state.collectAsStateWithLifecycle()
    val open by viewModel.open.collectAsStateWithLifecycle()
    val trail = open?.trail
    return remember(onMap, trail, shown, settings) {
        if (shown) findTrailOverlays(onMap, trail, settings) else emptyList()
    }
}

/**
 * Every listed trail as a thin line on a white casing, with its sign where it starts. A dashed line has no sign: its
 * start lies outside the searched area or is not known yet. Once a trail is open, or a few are picked, the others turn
 * grey and lose their signs, and those that matter are drawn last, over them.
 */
internal fun findTrailOverlays(
    onMap: TrailsMapState,
    open: PublishedTrail?,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val lines = TrailLineStyles(settings)
    val drawn = onMap.trails.filter { it.lines.isNotEmpty() }
    if (open != null) {
        val listed = drawn.firstOrNull { it.trail.id == open.id }
        val others = drawn.filter { it.trail.id != open.id }.map { lines.faded(it) }
        return others + lines.opened(open, listed)
    }
    val pickedIds = onMap.picked.map { it.trail.id }.toSet()
    val (coloured, faded) = drawn.partition { pickedIds.isEmpty() || it.trail.id in pickedIds }
    val width = if (pickedIds.isEmpty()) LISTED_WIDTH else PICKED_WIDTH
    return faded.map { lines.faded(it) } +
        coloured.map { lines.casing(it.trail, it.segments(), width) } +
        coloured.map { lines.listed(it, width, finish = pickedIds.isNotEmpty()) } +
        lines.signs(onMap.starts)
}

private class TrailLineStyles(
    settings: PhoneMapGpxSettings,
) {
    private val plain =
        settings.copy(
            colorMode = PhoneMapGpxColorMode.SOLID,
            directionArrowsEnabled = false,
            trackOpacityPercent = 100,
        )

    fun faded(nearby: NearbyTrail) =
        PhoneMapGpxOverlay(
            id = FOUND_PREFIX + nearby.trail.id,
            displayName = nearby.trail.title,
            segments = nearby.segments(),
            settings =
                plain.copy(
                    trackColorArgb = FADED_COLOR,
                    trackWidth = FADED_WIDTH,
                    trackOpacityPercent = FADED_OPACITY_PERCENT,
                ),
            trailLook = PhoneMapTrailLook(),
        )

    fun casing(
        trail: PublishedTrail,
        segments: List<PhoneMapRouteSegment>,
        width: Float,
    ) = PhoneMapGpxOverlay(
        id = CASING_PREFIX + trail.id,
        displayName = trail.title,
        segments = segments,
        settings =
            plain.copy(
                trackColorArgb = CASING_COLOR,
                trackWidth = width + CASING_EXTRA_WIDTH,
                trackOpacityPercent = CASING_OPACITY_PERCENT,
            ),
        trailLook = PhoneMapTrailLook(isCasing = true),
    )

    fun listed(
        nearby: NearbyTrail,
        width: Float,
        finish: Boolean,
    ): PhoneMapGpxOverlay {
        val end = nearby.ends?.takeIf { finish && it.isLoop == false }?.finish
        return PhoneMapGpxOverlay(
            id = FOUND_PREFIX + nearby.trail.id,
            displayName = nearby.trail.title,
            segments = nearby.segments(),
            settings = plain.copy(trackColorArgb = TRAIL_COLOR, trackWidth = width),
            trailLook =
                PhoneMapTrailLook(
                    dashed = nearby.ends == null,
                    markers =
                        listOfNotNull(
                            end?.marker(PhoneMapPointSelectionMarkerKind.WAYPOINT)?.copy(colorArgb = TRAIL_COLOR),
                        ),
                ),
        )
    }

    /** The whole trail with its direction; the simplified line of the list stands in until it is loaded. */
    fun opened(
        trail: PublishedTrail,
        listed: NearbyTrail?,
    ): List<PhoneMapGpxOverlay> {
        val whole = trail.geometry.takeIf { it.isNotEmpty() }
        val segments =
            whole?.let { PhoneMapGpxTrack(trail.id, it).toRouteSegments() }
                ?: listed?.segments()
                ?: return emptyList()
        val line =
            PhoneMapGpxOverlay(
                id = "open-trail/${trail.id}",
                displayName = trail.title,
                segments = segments,
                settings =
                    plain.copy(
                        trackColorArgb = TRAIL_COLOR,
                        trackWidth = OPEN_WIDTH,
                        directionArrowsEnabled = true,
                    ),
                trailLook = PhoneMapTrailLook(markers = (trail.ends ?: listed?.ends).endMarkers()),
            )
        return listOf(casing(trail, segments, OPEN_WIDTH), line)
    }

    fun signs(starts: List<TrailStart>): List<PhoneMapGpxOverlay> {
        val markers =
            starts.map { start ->
                val sign =
                    start.trails
                        .first()
                        .trail.sign
                start.point
                    .marker(PhoneMapPointSelectionMarkerKind.TRAIL_SIGN)
                    .copy(label = phoneMapPoiStackBadgeText(start.trails.size), trailSign = sign)
            }
        if (markers.isEmpty()) return emptyList()
        val look = PhoneMapTrailLook(markers = markers)
        return listOf(PhoneMapGpxOverlay("trail-signs", "", emptyList(), trailLook = look))
    }
}

private fun NearbyTrail.segments() = lines.map { PhoneMapRouteSegment(points = it) }

private fun GeoPoint.marker(kind: PhoneMapPointSelectionMarkerKind): PhoneMapPointSelectionMarker {
    val place = PhoneMapCoordinate(latitude, longitude)
    return PhoneMapPointSelectionMarker(kind, place)
}

/** One marker where a loop starts and finishes, else S and E. */
private fun TrailEnds?.endMarkers(): List<PhoneMapPointSelectionMarker> =
    when {
        this == null -> emptyList()
        isLoop == true -> listOf(start.marker(PhoneMapPointSelectionMarkerKind.TRACK_LOOP))
        else ->
            listOfNotNull(
                start.marker(PhoneMapPointSelectionMarkerKind.TRACK_START),
                finish?.marker(PhoneMapPointSelectionMarkerKind.TRACK_END),
            )
    }

private const val FOUND_PREFIX = "found-trail/"
private const val CASING_PREFIX = "trail-casing/"

/** Away from the map's own greens, oranges, reds and blues, also for a colour-blind hiker. */
private val TRAIL_COLOR = 0xFF6A1B9A.toInt()
private val FADED_COLOR = 0xFF6F7672.toInt()
private val CASING_COLOR = 0xFFFFFFFF.toInt()
private const val LISTED_WIDTH = 2.3f
private const val PICKED_WIDTH = 3f
private const val OPEN_WIDTH = 5f
private const val FADED_WIDTH = 1.8f
private const val CASING_EXTRA_WIDTH = 2.2f
private const val FADED_OPACITY_PERCENT = 55
private const val CASING_OPACITY_PERCENT = 80
