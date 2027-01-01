package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeTripRequest
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute

/** How the panel is shown. */
internal data class FindTrailsDisplay(
    val isMetric: Boolean,
    /** The panel fills the screen, so a trail shows everything known about it. */
    val expanded: Boolean,
)

/** What the panel asks of the map and the other screens. */
internal data class FindTrailsPanelActions(
    val onClose: () -> Unit,
    val onSearchPlace: () -> Unit,
    /** Closes the panel for a tap on the map. */
    val onPickPlace: () -> Unit,
    val onZoomIn: () -> Unit,
    val onOpenLibrary: () -> Unit,
    /** Shows everything known about the opened trail on the full screen, or the short view again. */
    val onMoreInfo: (more: Boolean) -> Unit,
    /** Opens the trail in its own Activity tab, or creates the trip planned from it. */
    val onHike: (route: RouteLibraryRoute, trip: PhoneHikeTripRequest?) -> Unit,
    /** Null when the hiker uses no watch. */
    val onSendRoute: ((routeId: String) -> Unit)? = null,
)

internal class TrailDetailsEdits(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onSave: () -> Unit,
    val onHike: (trip: PhoneHikeTripRequest?) -> Unit,
)

internal class TrailRowInputs(
    val summaries: TrailRowSummaries,
    val isMetric: Boolean,
    val filters: TrailFilters,
    val onFilters: (TrailFilters) -> Unit,
    val sources: TrailSources,
    val onOpen: (trail: PublishedTrail, metersAway: Double?) -> Unit,
) {
    val origins = sources.covering

    /** One source leaves nothing to choose. */
    val filterKinds = TrailFilterKind.entries.filter { it != TrailFilterKind.SOURCE || origins.size > 1 }
    val isFiltered = filters.isActive || origins.without(filters.sourcesOff) != origins
}

/** What is known of the listed trails, by their ID, and how a row on screen asks for more. */
internal class TrailRowSummaries(
    val known: Map<String, TrailSummary>,
    val load: suspend (PublishedTrail) -> Unit,
)

internal class TrailSources(
    /** Those that have trails in this area, switched off or not. */
    val covering: Set<TrailOrigin>,
    /** Those that did not answer. */
    val failed: Set<TrailOrigin>,
    /** Those the hiker could download for this area. */
    val offers: Set<TrailOrigin>,
    val onRetry: () -> Unit,
)

/** All trails that fit the filters, and those [picked] on the map, which are listed instead until [onLeavePicked]. */
internal class TrailLists(
    val shown: FilteredTrails,
    val picked: List<NearbyTrail>,
    val onLeavePicked: () -> Unit,
)

@Composable
internal fun FindTrailsPanel(
    viewModel: FindTrailsViewModel,
    display: FindTrailsDisplay,
    actions: FindTrailsPanelActions,
) {
    val results by viewModel.results.collectAsStateWithLifecycle()
    val open by viewModel.open.collectAsStateWithLifecycle()
    val savedRoutes by viewModel.library.saved.collectAsStateWithLifecycle()
    val onMap by viewModel.onMap.state.collectAsStateWithLifecycle()
    val hike by viewModel.library.hike.collectAsStateWithLifecycle()
    LaunchedEffect(hike) {
        hike?.let {
            viewModel.library.hikeOpened()
            actions.onHike(it.route, it.trip)
        }
    }
    AskedTrailPlaceEffect(viewModel, actions)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.weight(1f)) {
            open?.let { trail ->
                TrailDetails(
                    state = trail,
                    savedRouteId = savedRoutes[trail.trail.id],
                    display = display,
                    edits =
                        TrailDetailsEdits(
                            onBack = viewModel::closeTrail,
                            onRetry = viewModel::retryTrail,
                            onSave = viewModel.library::save,
                            onHike = viewModel.library::hike,
                        ),
                    actions = actions,
                )
            } ?: FindTrailsResults(
                state = results,
                lists =
                    TrailLists(
                        shown =
                            viewModel.filtering.shown
                                .collectAsStateWithLifecycle()
                                .value,
                        picked = onMap.picked,
                        onLeavePicked = { viewModel.onMap.leavePick() },
                    ),
                rows = rememberTrailRows(viewModel, results, display.isMetric),
                onRetry = viewModel::retry,
                actions = actions,
            )
        }
        val credited = open?.let { setOf(it.trail.source.origin) } ?: results.creditedOrigins()
        Text(
            credited.map { stringResource(it.credit) }.joinToString("\n"),
            modifier = Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Does what the tab row's menu asked for. An opened trail is left first, as the list is for the new place. */
@Composable
private fun AskedTrailPlaceEffect(
    viewModel: FindTrailsViewModel,
    actions: FindTrailsPanelActions,
) {
    val asked = viewModel.placePick.asked
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        viewModel.placePick.answered()
        viewModel.closeTrail()
        viewModel.onMap.leavePick()
        when (asked) {
            TrailPlaceWay.SEARCH -> actions.onSearchPlace()
            TrailPlaceWay.PICK -> actions.onPickPlace()
        }
    }
}

