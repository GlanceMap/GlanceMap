package com.glancemap.glancemapcompanionapp.map.gpx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.map.popups.libraryTrackId

/**
 * The Library tracks an Activity tab turned on when it showed its route, by that tab's route id. A track that was
 * already shown is not kept, unless another tab turned it on, so closing every tab that turned it on restores the
 * Library switch as it was.
 */
internal data class PhoneHikeRevealedTracks(
    val byRoute: Map<String, String> = emptyMap(),
) {
    /** The tab [routeId] showed [trackId] on the map; [wasShown] is the Library switch just before. */
    fun revealed(
        routeId: String,
        trackId: String,
        wasShown: Boolean,
    ): PhoneHikeRevealedTracks {
        if (wasShown && trackId !in byRoute.values) return this
        return copy(byRoute = byRoute + (routeId to trackId))
    }

    /** With only [openRouteIds] still open: the tracks to turn off again, and what is still kept. */
    fun closed(openRouteIds: Set<String>): Pair<Set<String>, PhoneHikeRevealedTracks> {
        val kept = byRoute.filterKeys { it in openRouteIds }
        val hide = byRoute.filterKeys { it !in openRouteIds }.values.toSet() - kept.values.toSet()
        return hide to PhoneHikeRevealedTracks(kept)
    }
}

/** The Library's visibility calls the reveal uses, the same ones as the Library switch, and the reveal's consume. */
internal class PhoneMapHikeTrackRevealActions(
    val toggle: (String) -> Unit,
    val setVisible: (Set<String>, Boolean) -> Unit,
    val consumeReveal: () -> Unit,
)

/**
 * Shows the Activity's route when it asks to be revealed: the GPX tracks layer comes on, and the route's Library
 * track too, once the GPX list has loaded. Closing the tab turns that track off again when the reveal is what turned
 * it on; a track that was already shown stays shown.
 */
@Composable
internal fun PhoneMapHikeTrackReveal(
    hike: PhoneHikeUiState,
    gpx: PhoneMapGpxUiState,
    actions: PhoneMapHikeTrackRevealActions,
    showTracksLayer: () -> Unit,
) {
    var revealed by remember { mutableStateOf(PhoneHikeRevealedTracks()) }
    val trackId = hike.libraryTrackId
    val routeId = hike.model?.route?.id
    val trackEnabled = gpx.isTrackEnabled(trackId)
    // Waits for the GPX list, so the reveal can turn the hike track on instead of toggling nothing.
    LaunchedEffect(hike.revealOnMap, gpx.hasLoaded) {
        if (hike.revealOnMap && gpx.hasLoaded) {
            showTracksLayer()
            // Recorded activities keep their behaviour: their track stays as the reveal left it.
            val recording = gpx.items.any { it.id == trackId && it.isRecording }
            if (routeId != null && trackId != null && !recording) {
                revealed = revealed.revealed(routeId, trackId, trackEnabled)
            }
            if (!trackEnabled) trackId?.let(actions.toggle)
            actions.consumeReveal()
        }
    }
    val openRouteIds = hike.data.previewTabs.mapTo(HashSet()) { it.routeId }
    LaunchedEffect(openRouteIds) {
        val (hide, kept) = revealed.closed(openRouteIds)
        revealed = kept
        if (hide.isNotEmpty()) actions.setVisible(hide, false)
    }
}
