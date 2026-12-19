package com.glancemap.glancemapcompanionapp.map.overlays

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.discovery.NearbyTrail
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxColorMode
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments

/** Ids of the lines of listed trails start with this; they are pieces of trails, so they get no start or end. */
internal const val PHONE_MAP_FOUND_TRAIL_OVERLAY_PREFIX = "found-trail/"

/** The lines of Find trails, only while it is [shown]. */
@Composable
internal fun rememberFindTrailOverlays(
    viewModel: FindTrailsViewModel,
    shown: Boolean,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val results by viewModel.results.collectAsStateWithLifecycle()
    val open by viewModel.open.collectAsStateWithLifecycle()
    val trail = open?.trail
    return remember(results.trails, trail, shown, settings) {
        if (shown) findTrailOverlays(results.trails, trail, settings) else emptyList()
    }
}

/** Every listed trail as a thin line; once one is open the others fade and it is drawn last, over them. */
internal fun findTrailOverlays(
    listed: List<NearbyTrail>,
    open: PublishedTrail?,
    settings: PhoneMapGpxSettings,
): List<PhoneMapGpxOverlay> {
    val plain = settings.copy(colorMode = PhoneMapGpxColorMode.SOLID, directionArrowsEnabled = false)
    val thin = plain.copy(trackWidth = LISTED_WIDTH, trackOpacityPercent = LISTED_OPACITY_PERCENT)
    val listedSettings = thin.copy(trackColorArgb = if (open == null) TRAIL_COLOR else FADED_COLOR)
    val openSettings = plain.copy(trackColorArgb = TRAIL_COLOR, trackWidth = OPEN_WIDTH, trackOpacityPercent = 100)

    fun NearbyTrail.overlay(settings: PhoneMapGpxSettings) =
        PhoneMapGpxOverlay(
            id = PHONE_MAP_FOUND_TRAIL_OVERLAY_PREFIX + trail.id,
            displayName = trail.title,
            segments = lines.map { PhoneMapRouteSegment(points = it) },
            settings = settings,
        )
    val others = listed.filter { it.trail.id != open?.id && it.lines.isNotEmpty() }.map { it.overlay(listedSettings) }
    val opened =
        when {
            open == null -> null
            open.geometry.isNotEmpty() ->
                PhoneMapGpxOverlay(
                    id = "open-trail/${open.id}",
                    displayName = open.title,
                    segments = PhoneMapGpxTrack(open.id, open.geometry).toRouteSegments(),
                    settings = openSettings,
                )
            // Its simplified line stands in until the whole trail is loaded.
            else -> listed.firstOrNull { it.trail.id == open.id && it.lines.isNotEmpty() }?.overlay(openSettings)
        }
    return others + listOfNotNull(opened)
}

private val TRAIL_COLOR = 0xFFB5440F.toInt()
private val FADED_COLOR = 0xFF8A8F8B.toInt()
private const val LISTED_WIDTH = 4f
private const val LISTED_OPACITY_PERCENT = 85
private const val OPEN_WIDTH = 8f
