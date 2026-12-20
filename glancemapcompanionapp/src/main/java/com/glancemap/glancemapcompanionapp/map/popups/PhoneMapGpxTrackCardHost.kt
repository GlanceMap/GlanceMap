package com.glancemap.glancemapcompanionapp.map.popups

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryGpxSummaryStore
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.library.summaryKey
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTapTargets
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrackCard
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrackCardActions
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrackSource
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrackTapState
import com.glancemap.glancemapcompanionapp.map.gpx.phoneMapGpxTrackCardModel
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.TripOverviewMapStage
import com.glancemap.glancemapcompanionapp.routes.TripPlanDay
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the GPX track card sends to the watch, by the same path as the Library or a trip day sheet. */
internal sealed interface PhoneMapGpxWatchSend {
    data class Item(
        val item: PhoneLibraryItem,
    ) : PhoneMapGpxWatchSend

    data class TripDay(
        val day: TripPlanDay,
    ) : PhoneMapGpxWatchSend
}

/** What the GPX track card needs from the app shell, which owns the Library, the watch and the Trip tab. */
internal data class PhoneMapGpxTrackHost(
    /** The saved Library route behind a map GPX id; null for a GPX folder file. */
    val libraryRoute: (String) -> RouteLibraryRoute? = { null },
    /** Null while no watch is known or watch use is off: the card then has no Send to watch button. */
    val onSendToWatch: ((PhoneMapGpxWatchSend) -> Unit)? = null,
    /** The Trip tab's Show on map switch, for a trip day's card. */
    val onTripShownOnMap: (Boolean) -> Unit = {},
)

/** The drawn tracks and the settings the GPX track card reads, from the map screen. */
internal data class PhoneMapGpxTrackCardInputs(
    /** The drawn tracks, without the tapped track's casing. */
    val overlays: List<PhoneMapGpxOverlay>,
    val items: List<PhoneMapGpxItem>,
    val tripStages: Map<String, TripOverviewMapStage>,
    val gpxSettings: PhoneMapGpxSettings,
    val generalSettings: PhoneGeneralSettings,
    /** The Library's map visibility for GPX ids. */
    val setVisible: (Set<String>, Boolean) -> Unit,
    val host: PhoneMapGpxTrackHost,
)

/**
 * Makes drawn GPX tracks tappable on the 2D map and shows the tapped track's card. Hiding the track from the
 * card closes it and offers Undo.
 */
@Composable
internal fun BoxScope.PhoneMapGpxTrackCardHost(
    inputs: PhoneMapGpxTrackCardInputs,
    place: PhoneMapPlaceOverlayInputs,
    state: PhoneMapGpxTrackTapState,
    ui: MutableState<PhoneMapUiState>,
) {
    GpxTrackHitTestEffect(inputs, place, state)
    val selection = state.selection.value
    LaunchedEffect(selection, inputs.overlays) {
        if (selection != null && inputs.overlays.none { it.id == selection.hit.overlayId }) state.clear()
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val hidden = stringResource(R.string.map_layer_shortcuts_hidden)
    val undo = stringResource(R.string.trip_tab_undo)
    SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp))
    val libraryItem = rememberGpxLibraryItem((selection?.source as? PhoneMapGpxTrackSource.Library)?.itemId, inputs)
    selection ?: return
    val actions = GpxTrackCardActions(selection.source, libraryItem, inputs, place.hikeController)
    PhoneMapGpxTrackCard(
        model = phoneMapGpxTrackCardModel(selection, libraryItem, inputs.host.onSendToWatch != null),
        isMetric = place.isMetric,
        actions =
            PhoneMapGpxTrackCardActions(
                onDismiss = state::clear,
                onOpenInActivity = {
                    actions.open()
                    ui.value = ui.value.openToolPage(MapTool.HIKE, featureSettings = false)
                    state.clear()
                },
                onSendToWatch = {
                    actions.send()
                    state.clear()
                },
                onHide = {
                    val restore = actions.hide()
                    state.clear()
                    snackbar.currentSnackbarData?.dismiss()
                    scope.launch {
                        val result = snackbar.showSnackbar(hidden, undo, duration = SnackbarDuration.Short)
                        if (result == SnackbarResult.ActionPerformed) restore()
                    }
                },
            ),
    )
}

