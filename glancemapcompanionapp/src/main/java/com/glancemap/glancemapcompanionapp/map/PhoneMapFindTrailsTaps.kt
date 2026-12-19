package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.discovery.FindTrailsViewModel
import com.glancemap.glancemapcompanionapp.discovery.NearbyTrail
import com.glancemap.glancemapcompanionapp.discovery.metersFrom
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelState
import com.glancemap.trailcore.geo.GeoPoint

/** The listed trail whose line passes closest to [point], within [reachMeters]. */
internal fun List<NearbyTrail>.trailAt(
    point: GeoPoint,
    reachMeters: Double,
): NearbyTrail? =
    mapNotNull { nearby -> nearby.lines.metersFrom(point)?.let { nearby to it } }
        .filter { (_, meters) -> meters <= reachMeters }
        .minByOrNull { (_, meters) -> meters }
        ?.first

/** Opens the trail under a tap; false when Find trails is closed or no line is within a finger's reach. */
internal fun openPhoneMapTrailAt(
    point: PhoneMapCoordinate,
    viewModel: FindTrailsViewModel,
    panel: MapToolPanelState,
    reachMeters: Double?,
): Boolean {
    val listed = if (panel.showsFindTrails) viewModel.results.value.trails else emptyList()
    val nearby = reachMeters?.let { listed.trailAt(GeoPoint(point.latitude, point.longitude), it) }
    val openId =
        viewModel.open.value
            ?.trail
            ?.id
    if (nearby != null && nearby.trail.id != openId) viewModel.openTrail(nearby.trail, nearby.metersAway)
    return nearby != null
}

/** Back from a trail to the list; false when the list is already shown. */
internal fun FindTrailsViewModel.closeOpenTrail(): Boolean = (open.value != null).also { if (it) closeTrail() }
