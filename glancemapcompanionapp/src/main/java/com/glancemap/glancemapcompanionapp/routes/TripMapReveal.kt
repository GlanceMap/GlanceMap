package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.gpxopen.phoneGpxOpenBounds
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiViewModel

/** A "Plan on map" of a whole trip; [token] makes each tap count, even on the same trip. */
internal data class TripWholeTripRequest(
    val tripId: String,
    val token: Int,
)

/** What Plan on map turns on: the trip's day GPX files and its nights POI file. */
internal data class TripMapReveal(
    val gpxIds: Set<String> = emptySet(),
    val poiFileNames: Set<String> = emptySet(),
)

/**
 * The trip's Library files that are still off. Turning them on is one way: other GPX and POI files are left as
 * they are, and nothing is turned off again when the map is left. GPX ids the map has not loaded yet are kept,
 * since the GPX list remembers the choice until it loads them.
 */
internal fun tripMapReveal(
    folders: TripLibraryFolders?,
    gpxEnabled: (String) -> Boolean,
    poiSources: List<PhoneMapPoiSource>,
): TripMapReveal {
    if (folders == null) return TripMapReveal()
    val poiOff = poiSources.filterNot(PhoneMapPoiSource::isEnabled).mapTo(HashSet(), PhoneMapPoiSource::fileName)
    return TripMapReveal(
        gpxIds = folders.dayRouteIds.filterNotTo(LinkedHashSet(), gpxEnabled),
        poiFileNames = setOfNotNull(folders.nightsPoiFileName?.takeIf { it in poiOff }),
    )
}

/** The box around every hiking day the Trip tab draws, for the camera to fit; null without a routed day. */
internal fun TripOverviewMapLayer.tripBounds(): PhoneMapRouteBounds? {
    val points = overlays.flatMap { overlay -> overlay.segments.flatMap { it.points } }
    return phoneGpxOpenBounds(points)
}

/**
 * The Trip tab's camera fits the whole trip for [request], while no day is picked; it still follows a day
 * once the user picks one.
 */
internal fun TripOverviewMapLayer.withWholeTripFit(request: TripWholeTripRequest?): TripOverviewMapLayer {
    val bounds = request?.let { tripBounds() } ?: return this
    return copy(fitBounds = bounds, focusKey = "trip-fit/${request.tripId}/${request.token}")
}

/**
 * Applies Plan on map to the Library: the trip's day GPX files and nights POI file go on through the same
 * switches as the Library's own, once per request.
 */
@Composable
internal fun TripMapRevealEffect(request: TripWholeTripRequest?) {
    val library: TripLibraryViewModel = viewModel(factory = TripLibraryViewModel.Factory)
    val gpx: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
    val pois: PhoneMapPoiViewModel = viewModel(factory = PhoneMapPoiViewModel.Factory)
    LaunchedEffect(request) {
        val tripId = request?.tripId ?: return@LaunchedEffect
        val reveal =
            tripMapReveal(
                folders = library.folders.value[tripId],
                gpxEnabled = gpx.uiState.value::isTrackEnabled,
                poiSources = pois.uiState.value.sources,
            )
        gpx.setVisible(reveal.gpxIds, visible = true)
        reveal.poiFileNames.forEach { pois.setSourceVisible(it, visible = true) }
    }
}