/** The map GPX id of the Activity's route, which is drawn in place of that Library track. */
internal val PhoneHikeUiState.libraryTrackId: String?
    get() =
        model
            ?.route
            ?.trackId
            ?.removePrefix("gpx/")

/** Gives the tap state the drawn tracks to test while this 2D map is shown; 3D taps keep their behaviour. */
@Composable
private fun GpxTrackHitTestEffect(
    inputs: PhoneMapGpxTrackCardInputs,
    place: PhoneMapPlaceOverlayInputs,
    state: PhoneMapGpxTrackTapState,
) {
    val hikeTrackId = place.hike.libraryTrackId
    val targets =
        remember(inputs.overlays, inputs.items, hikeTrackId, inputs.tripStages, inputs.gpxSettings) {
            PhoneMapGpxTapTargets(
                overlays = inputs.overlays,
                itemIds = inputs.items.mapTo(HashSet(), PhoneMapGpxItem::id),
                hikeTrackId = hikeTrackId,
                tripStages = inputs.tripStages,
                general = inputs.gpxSettings,
            )
        }
    val metersPerDp = place.camera.groundResolutionMetersPerPixel?.times(LocalDensity.current.density)
    val latestTargets by rememberUpdatedState(targets)
    val latestMetersPerDp by rememberUpdatedState(metersPerDp)
    DisposableEffect(state) {
        state.hitTest = { point ->
            latestMetersPerDp?.let { scale ->
                latestTargets.selectionAt(GeoPoint(point.latitude, point.longitude), scale)
            }
        }
        onDispose {
            state.hitTest = null
            state.clear()
        }
    }
}

/** The Library row of a Library track, as the Library builds it, with a folder file's figures once read. */
@Composable
private fun rememberGpxLibraryItem(
    itemId: String?,
    inputs: PhoneMapGpxTrackCardInputs,
): PhoneLibraryItem? {
    val item =
        itemId?.let { id ->
            inputs.host.libraryRoute(id)?.let { PhoneLibraryItem.Gpx(it) }
                ?: inputs.items.firstOrNull { it.id == id }?.let { PhoneLibraryItem.FolderGpx(it) }
        }
    val summarized by produceState(item, item, inputs.gpxSettings, inputs.generalSettings) {
        val folder = item as? PhoneLibraryItem.FolderGpx
        val key = folder?.summaryKey()
        if (folder != null && key != null) {
            val summaries =
                withContext(Dispatchers.IO) {
                    PhoneLibraryGpxSummaryStore.shared.summaries(
                        listOf(key to folder),
                        inputs.gpxSettings,
                        inputs.generalSettings,
                    )
                }
            value = folder.copy(summary = summaries[folder.key])
        }
    }
    return summarized
}

/** Open, send and hide for the tapped track, by the Library's paths or the trip day's. */
private class GpxTrackCardActions(
    private val source: PhoneMapGpxTrackSource,
    private val item: PhoneLibraryItem?,
    private val inputs: PhoneMapGpxTrackCardInputs,
    private val hike: PhoneHikeViewModel?,
) {
    /** In its own Activity tab, without changing the Active activity. */
    fun open() {
        when (source) {
            is PhoneMapGpxTrackSource.Library -> item?.let { hike?.openNewTab(it) }
            is PhoneMapGpxTrackSource.TripStage -> hike?.openTripDay(source.stage.day, source.stage.route)
        }
    }

    /** As the Activity's Send to watch: the route also becomes the Active activity. */
    fun send() {
        val send = inputs.host.onSendToWatch ?: return
        when (source) {
            is PhoneMapGpxTrackSource.Library ->
                item?.let {
                    hike?.openNewTab(it, activate = true)
                    send(PhoneMapGpxWatchSend.Item(it))
                }
            is PhoneMapGpxTrackSource.TripStage -> {
                hike?.activateTripDay(source.stage.day, source.stage.route)
                send(PhoneMapGpxWatchSend.TripDay(source.stage.day))
            }
        }
    }

    /** Hides the track as the Library does (a trip day hides its trip) and returns how to show it again. */
    fun hide(): () -> Unit {
        val show: (Boolean) -> Unit =
            when (source) {
                is PhoneMapGpxTrackSource.Library -> { visible -> inputs.setVisible(setOf(source.itemId), visible) }
                is PhoneMapGpxTrackSource.TripStage -> inputs.host.onTripShownOnMap
            }
        show(false)
        return { show(true) }
    }
}
