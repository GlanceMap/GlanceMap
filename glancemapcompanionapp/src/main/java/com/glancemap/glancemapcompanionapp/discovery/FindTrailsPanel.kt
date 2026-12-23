package com.glancemap.glancemapcompanionapp.discovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
    val summaries: Map<String, TrailSummary>,
    val isMetric: Boolean,
    val loadSummary: suspend (PublishedTrail) -> Unit,
    val filters: TrailFilters,
    val onFilters: (TrailFilters) -> Unit,
    val onOpen: (trail: PublishedTrail, metersAway: Double?) -> Unit,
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
    val hike by viewModel.library.hike.collectAsStateWithLifecycle()
    LaunchedEffect(hike) {
        hike?.let {
            viewModel.library.hikeOpened()
            actions.onHike(it.route, it.trip)
        }
    }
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
                shown =
                    viewModel.filtering.shown
                        .collectAsStateWithLifecycle()
                        .value,
                rows = rememberTrailRows(viewModel, display.isMetric),
                onRetry = viewModel::retry,
                actions = actions,
            )
        }
        Text(
            stringResource(R.string.trails_credit),
            modifier = Modifier.padding(vertical = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun rememberTrailRows(
    viewModel: FindTrailsViewModel,
    isMetric: Boolean,
): TrailRowInputs {
    val summaries by viewModel.summaries.values.collectAsStateWithLifecycle()
    val filters by viewModel.filtering.filters.collectAsStateWithLifecycle()
    return TrailRowInputs(
        summaries = summaries,
        isMetric = isMetric,
        loadSummary = viewModel.filtering::loadRow,
        filters = filters,
        onFilters = viewModel.filtering::change,
        onOpen = viewModel::openTrail,
    )
}

@Composable
private fun FindTrailsResults(
    state: TrailResultsState,
    shown: FilteredTrails,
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
                primary = stringResource(R.string.trails_action_zoom) to actions.onZoomIn,
                others = listOf(searchPlace, pickPlace),
            )
        state.problem == FindTrailsProblem.OFFLINE ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.CloudOff,
                    stringResource(R.string.trails_offline_title),
                    stringResource(R.string.trails_offline_text),
                ),
                primary = library,
                secondary = retry,
            )
        state.problem == FindTrailsProblem.SERVICE ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.WarningAmber,
                    stringResource(R.string.trails_error_title),
                    stringResource(R.string.trails_error_text),
                ),
                primary = retry,
                secondary = library,
            )
        state.trails.isEmpty() && state.loading -> TrailListLoading(actions.onClose)
        state.trails.isEmpty() ->
            FindTrailsMessage(
                TrailsMessage(
                    Icons.Filled.Signpost,
                    stringResource(R.string.trails_empty_title),
                    stringResource(R.string.trails_empty_text),
                ),
                primary = searchPlace,
                secondary = pickPlace,
            )
        else -> TrailList(shown, state.loading, rows)
    }
}

private class TrailsMessage(
    val icon: ImageVector,
    val title: String,
    val text: String,
)

/** Says why there is no list, with what to do next; read out when it appears. */
@Composable
private fun FindTrailsMessage(
    message: TrailsMessage,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    /** Shown in a row of their own below. */
    others: List<Pair<String, () -> Unit>> = emptyList(),
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Icon(message.icon, contentDescription = null, modifier = Modifier.padding(14.dp).size(24.dp))
            }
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
        TrailButtons(primary, secondary)
        if (others.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                others.forEach { (label, onClick) ->
                    OutlinedButton(onClick, Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(label, textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }
}

/** The main action on the right, with an optional second one beside it. */
@Composable
internal fun TrailButtons(
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    primaryEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val size = Modifier.weight(1f).heightIn(min = 48.dp)
        secondary?.let { (label, onClick) ->
            OutlinedButton(onClick, size) { Text(label, textAlign = TextAlign.Center) }
        }
        Button(primary.second, size, enabled = primaryEnabled) { Text(primary.first, textAlign = TextAlign.Center) }
    }
}