@Composable
private fun rememberTrailRows(
    viewModel: FindTrailsViewModel,
    results: TrailResultsState,
    isMetric: Boolean,
): TrailRowInputs {
    val summaries by viewModel.summaries.values.collectAsStateWithLifecycle()
    val filters by viewModel.filtering.filters.collectAsStateWithLifecycle()
    return TrailRowInputs(
        summaries = TrailRowSummaries(summaries, viewModel.summaries::loadRow),
        isMetric = isMetric,
        filters = filters,
        onFilters = viewModel.filtering::change,
        sources = TrailSources(results.origins, results.failed, results.offers, viewModel::retry),
        onOpen = viewModel::openTrail,
    )
}

@Composable
private fun FindTrailsResults(
    state: TrailResultsState,
    lists: TrailLists,
    rows: TrailRowInputs,
    onRetry: () -> Unit,
    actions: FindTrailsPanelActions,
) {
    val searchPlace = stringResource(R.string.trails_action_search) to actions.onSearchPlace
    val pickPlace = stringResource(R.string.trails_action_pick) to actions.onPickPlace
    val library = stringResource(R.string.trails_action_library) to actions.onOpenLibrary
    val retry = stringResource(R.string.trails_action_retry) to onRetry
    when {
        state.tooLarge ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.ZoomIn,
                    stringResource(R.string.trails_zoom_title),
                    stringResource(R.string.trails_zoom_text),
                ),
                listOf(stringResource(R.string.trails_action_zoom) to actions.onZoomIn, searchPlace, pickPlace),
            )
        state.problem == FindTrailsProblem.OFFLINE ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.CloudOff,
                    stringResource(R.string.trails_offline_title),
                    stringResource(R.string.trails_offline_text),
                ),
                listOf(library, retry),
            )
        state.problem == FindTrailsProblem.SERVICE ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.WarningAmber,
                    stringResource(R.string.trails_error_title),
                    stringResource(R.string.trails_error_text),
                ),
                listOf(retry, library),
            )
        state.trails.isEmpty() && state.loading -> TrailListLoading(actions.onClose)
        // The list also holds what may bring trails here: a source to switch on, ask again or download.
        state.trails.isEmpty() && !rows.isFiltered && state.failed.isEmpty() && state.offers.isEmpty() ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.Signpost,
                    stringResource(R.string.trails_empty_title),
                    stringResource(R.string.trails_empty_text),
                ),
                listOf(searchPlace, pickPlace),
            )
        lists.picked.isNotEmpty() -> PickedTrails(lists.picked, rows, lists.onLeavePicked)
        else -> TrailList(lists.shown, state.loading, rows)
    }
}

private class TrailsMessage(
    val icon: ImageVector,
    val title: String,
    val text: String,
)

/**
 * Says why there is no list, with what to do next, the main action first; read out when it appears. The words come
 * before the icon: on a low panel the icon is left out, and what still does not fit scrolls.
 */
@Composable
private fun FindTrailsMessage(
    message: TrailsMessage,
    actions: List<Pair<String, () -> Unit>>,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val roomForIcon = maxHeight >= ICON_PANEL_HEIGHT * LocalDensity.current.fontScale
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            if (roomForIcon) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    val icon = Modifier.padding(14.dp).size(24.dp).testTag("trails-message-icon")
                    Icon(message.icon, contentDescription = null, modifier = icon)
                }
            }
            Column(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    message.title,
                    modifier = Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            TrailButtons(actions)
        }
    }
}

/** The main action, then the others, in one row that wraps in a longer language or with large text. */
@Composable
internal fun TrailButtons(actions: List<Pair<String, () -> Unit>>) {
    // The buttons look 40 dp high and are touched over 48 dp, which already leaves a gap between two rows.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        actions.forEachIndexed { index, (label, onClick) ->
            if (index == 0) {
                Button(onClick, contentPadding = TrailButtonPadding) { Text(label, textAlign = TextAlign.Center) }
            } else {
                OutlinedButton(onClick, contentPadding = TrailButtonPadding) {
                    Text(label, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

private val TrailButtonPadding = PaddingValues(horizontal = 12.dp)

/** What the icon, two lines of text and a row of buttons need. */
private val ICON_PANEL_HEIGHT = 210.dp
