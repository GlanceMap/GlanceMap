package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.discovery.TrailsMapState
import com.glancemap.glancemapcompanionapp.discovery.trailsAt
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.trailcore.geo.GeoPoint

/**
 * Opens the trail under a tap, or lists the trails there when the finger can mean several. False when Find trails is
 * closed or nothing is within a finger's reach.
 */
internal fun openPhoneMapTrailAt(
    point: PhoneMapCoordinate,
    viewModel: FindTrailsViewModel,
    shown: Boolean,
    reachMeters: Double?,
): Boolean {
    if (!shown || reachMeters == null) return false
    val onMap = viewModel.onMap.state.value
    val openId =
        viewModel.open.value
            ?.trail
            ?.id
    // Beside an opened trail there are only faded lines, without signs.
    val tappable = if (openId == null) onMap else TrailsMapState(onMap.trails)
    val under = tappable.trailsAt(GeoPoint(point.latitude, point.longitude), reachMeters)
    val nearest = under.firstOrNull() ?: return false
    when {
        under.any { it.trail.id == openId } -> Unit
        openId == null && under.size > 1 -> viewModel.onMap.pick(under)
        else -> {
            if (nearest !in onMap.picked) viewModel.onMap.leavePick()
            viewModel.openTrail(nearest.trail, nearest.metersAway)
        }
    }
    return true
}

/** Back from a trail to its list, then from the trails of one place to all of them; false when all are shown. */
internal fun FindTrailsViewModel.closeOpenTrail(): Boolean {
    if (open.value == null) return onMap.leavePick()
    closeTrail()
    return true
}
