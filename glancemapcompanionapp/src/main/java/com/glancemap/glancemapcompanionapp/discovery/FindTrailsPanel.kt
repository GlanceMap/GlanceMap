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
    val onZoomIn: () -> Unit,
    val onOpenLibrary: () -> Unit,
    val onMoreInfo: () -> Unit,
    val onOpenRoute: (routeId: String) -> Unit,
    /** Null when the hiker uses no watch. */
    val onSendRoute: ((routeId: String) -> Unit)? = null,
)

internal class TrailDetailsEdits(
    val onBack: () -> Unit,
    val onRetry: () -> Unit,
    val onSave: () -> Unit,
)

internal class TrailRowInputs(
    val summaries: Map<String, TrailSummary>,
    val isMetric: Boolean,
    val loadSummary: suspend (PublishedTrail) -> Unit,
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
    val summaries by viewModel.summaries.collectAsStateWithLifecycle()
    val savedRoutes by viewModel.savedRoutes.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Box(Modifier.weight(1f)) {
            open?.let { trail ->
                TrailDetails(
                    state = trail,
                    savedRouteId = savedRoutes[trail.trail.id],
                    display = display,
                    edits = TrailDetailsEdits(viewModel::closeTrail, viewModel::retryTrail, viewModel::saveTrail),
                    actions = actions,
                )
            } ?: FindTrailsResults(
                state = results,
                rows = TrailRowInputs(summaries, display.isMetric, viewModel::loadSummary, viewModel::openTrail),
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
private fun FindTrailsResults(
    state: TrailResultsState,
    rows: TrailRowInputs,
    onRetry: () -> Unit,
    actions: FindTrailsPanelActions,
) {
    val searchPlace = stringResource(R.string.trails_action_search) to actions.onSearchPlace
    val library = stringResource(R.string.trails_action_library) to actions.onOpenLibrary
    val retry = stringResource(R.string.trails_action_retry) to onRetry
    when {
        state.tooLarge ->
            FindTrailsMessage(
                icon = Icons.Filled.ZoomIn,
                title = stringResource(R.string.trails_zoom_title),
                text = stringResource(R.string.trails_zoom_text),
                primary = stringResource(R.string.trails_action_zoom) to actions.onZoomIn,
                secondary = searchPlace,
            )
        state.problem == FindTrailsProblem.OFFLINE ->
            FindTrailsMessage(
                icon = Icons.Filled.CloudOff,
                title = stringResource(R.string.trails_offline_title),
                text = stringResource(R.string.trails_offline_text),
                primary = library,
                secondary = retry,
            )
        state.problem == FindTrailsProblem.SERVICE ->
            FindTrailsMessage(
                icon = Icons.Filled.WarningAmber,
                title = stringResource(R.string.trails_error_title),
                text = stringResource(R.string.trails_error_text),
                primary = retry,
                secondary = library,
            )
        state.trails.isEmpty() && state.loading -> TrailListLoading(actions.onClose)
        state.trails.isEmpty() ->
            FindTrailsMessage(
                icon = Icons.Filled.Signpost,
                title = stringResource(R.string.trails_empty_title),
                text = stringResource(R.string.trails_empty_text),
                primary = searchPlace,
            )
        else -> TrailList(state, rows)
    }
}

/** Says why there is no list, with what to do next; read out when it appears. */
@Composable
private fun FindTrailsMessage(
    icon: ImageVector,
    title: String,
    text: String,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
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
                Icon(icon, contentDescription = null, modifier = Modifier.padding(14.dp).size(24.dp))
            }
            Text(
                title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        TrailButtons(primary, secondary)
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
